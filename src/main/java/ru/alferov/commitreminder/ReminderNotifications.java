package ru.alferov.commitreminder;

import com.intellij.notification.*;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.ActionPlaces;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.openapi.wm.WindowManager;

import java.util.ArrayList;
import java.util.List;

public final class ReminderNotifications {
    private ReminderNotifications() {
    }

    /**
     * Called on EDT; both reasons share one notification, and neither action commits automatically.
     */
    public static Notification show(Project project, ReminderReason reason) {
        List<String> message = new ArrayList<>();
        if (!reason.newFiles().isEmpty()) message.add("Новых текстовых файлов: " + reason.newFiles().size() + ".");
        if (reason.thresholdReached()) message.add("Достигнут порог добавленных строк: " + reason.totalAdded() + ".");
        message.add("Сохраните результат работы в Git.");
        Notification notification = NotificationGroupManager.getInstance().getNotificationGroup("Commit Reminder")
                .createNotification("Пора сделать коммит", String.join(" ", message), NotificationType.INFORMATION);
        notification.addAction(NotificationAction.createSimple("Открыть окно коммита", () -> {
            ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("Commit");
            if (window != null && window.isAvailable()) window.activate(null);
            else {
                ActionManager manager = ActionManager.getInstance();
                AnAction action = manager.getAction("CheckinProject");
                if (action != null) manager.tryToExecute(action, null,
                        WindowManager.getInstance().suggestParentWindow(project), ActionPlaces.UNKNOWN, true);
            }
            notification.expire();
        }));
        notification.addAction(NotificationAction.createSimple("Закрыть", notification::expire));
        notification.notify(project);
        return notification;
    }
}
