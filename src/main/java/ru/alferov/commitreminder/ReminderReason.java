package ru.alferov.commitreminder;

import java.util.Set;

/**
 * Both conditions are represented together so a check produces at most one notification.
 */
public record ReminderReason(Set<String> newFiles, boolean thresholdReached, long totalAdded) {
    public ReminderReason {
        newFiles = Set.copyOf(newFiles);
    }

    public boolean shouldNotify() {
        return !newFiles.isEmpty() || thresholdReached;
    }
}
