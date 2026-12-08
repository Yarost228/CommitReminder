package ru.alferov.commitreminder;

import com.intellij.notification.Notification;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.openapi.vfs.newvfs.BulkFileListener;
import com.intellij.openapi.vfs.newvfs.events.VFileEvent;
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent;
import com.intellij.util.concurrency.AppExecutorUtil;
import git4idea.config.GitExecutableManager;
import git4idea.repo.GitRepository;
import git4idea.repo.GitRepositoryManager;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One worker and disposable subscriptions per project.
 */
@Service(Service.Level.PROJECT)
public final class ReminderProjectService implements Disposable {
    private static final Logger LOG = Logger.getInstance(ReminderProjectService.class);
    private final Project project;
    private final ScheduledExecutorService executor = AppExecutorUtil.createBoundedScheduledExecutorService("Commit Reminder", 1);
    private final AtomicLong generation = new AtomicLong();
    private ScheduledFuture<?> pending;
    private ScheduledFuture<?> repeat;
    private volatile boolean stopped;
    private boolean started;
    private Notification notification;

    public ReminderProjectService(Project project) {
        this.project = project;
    }

    /**
     * Installs listeners once and schedules an initial check of existing changes.
     */
    public synchronized void start() {
        if (started || stopped) return;
        started = true;
        ApplicationManager.getApplication().getMessageBus().connect(this).subscribe(VirtualFileManager.VFS_CHANGES,
                new BulkFileListener() {
                    @Override
                    public void after(@NotNull List<? extends VFileEvent> events) {
                        List<String> roots = new ArrayList<>();
                        for (GitRepository repository : GitRepositoryManager.getInstance(project).getRepositories())
                            roots.add(repository.getRoot().getPath());
                        if (project.getBasePath() != null) roots.add(project.getBasePath());
                        for (VFileEvent event : events) {
                            if (relevant(event.getPath(), roots)
                                    || event instanceof VFileMoveEvent move && relevant(move.getOldPath(), roots)) {
                                requestCheck();
                                return;
                            }
                        }
                    }
                });
        var connection = project.getMessageBus().connect(this);
        connection.setDefaultHandler(this::requestCheck);
        connection.subscribe(GitRepository.GIT_REPO_CHANGE);
        requestCheck();
    }

    private static boolean relevant(String path, List<String> roots) {
        return roots.stream().anyMatch(root -> path.startsWith(root + "/") && !path.startsWith(root + "/.idea/"));
    }

    /**
     * A 600-ms debounce combines quick saves; the worker never runs two Git analyses concurrently.
     */
    public synchronized void requestCheck() {
        if (stopped || project.isDisposed()) return;
        long ticket = generation.incrementAndGet();
        if (pending != null) pending.cancel(false);
        if (repeat != null) repeat.cancel(false);
        pending = executor.schedule(() -> checkChanges(ticket), 600, TimeUnit.MILLISECONDS);
    }

    /**
     * Git executes off EDT; only successful current results may change persisted history.
     */
    private void checkChanges(long ticket) {
        if (stopped || project.isDisposed()) return;
        try {
            ReminderOptions options = project.getService(ReminderSettings.class).getState();
            if (!options.newFilesEnabled && !options.linesEnabled) return;
            List<GitRepository> repositories = GitRepositoryManager.getInstance(project).getRepositories();
            if (repositories.size() > 1) {
                LOG.info("Commit Reminder supports one Git repository; skipping project");
                return;
            }
            if (repositories.isEmpty() && project.getBasePath() == null) return;
            Path candidate = repositories.isEmpty() ? Path.of(project.getBasePath()) : repositories.getFirst().getRoot().toNioPath();
            GitRunner runner = new GitRunner(GitExecutableManager.getInstance().getPathToGit(project), () -> stopped || project.isDisposed());
            GitRunner.Result result = runner.run(candidate, Set.of(0, 128), "rev-parse", "--show-toplevel");
            Path root = result.code() == 0 ? Path.of(GitAnalyzer.trimLineEnd(result.output())) : candidate;
            GitSnapshot snapshot = new GitAnalyzer(runner).analyze(root);
            if (snapshot == null) return;
            ApplicationManager.getApplication().invokeLater(() -> {
                if (stopped || project.isDisposed() || generation.get() != ticket) return;
                ReminderHistoryStore store = project.getService(ReminderHistoryStore.class);
                ReminderHistory history = store.getState();
                if (!Objects.equals(history.head, snapshot.head()) || !Objects.equals(history.repository, root.toString())) {
                    if (notification != null) notification.expire();
                    notification = null;
                }
                ReminderOptions currentOptions = project.getService(ReminderSettings.class).getState();
                long now = System.currentTimeMillis();
                ReminderReason reason = ReminderDecision.evaluate(root.toString(), snapshot, currentOptions, history, now);
                if (reason.shouldNotify()) {
                    if (notification != null) notification.expire();
                    notification = ReminderNotifications.show(project, reason);
                    ReminderDecision.acknowledge(reason, history, now);
                }
                store.loadState(history);
                if (currentOptions.linesEnabled && currentOptions.repeatMinutes > 0
                        && snapshot.totalAdded() >= currentOptions.threshold) {
                    scheduleRepeat(ticket, ReminderDecision.nextThresholdCheck(currentOptions, history));
                }
            });
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            if (!stopped && !project.isDisposed())
                LOG.warn("Commit Reminder: Git analysis interrupted; retry on next event", error);
        } catch (Exception error) {
            if (!stopped && !project.isDisposed())
                LOG.warn("Commit Reminder: Git analysis failed; will retry on the next event", error);
        }
    }

    private synchronized void scheduleRepeat(long ticket, long nextCheck) {
        if (stopped || project.isDisposed() || generation.get() != ticket) return;
        repeat = executor.schedule(() -> {
            synchronized (this) {
                if (generation.get() == ticket) requestCheck();
            }
        }, Math.max(0, nextCheck - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
    }

    /**
     * Cancels queued/active work; IntelliJ disconnects subscriptions via this Disposable.
     */
    @Override
    public synchronized void dispose() {
        stopped = true;
        generation.incrementAndGet();
        if (pending != null) pending.cancel(true);
        if (repeat != null) repeat.cancel(false);
        executor.shutdownNow();
        if (notification != null) notification.expire();
        notification = null;
    }
}
