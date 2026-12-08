package ru.alferov.commitreminder;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;

/**
 * Project-specific settings with independent toggles and positive integer validation.
 */
public final class ReminderConfigurable implements Configurable {
    private final Project project;
    private JCheckBox newFiles;
    private JCheckBox lines;
    private JTextField threshold;
    private JTextField repeatMinutes;

    public ReminderConfigurable(Project project) {
        this.project = project;
    }

    @Override
    public @NotNull String getDisplayName() {
        return "Commit Reminder";
    }

    /**
     * Creates controls lazily and restores persisted values.
     */
    @Override
    public JComponent createComponent() {
        newFiles = new JCheckBox("Напоминать о новых текстовых файлах");
        lines = new JCheckBox("Напоминать по количеству добавленных строк");
        threshold = new JTextField(10);
        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        fields.add(newFiles);
        fields.add(lines);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel label = new JLabel("Порог добавленных строк:");
        label.setLabelFor(threshold);
        row.add(label);
        row.add(threshold);
        fields.add(row);
        fields.add(new JLabel("Учитывается сохранённое содержимое. По умолчанию: 100 строк."));
        repeatMinutes = new JTextField(10);
        JPanel repeatRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel repeatLabel = new JLabel("Повтор напоминания о строках (минуты):");
        repeatLabel.setLabelFor(repeatMinutes);
        repeatRow.add(repeatLabel);
        repeatRow.add(repeatMinutes);
        fields.add(repeatRow);
        fields.add(new JLabel("0 — один раз до смены HEAD."));
        reset();
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(fields, BorderLayout.NORTH);
        return panel;
    }

    @Override
    public boolean isModified() {
        if (newFiles == null) return false;
        ReminderOptions options = project.getService(ReminderSettings.class).getState();
        return newFiles.isSelected() != options.newFilesEnabled || lines.isSelected() != options.linesEnabled
                || !threshold.getText().trim().equals(Integer.toString(options.threshold))
                || !repeatMinutes.getText().trim().equals(Integer.toString(options.repeatMinutes));
    }

    /**
     * Rejects invalid input before writing settings or scheduling checks.
     */
    @Override
    public void apply() throws ConfigurationException {
        int value;
        try {
            value = Integer.parseInt(threshold.getText().trim());
        } catch (NumberFormatException error) {
            throw invalidThreshold();
        }
        if (value <= 0) throw invalidThreshold();
        ReminderOptions options = new ReminderOptions(newFiles.isSelected(), lines.isSelected(), value);
        try {
            options.repeatMinutes = Integer.parseInt(repeatMinutes.getText().trim());
        } catch (NumberFormatException error) {
            throw invalidRepeatMinutes();
        }
        if (options.repeatMinutes < 0) throw invalidRepeatMinutes();
        project.getService(ReminderSettings.class).loadState(options);
        project.getService(ReminderProjectService.class).requestCheck();
    }

    private ConfigurationException invalidThreshold() {
        return new ConfigurationException("Порог должен быть целым числом от 1 до 2147483647.");
    }

    private ConfigurationException invalidRepeatMinutes() {
        return new ConfigurationException("Интервал должен быть целым числом от 0 до 2147483647 минут.");
    }

    @Override
    public void reset() {
        if (newFiles == null) return;
        ReminderOptions options = project.getService(ReminderSettings.class).getState();
        newFiles.setSelected(options.newFilesEnabled);
        lines.setSelected(options.linesEnabled);
        threshold.setText(Integer.toString(options.threshold));
        repeatMinutes.setText(Integer.toString(options.repeatMinutes));
    }

    @Override
    public void disposeUIResources() {
        newFiles = null;
        lines = null;
        threshold = null;
        repeatMinutes = null;
    }
}
