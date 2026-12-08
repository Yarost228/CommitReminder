package ru.alferov.commitreminder;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Pure notification rules independent of the IntelliJ runtime.
 */
public final class ReminderDecision {
    private ReminderDecision() {
    }

    /**
     * Any HEAD/root change starts a new notification interval, including amend and the first commit.
     */
    public static ReminderReason evaluate(String root, GitSnapshot snapshot, ReminderOptions options, ReminderHistory history) {
        return evaluate(root, snapshot, options, history, System.currentTimeMillis());
    }

    static ReminderReason evaluate(String root, GitSnapshot snapshot, ReminderOptions options,
                                   ReminderHistory history, long now) {
        if (!Objects.equals(history.repository, root) || !Objects.equals(history.head, snapshot.head())) {
            history.repository = root;
            history.head = snapshot.head();
            history.thresholdNotified = false;
            history.thresholdNotifiedAt = 0;
            history.notifiedFiles.clear();
        }
        Set<String> unseen = new LinkedHashSet<>();
        if (options.newFilesEnabled) {
            unseen.addAll(snapshot.newFiles());
            unseen.removeAll(history.notifiedFiles);
        }
        return new ReminderReason(unseen, options.linesEnabled && nextThresholdCheck(options, history) <= now
                && snapshot.totalAdded() >= Math.max(1, options.threshold), snapshot.totalAdded());
    }

    /**
     * Only reasons actually displayed consume notifications; disabled conditions remain available.
     */
    public static void acknowledge(ReminderReason reason, ReminderHistory history) {
        acknowledge(reason, history, System.currentTimeMillis());
    }

    static void acknowledge(ReminderReason reason, ReminderHistory history, long now) {
        history.notifiedFiles.addAll(reason.newFiles());
        if (reason.thresholdReached()) {
            history.thresholdNotified = true;
            history.thresholdNotifiedAt = now;
        }
    }

    static long nextThresholdCheck(ReminderOptions options, ReminderHistory history) {
        if (!history.thresholdNotified) return 0;
        if (options.repeatMinutes <= 0) return Long.MAX_VALUE;
        return history.thresholdNotifiedAt + TimeUnit.MINUTES.toMillis(options.repeatMinutes);
    }
}
