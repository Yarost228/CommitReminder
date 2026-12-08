package ru.alferov.commitreminder;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Persisted notification history; null HEAD represents a repository before its first commit.
 */
public final class ReminderHistory {
    public String repository = "";
    public String head;
    public boolean thresholdNotified;
    public long thresholdNotifiedAt;
    public Set<String> notifiedFiles = new LinkedHashSet<>();

    public ReminderHistory() {
    }

    public ReminderHistory(String repository, String head, boolean thresholdNotified, Set<String> notifiedFiles) {
        this.repository = repository;
        this.head = head;
        this.thresholdNotified = thresholdNotified;
        this.notifiedFiles = new LinkedHashSet<>(notifiedFiles);
    }

    /**
     * Copies mutable collections to isolate serialization from UI updates.
     */
    public ReminderHistory copy() {
        ReminderHistory copy = new ReminderHistory(repository, head, thresholdNotified, notifiedFiles);
        copy.thresholdNotifiedAt = thresholdNotifiedAt;
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ReminderHistory value && Objects.equals(repository, value.repository)
                && Objects.equals(head, value.head) && thresholdNotified == value.thresholdNotified
                && thresholdNotifiedAt == value.thresholdNotifiedAt
                && Objects.equals(notifiedFiles, value.notifiedFiles);
    }

    @Override
    public int hashCode() {
        return Objects.hash(repository, head, thresholdNotified, thresholdNotifiedAt, notifiedFiles);
    }
}
