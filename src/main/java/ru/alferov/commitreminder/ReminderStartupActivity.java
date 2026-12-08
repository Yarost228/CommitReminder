package ru.alferov.commitreminder;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import org.jetbrains.annotations.NotNull;

/**
 * Java startup hook supported by the targeted IntelliJ Platform 253.
 */
public final class ReminderStartupActivity implements StartupActivity.DumbAware {
    /**
     * Only installs listeners here; Git commands are scheduled on the service's background worker.
     */
    @Override
    public void runActivity(@NotNull Project project) {
        project.getService(ReminderProjectService.class).start();
    }
}
