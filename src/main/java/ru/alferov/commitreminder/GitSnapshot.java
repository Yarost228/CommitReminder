package ru.alferov.commitreminder;

import java.util.Map;
import java.util.Set;

/**
 * Saved changes relative to HEAD, using repository-relative paths.
 */
public record GitSnapshot(String head, Map<String, Long> addedLines, Set<String> newFiles) {
    public GitSnapshot {
        addedLines = Map.copyOf(addedLines);
        newFiles = Set.copyOf(newFiles);
    }

    public long totalAdded() {
        return addedLines.values().stream().mapToLong(Long::longValue).sum();
    }
}
