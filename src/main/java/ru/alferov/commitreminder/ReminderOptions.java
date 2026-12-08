package ru.alferov.commitreminder;

import java.util.Objects;

/**
 * Project settings bean; public fields preserve the existing XML storage format.
 */
public final class ReminderOptions {
    public boolean newFilesEnabled = true;
    public boolean linesEnabled = true;
    public int threshold = 100;
    public int repeatMinutes;

    public ReminderOptions() {
    }

    public ReminderOptions(boolean newFilesEnabled, boolean linesEnabled, int threshold) {
        this.newFilesEnabled = newFilesEnabled;
        this.linesEnabled = linesEnabled;
        this.threshold = threshold;
    }

    /**
     * Returns a detached snapshot for background readers.
     */
    public ReminderOptions copy() {
        ReminderOptions copy = new ReminderOptions(newFilesEnabled, linesEnabled, threshold);
        copy.repeatMinutes = repeatMinutes;
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ReminderOptions value && newFilesEnabled == value.newFilesEnabled
                && linesEnabled == value.linesEnabled && threshold == value.threshold
                && repeatMinutes == value.repeatMinutes;
    }

    @Override
    public int hashCode() {
        return Objects.hash(newFilesEnabled, linesEnabled, threshold, repeatMinutes);
    }
}
