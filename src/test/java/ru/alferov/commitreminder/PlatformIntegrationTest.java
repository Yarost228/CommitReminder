package ru.alferov.commitreminder;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.actionSystem.impl.SimpleDataContext;
import com.intellij.openapi.extensions.ExtensionPointName;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Checks actual IntelliJ service injection, startup registration, notifications and settings controls. */
public final class PlatformIntegrationTest extends BasePlatformTestCase {
    public void testProjectServicesAndDefaults() {
        assertEquals(100, getProject().getService(ReminderSettings.class).getState().threshold);
        assertTrue(getProject().getService(ReminderSettings.class).getState().newFilesEnabled);
        assertTrue(getProject().getService(ReminderSettings.class).getState().linesEnabled);
        assertSame(getProject().getService(ReminderHistoryStore.class), getProject().getService(ReminderHistoryStore.class));
        getProject().getService(ReminderProjectService.class).start();
    }
    public void testJavaStartupRegistration() {
        ReminderStartupActivity activity = ExtensionPointName.<Object>create("com.intellij.postStartupActivity")
                .findExtension(ReminderStartupActivity.class);
        assertNotNull(activity);
        activity.runActivity(getProject());
    }
    public void testNotificationCombinesReasonsAndCloses() {
        assertNotNull(NotificationGroupManager.getInstance().getNotificationGroup("Commit Reminder"));
        Notification notification = ReminderNotifications.show(getProject(), new ReminderReason(Set.of("new.txt"), true, 100));
        try {
            assertTrue(notification.getContent().contains("Новых текстовых файлов: 1"));
            assertTrue(notification.getContent().contains("100"));
            assertEquals(List.of("Открыть окно коммита", "Закрыть"), notification.getActions().stream().map(AnAction::getTemplateText).toList());
            NotificationAction close = (NotificationAction) notification.getActions().getLast();
            DataContext data = SimpleDataContext.getSimpleContext(CommonDataKeys.PROJECT, getProject());
            close.actionPerformed(AnActionEvent.createEvent(close, data, close.getTemplatePresentation().clone(), ActionPlaces.UNKNOWN, ActionUiKind.NONE, null), notification);
            assertTrue(notification.isExpired());
        } finally { notification.expire(); }
    }
    public void testSettingsValidateAndPersistIntoProjectService() throws Exception {
        ReminderConfigurable configurable = new ReminderConfigurable(getProject());
        try {
            JTextField input = descendants(configurable.createComponent()).stream().filter(JTextField.class::isInstance)
                    .map(JTextField.class::cast).findFirst().orElseThrow();
            for (String invalid : List.of("0", "-1", "1.5", "text", "2147483648")) {
                input.setText(invalid);
                try { configurable.apply(); fail("Invalid threshold accepted: " + invalid); }
                catch (ConfigurationException expected) { assertEquals(100, getProject().getService(ReminderSettings.class).getState().threshold); }
            }
            input.setText("42"); configurable.apply();
            assertEquals(42, getProject().getService(ReminderSettings.class).getState().threshold);
            assertFalse(configurable.isModified());
            input.setText("5"); configurable.reset(); assertEquals("42", input.getText());
        } finally { configurable.disposeUIResources(); }
    }
    private List<Component> descendants(Component component) {
        List<Component> result = new ArrayList<>(); result.add(component);
        if (component instanceof Container container)
            for (Component child : container.getComponents()) result.addAll(descendants(child));
        return result;
    }
}
