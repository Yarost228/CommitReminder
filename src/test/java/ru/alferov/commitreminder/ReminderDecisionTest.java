package ru.alferov.commitreminder;

import org.junit.Test;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.*;

public final class ReminderDecisionTest {
    private GitSnapshot snapshot() { return snapshot("abc", Set.of("new"), 100); }
    private GitSnapshot snapshot(String head, Set<String> files, long lines) { return new GitSnapshot(head, Map.of("new", lines), files); }
    @Test public void combinedConditionsAndNoRepeats() {
        ReminderHistory history = new ReminderHistory();
        ReminderReason reason = ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), history);
        assertTrue(reason.thresholdReached()); assertEquals(Set.of("new"), reason.newFiles());
        ReminderDecision.acknowledge(reason, history);
        assertFalse(ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), history).shouldNotify());
    }
    @Test public void onlyUnseenNewFiles() {
        ReminderHistory h = new ReminderHistory(); ReminderOptions options = new ReminderOptions(true, false, 100);
        ReminderDecision.acknowledge(ReminderDecision.evaluate("root", snapshot(), options, h), h);
        assertEquals(Set.of("other"), ReminderDecision.evaluate("root", snapshot("abc", Set.of("new", "other"), 100), options, h).newFiles());
    }
    @Test public void disabledConditionsAreNotConsumed() {
        ReminderHistory h = new ReminderHistory();
        ReminderReason reason = ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(false, false, 100), h);
        assertFalse(reason.shouldNotify()); ReminderDecision.acknowledge(reason, h);
        assertTrue(ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), h).thresholdReached());
    }
    @Test public void headChangeResetsBothConditions() {
        ReminderHistory h = new ReminderHistory();
        ReminderDecision.acknowledge(ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), h), h);
        ReminderReason reason = ReminderDecision.evaluate("root", snapshot("amended", Set.of("new"), 100), new ReminderOptions(), h);
        assertTrue(reason.thresholdReached()); assertEquals(Set.of("new"), reason.newFiles());
    }
    @Test public void firstCommitResetsHistory() {
        ReminderHistory h = new ReminderHistory();
        ReminderDecision.acknowledge(ReminderDecision.evaluate("root", snapshot(null, Set.of("new"), 100), new ReminderOptions(), h), h);
        assertTrue(ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), h).shouldNotify());
    }
    @Test public void thresholdBoundaryAndDecrease() {
        ReminderHistory h = new ReminderHistory(); ReminderOptions options = new ReminderOptions(false, true, 100);
        assertFalse(ReminderDecision.evaluate("root", snapshot("abc", Set.of("new"), 99), options, h).shouldNotify());
        ReminderReason reason = ReminderDecision.evaluate("root", snapshot(), options, h);
        assertTrue(reason.shouldNotify()); ReminderDecision.acknowledge(reason, h);
        assertFalse(ReminderDecision.evaluate("root", snapshot("abc", Set.of("new"), 0), options, h).shouldNotify());
        assertFalse(ReminderDecision.evaluate("root", snapshot("abc", Set.of("new"), 200), options, h).shouldNotify());
    }
    @Test public void restoredHistorySuppressesDuplicates() {
        assertFalse(ReminderDecision.evaluate("root", snapshot(), new ReminderOptions(), new ReminderHistory("root", "abc", true, Set.of("new"))).shouldNotify());
    }
    @Test public void thresholdRepeatsAfterConfiguredInterval() {
        ReminderOptions options = new ReminderOptions(true, true, 100);
        options.repeatMinutes = 2;
        ReminderHistory history = new ReminderHistory();
        long firstShown = 1_000_000;
        ReminderReason first = ReminderDecision.evaluate("root", snapshot(), options, history, firstShown);
        ReminderDecision.acknowledge(first, history, firstShown);

        ReminderHistory restored = history.copy();
        assertFalse(ReminderDecision.evaluate("root", snapshot(), options, restored, firstShown + 119_999).shouldNotify());
        assertFalse(ReminderDecision.evaluate("root", snapshot("abc", Set.of("new"), 99),
                options, restored, firstShown + 120_000).shouldNotify());
        ReminderReason repeat = ReminderDecision.evaluate("root", snapshot(), options, restored, firstShown + 120_000);
        assertTrue(repeat.thresholdReached());
        assertTrue(repeat.newFiles().isEmpty());
    }
    @Test public void changedRepositoryResetsHistory() {
        assertTrue(ReminderDecision.evaluate("other", snapshot(), new ReminderOptions(), new ReminderHistory("root", "abc", true, Set.of("new"))).shouldNotify());
    }
}
