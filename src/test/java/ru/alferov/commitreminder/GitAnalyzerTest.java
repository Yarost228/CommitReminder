package ru.alferov.commitreminder;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.*;

/** Real temporary repositories exercise saved working files and the Git index. */
public final class GitAnalyzerTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private Path root;
    private final GitRunner runner = new GitRunner();
    @Before public void setup() throws Exception {
        root = temporary.newFolder("repo").toPath();
        git("init", "-b", "main"); git("config", "user.name", "Test");
        git("config", "user.email", "test@example.invalid"); git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
    }
    private void git(String... args) throws Exception { runner.run(root, args); }
    private void write(String name, String value) throws Exception { Files.writeString(root.resolve(name), value); }
    private GitSnapshot snapshot() throws Exception { return new GitAnalyzer(runner).analyze(root); }
    private void commit() throws Exception { git("add", "."); git("commit", "-m", "test"); }

    @Test public void noRepository() throws Exception { assertNull(new GitAnalyzer().analyze(temporary.newFolder("plain").toPath())); }
    @Test public void unbornRepository() throws Exception {
        write("a", "one\ntwo\n"); git("add", "a"); write("b", "last");
        GitSnapshot value = snapshot();
        assertNull(value.head()); assertEquals(Set.of("a", "b"), value.newFiles()); assertEquals(3L, value.totalAdded());
    }
    @Test public void stagedAndUnstagedAreNotDuplicated() throws Exception {
        write("a", "base\n"); commit(); write("a", "base\none\n"); git("add", "a"); write("a", "base\none\ntwo\n");
        assertEquals(2L, snapshot().totalAdded()); assertTrue(snapshot().newFiles().isEmpty());
    }
    @Test public void savedReversionOfStagedChanges() throws Exception {
        write("a", "base\n"); commit(); write("a", "base\nextra\n"); git("add", "a"); write("a", "base\n");
        assertEquals(0L, snapshot().totalAdded());
    }
    @Test public void replacementAndDeletion() throws Exception {
        write("a", "one\ntwo\nthree\n"); commit(); write("a", "one\nreplacement\n");
        assertEquals(1L, snapshot().totalAdded()); Files.delete(root.resolve("a")); assertEquals(0L, snapshot().totalAdded());
    }
    @Test public void stagedNewFileUsesDiskContent() throws Exception {
        git("commit", "--allow-empty", "-m", "initial"); write("a", "one\n"); git("add", "a"); write("a", "one\ntwo\n");
        assertEquals(Map.of("a", 2L), snapshot().addedLines()); assertEquals(Set.of("a"), snapshot().newFiles());
    }
    @Test public void binaryAndIgnoredFiles() throws Exception {
        write(".gitignore", "*.log\n"); commit(); write("x.log", "ignored\n");
        Files.write(root.resolve("binary"), new byte[]{1, 0, 2, 10}); write("text", "hello\n");
        assertEquals(Map.of("text", 1L), snapshot().addedLines());
        git("add", "binary"); assertEquals(Set.of("text"), snapshot().newFiles());
    }
    @Test public void binaryAttributes() throws Exception {
        write(".gitattributes", "*.dat binary\n"); commit(); write("a.dat", "looks like text\n");
        assertTrue(snapshot().newFiles().isEmpty()); git("add", "a.dat"); assertTrue(snapshot().newFiles().isEmpty());
    }
    @Test public void trackedIgnoredFile() throws Exception {
        write("a.log", "base\n"); commit(); write(".gitignore", "*.log\n"); commit(); write("a.log", "base\nextra\n");
        assertEquals(0L, snapshot().totalAdded());
    }
    @Test public void emptyFileAndUnusualNames() throws Exception {
        String name = "tab\tline\n space.txt"; write(name, ""); write("empty", "");
        assertEquals(Set.of(name, "empty"), snapshot().newFiles()); assertEquals(0L, snapshot().totalAdded());
    }
    @Test public void commitAndAmendUpdateBaseline() throws Exception {
        write("a", "one\n"); assertNull(snapshot().head()); commit(); String oldHead = snapshot().head();
        assertEquals(0L, snapshot().totalAdded());
        write("a", "one\ntwo\n"); git("add", "."); git("commit", "--amend", "-m", "amended");
        assertNotEquals(oldHead, snapshot().head()); assertEquals(0L, snapshot().totalAdded());
    }
    @Test public void fileRemovedOnlyFromIndex() throws Exception {
        write("a", "base\n"); commit(); git("rm", "--cached", "a"); write("a", "base\nextra\n");
        assertEquals(1L, snapshot().totalAdded()); assertTrue(snapshot().newFiles().isEmpty());
    }
    @Test public void indexAndWorkingFilesAreUnchanged() throws Exception {
        write("a", "base\n"); commit(); write("a", "base\nstaged\n"); git("add", "a"); write("a", "base\nstaged\nsaved\n");
        byte[] index = Files.readAllBytes(root.resolve(".git/index")); snapshot();
        assertArrayEquals(index, Files.readAllBytes(root.resolve(".git/index")));
        assertEquals("base\nstaged\nsaved\n", Files.readString(root.resolve("a")));
    }
    @Test public void renameIsNewPath() throws Exception {
        write("old", "a\nb\n"); commit(); git("mv", "old", "new");
        assertEquals(Set.of("new"), snapshot().newFiles()); assertEquals(2L, snapshot().totalAdded());
    }
    @Test public void nestedProjectRoot() throws Exception {
        Files.createDirectory(root.resolve("nested")); write("a", "one\n");
        assertEquals(1L, new GitAnalyzer().analyze(root.resolve("nested")).totalAdded());
    }
    @Test public void missingGitFails() { assertThrows(Exception.class, () -> new GitAnalyzer(new GitRunner("/nonexistent/git")).analyze(root)); }
    @Test public void cancelledAnalysisFails() {
        assertThrows(IllegalStateException.class, () -> new GitAnalyzer(new GitRunner("git", () -> true)).analyze(root));
    }
    @Test public void brokenRepositoryFails() throws Exception {
        Files.writeString(root.resolve(".git/HEAD"), "invalid head");
        assertThrows(IllegalStateException.class, this::snapshot);
    }
}
