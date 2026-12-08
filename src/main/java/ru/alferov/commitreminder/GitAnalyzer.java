package ru.alferov.commitreminder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Analyzes saved disk contents without changing the real index or reading editor documents.
 */
public final class GitAnalyzer {
    private final GitRunner git;

    public GitAnalyzer() {
        this(new GitRunner());
    }

    public GitAnalyzer(GitRunner git) {
        this.git = git;
    }

    /**
     * Returns null outside Git; existing repository failures propagate without consuming history.
     */
    public GitSnapshot analyze(Path directory) throws IOException, InterruptedException {
        GitRunner.Result probe = git.run(directory, Set.of(0, 128), "rev-parse", "--show-toplevel");
        if (probe.code() != 0) {
            for (Path parent = directory.toAbsolutePath(); parent != null; parent = parent.getParent()) {
                if (Files.exists(parent.resolve(".git")))
                    throw new IllegalStateException("Cannot access existing Git repository");
            }
            return null;
        }
        Path root = Path.of(trimLineEnd(probe.output()));
        String head = head(root);
        Map<String, Long> added = new LinkedHashMap<>();
        Set<String> fresh = new LinkedHashSet<>();
        Set<String> ignored = paths(git.run(root, "ls-files", "-z", "--cached", "--ignored", "--exclude-standard").output());
        Set<String> candidates = paths(git.run(root, "ls-files", "-z", "--cached", "--others", "--exclude-standard").output());
        if (head != null) {
            candidates.removeAll(paths(git.run(root, "ls-tree", "-r", "--name-only", "-z", head).output()));
            // A disposable HEAD index handles staged/unstaged changes together, including git rm --cached.
            Path index = Files.createTempFile("commit-reminder-index", ".tmp");
            Files.delete(index);
            Map<String, String> environment = Map.of("GIT_INDEX_FILE", index.toAbsolutePath().toString());
            try {
                git.run(root, Set.of(0), environment, "read-tree", head);
                added.putAll(parseNumstat(git.run(root, Set.of(0), environment, "diff", "--numstat", "-z",
                        "--no-renames", "--no-ext-diff", "--no-textconv", head, "--").output()));
            } finally {
                Files.deleteIfExists(index);
                Files.deleteIfExists(Path.of(index + ".lock"));
            }
        }
        candidates.removeAll(ignored);
        for (String path : candidates) {
            Path file = root.resolve(path);
            if (!Files.isRegularFile(file) || Files.isSymbolicLink(file)) continue;
            // Git recognizes binary attributes, empty files and final lines without a newline.
            Map<String, Long> stat = parseNumstat(git.run(root, Set.of(0, 1), "diff", "--no-index", "--numstat", "-z",
                    "--no-ext-diff", "--no-textconv", "--", "/dev/null", path).output());
            if (!stat.isEmpty()) {
                added.put(path, stat.values().stream().mapToLong(Long::longValue).sum());
                fresh.add(path);
            }
        }
        added.keySet().removeIf(path -> ignored.contains(path) || !Files.isRegularFile(root.resolve(path))
                || Files.isSymbolicLink(root.resolve(path)));
        fresh.retainAll(added.keySet());
        if (!Objects.equals(head, head(root)))
            throw new IllegalStateException("HEAD changed during analysis; retry on the next event");
        return new GitSnapshot(head, added, fresh);
    }

    /**
     * A symbolic branch without a ref is unborn; corrupt refs are errors.
     */
    private String head(Path root) throws IOException, InterruptedException {
        GitRunner.Result result = git.run(root, Set.of(0, 1), "rev-parse", "--verify", "--quiet", "HEAD");
        if (result.code() == 0) return result.output().trim();
        String branch = git.run(root, "symbolic-ref", "--quiet", "HEAD").output().trim();
        if (git.run(root, Set.of(0, 1), "show-ref", "--verify", "--quiet", branch).code() != 1)
            throw new IllegalStateException("HEAD cannot be resolved");
        return null;
    }

    /**
     * NUL-delimited paths preserve embedded whitespace; nonnumeric binary entries are ignored.
     */
    public static Map<String, Long> parseNumstat(String output) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (String record : output.split("\u0000")) {
            String[] fields = record.split("\t", 3);
            if (fields.length != 3 || fields[0].equals("-")) continue;
            try {
                result.put(fields[2], Long.parseLong(fields[0]));
            } catch (NumberFormatException ignored) { /* Git binary records do not contribute lines. */ }
        }
        return result;
    }

    private static Set<String> paths(String output) {
        return new LinkedHashSet<>(Arrays.stream(output.split("\u0000")).filter(path -> !path.isEmpty()).toList());
    }

    /**
     * Removes Git's terminating line break without trimming legal spaces in root names.
     */
    static String trimLineEnd(String value) {
        return value.replaceFirst("[\\r\\n]+$", "");
    }
}
