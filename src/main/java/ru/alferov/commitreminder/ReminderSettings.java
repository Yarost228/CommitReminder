package ru.alferov.commitreminder;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

@Service(Service.Level.PROJECT)
@State(name = "CommitReminderSettings", storages = @Storage("commitReminder.xml"))
public final class ReminderSettings implements PersistentStateComponent<ReminderOptions> {
    private volatile ReminderOptions options = new ReminderOptions();

    /**
     * Readers receive detached snapshots rather than the persisted mutable bean.
     */
    @Override
    public @NotNull ReminderOptions getState() {
        return options.copy();
    }

    @Override
    public void loadState(@NotNull ReminderOptions state) {
        ReminderOptions copy = state.copy();
        copy.threshold = Math.max(1, copy.threshold);
        copy.repeatMinutes = Math.max(0, copy.repeatMinutes);
        options = copy;
    }
}
