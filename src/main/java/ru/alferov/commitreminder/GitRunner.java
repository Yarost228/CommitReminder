package ru.alferov.commitreminder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Runs Git without a shell; temporary output files avoid pipe deadlocks.
 */
public final class GitRunner {
    private final String executable;
    private final BooleanSupplier cancelled;

    public record Result(int code, String output) {
    }

    public GitRunner() {
        this("git", () -> false);
    }

    public GitRunner(String executable) {
        this(executable, () -> false);
    }

    public GitRunner(String executable, BooleanSupplier cancelled) {
        this.executable = executable;
        this.cancelled = cancelled;
    }

    /**
     * Executes a command expecting a successful exit.
     */
    public Result run(Path root, String... args) throws IOException, InterruptedException {
        return run(root, Set.of(0), Map.of(), args);
    }

    /**
     * Executes a command with explicitly permitted exit codes.
     */
    public Result run(Path root, Set<Integer> allowed, String... args) throws IOException, InterruptedException {
        return run(root, allowed, Map.of(), args);
    }

    /**
     * Each process has a 30-second deadline and observes project disposal every 100 ms.
     */
    public Result run(Path root, Set<Integer> allowed, Map<String, String> extraEnv, String... args)
            throws IOException, InterruptedException {
        if (cancelled.getAsBoolean()) throw new IllegalStateException("Git analysis cancelled");
        Path output = Files.createTempFile("commit-reminder-out", ".tmp");
        Path error = Files.createTempFile("commit-reminder-err", ".tmp");
        try {
            List<String> command = new ArrayList<>(List.of(executable, "--no-optional-locks", "-c", "core.quotePath=false"));
            command.addAll(List.of(args));
            ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile())
                    .redirectOutput(output.toFile()).redirectError(error.toFile());
            builder.environment().put("GIT_TERMINAL_PROMPT", "0");
            builder.environment().put("LC_ALL", "C");
            builder.environment().putAll(extraEnv);
            Process process = builder.start();
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                    if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
                        throw new IllegalStateException("Git analysis cancelled");
                    if (System.nanoTime() >= deadline) throw new IllegalStateException("Git command timed out");
                }
                if (!allowed.contains(process.exitValue())) {
                    String message = Files.readString(error);
                    throw new IllegalStateException("Git " + (args.length == 0 ? "" : args[0]) + " failed ("
                            + process.exitValue() + "): " + message.substring(0, Math.min(2000, message.length())));
                }
                return new Result(process.exitValue(), Files.readString(output));
            } finally {
                if (process.isAlive()) process.destroyForcibly();
            }
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(error);
        }
    }
}
