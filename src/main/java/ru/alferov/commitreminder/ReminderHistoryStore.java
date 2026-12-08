package ru.alferov.commitreminder;

import com.intellij.openapi.components.*;
import org.jetbrains.annotations.NotNull;

@Service(Service.Level.PROJECT)
@State(name = "CommitReminderHistory", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class ReminderHistoryStore implements PersistentStateComponent<ReminderHistory> {
    private ReminderHistory history = new ReminderHistory();

    /**
     * Collection copies isolate persistence from notification updates.
     */
    @Override
    public synchronized @NotNull ReminderHistory getState() {
        return history.copy();
    }

    @Override
    public synchronized void loadState(@NotNull ReminderHistory state) {
        history = state.copy();
    }
}
