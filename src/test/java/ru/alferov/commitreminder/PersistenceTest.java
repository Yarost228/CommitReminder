package ru.alferov.commitreminder;

import com.intellij.openapi.util.JDOMUtil;
import com.intellij.util.xmlb.XmlSerializer;
import org.junit.Test;
import java.util.Set;
import java.util.Map;
import static org.junit.Assert.*;

public final class PersistenceTest {
    @Test public void settingsXmlRoundTrip() {
        ReminderOptions source = new ReminderOptions(false, true, 42);
        assertEquals(source, XmlSerializer.deserialize(XmlSerializer.serialize(source), ReminderOptions.class));
    }
    @Test public void historyXmlRoundTrip() {
        ReminderHistory source = new ReminderHistory("root", "abc", true, Set.of("file\tname", "русский"));
        assertEquals(source, XmlSerializer.deserialize(XmlSerializer.serialize(source), ReminderHistory.class));
    }
    @Test public void unbornHistoryXmlRoundTrip() {
        ReminderHistory source = new ReminderHistory("root", null, true, Set.of("new"));
        assertEquals(source, XmlSerializer.deserialize(XmlSerializer.serialize(source), ReminderHistory.class));
    }
    @Test public void invalidStoredThreshold() {
        ReminderSettings settings = new ReminderSettings(); settings.loadState(new ReminderOptions(true, true, 0));
        assertEquals(1, settings.getState().threshold);
    }
    @Test public void detachedHistorySnapshots() {
        ReminderHistoryStore store = new ReminderHistoryStore(); ReminderHistory source = new ReminderHistory("", null, false, Set.of("file"));
        store.loadState(source); source.notifiedFiles.clear(); store.getState().notifiedFiles.clear();
        assertEquals(Set.of("file"), store.getState().notifiedFiles);
    }
    @Test public void readsExistingSettingsXml() throws Exception {
        ReminderOptions restored = XmlSerializer.deserialize(JDOMUtil.load("""
                <ReminderOptions><option name="newFilesEnabled" value="false"/>
                <option name="linesEnabled" value="true"/><option name="threshold" value="42"/></ReminderOptions>
                """), ReminderOptions.class);
        assertEquals(new ReminderOptions(false, true, 42), restored);
    }
    @Test public void readsExistingHistoryXml() throws Exception {
        ReminderHistory restored = XmlSerializer.deserialize(JDOMUtil.load("""
                <ReminderHistory><option name="repository" value="root"/><option name="head" value="abc"/>
                <option name="thresholdNotified" value="true"/><option name="notifiedFiles"><set>
                <option value="new"/></set></option></ReminderHistory>
                """), ReminderHistory.class);
        assertEquals(new ReminderHistory("root", "abc", true, Set.of("new")), restored);
        assertFalse(ReminderDecision.evaluate("root", new GitSnapshot("abc", Map.of("new", 100L), Set.of("new")),
                new ReminderOptions(), restored).shouldNotify());
    }
}
