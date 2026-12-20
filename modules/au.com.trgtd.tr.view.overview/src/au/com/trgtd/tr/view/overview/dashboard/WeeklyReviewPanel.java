/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import au.com.trgtd.tr.view.actn.ActionPanel;
import au.com.trgtd.tr.view.goals.dialog.GoalDialog;
import au.com.trgtd.tr.view.notes.NotesEditorPanel;
import au.com.trgtd.tr.view.process.ProcessPanel;
import au.com.trgtd.tr.view.project.ProjectPanel;
import au.com.trgtd.tr.view.reference.ReferenceAddAction;
import au.com.trgtd.tr.view.someday.screen.SomedayNode;
import au.com.trgtd.tr.view.someday.screen.SomedayPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import org.openide.util.NbBundle;
import org.openide.util.actions.SystemAction;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.Item.Notable;
import tr.model.action.Action;
import tr.model.future.Future;
import tr.model.goals.ctrl.GoalCtrl;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.goals.data.Goal;
import tr.model.project.Project;
import tr.model.thought.Thought;
import tr.model.topic.Topic;

/** Modeless review panel: navigation is checked against the current data every time. */
final class WeeklyReviewPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    enum Step { INBOX, CAPTURE, ACTIONS, PAST, UPCOMING, WAITING, PROJECTS, CHECKLISTS, SOMEDAY, IDEAS }

    private final Data data;
    private final Runnable finish;
    private final JLabel title = new JLabel();
    private final JLabel phase = new JLabel();
    private final JTextArea instructions = new JTextArea();
    private final JLabel status = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar(0, Step.values().length);
    private final JPanel content = new JPanel();
    private final JScrollPane scroll = new JScrollPane(content);
    private final JButton back = new JButton(msg("weekly.back"));
    private final JButton next = new JButton();
    private ProcessPanel processPanel;
    private int step;
    private int returnAfterInbox = -1;
    private WeeklyReviewModel snapshot;

    WeeklyReviewPanel(Data data, Runnable finish) {
        super(new BorderLayout(10, 10));
        this.data = data;
        this.finish = finish;
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        setPreferredSize(new Dimension(1080, 760));

        JPanel header = new JPanel(new BorderLayout(0, 5));
        phase.setForeground(DashboardPanel.linkColor());
        phase.setFont(phase.getFont().deriveFont(Font.BOLD));
        header.add(phase, BorderLayout.NORTH);
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 4));
        JPanel heading = new JPanel(new BorderLayout(0, 5));
        heading.add(title, BorderLayout.NORTH);
        instructions.setEditable(false);
        instructions.setFocusable(false);
        instructions.setOpaque(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        instructions.setFont(title.getFont().deriveFont(Font.PLAIN));
        heading.add(instructions, BorderLayout.CENTER);
        header.add(heading, BorderLayout.CENTER);
        progress.setStringPainted(false);
        progress.setPreferredSize(new Dimension(100, 6));
        header.add(progress, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        add(scroll, BorderLayout.CENTER);

        JPanel controls = new JPanel(new BorderLayout(0, 5));
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        JButton addAction = new JButton(msg("weekly.add.action"));
        addAction.addActionListener(event -> addAction(null));
        JButton addProject = new JButton(msg("weekly.add.project"));
        addProject.addActionListener(event -> addProject());
        JButton addReference = new JButton(msg("weekly.add.reference"));
        addReference.addActionListener(event -> {
            if (sameData()) {
                SystemAction.get(ReferenceAddAction.class).performAction();
                refresh();
            } else {
                refresh();
            }
        });
        JButton refresh = new JButton(msg("weekly.refresh"));
        refresh.addActionListener(event -> refresh());
        tools.add(addAction);
        tools.add(addProject);
        tools.add(addReference);
        tools.add(refresh);
        controls.add(tools, BorderLayout.NORTH);
        JPanel navigation = new JPanel(new BorderLayout());
        status.setForeground(new Color(0xa0, 0x50, 0x10));
        navigation.add(status, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        back.addActionListener(event -> {
            if (step > 0) {
                step--;
                refresh();
            }
        });
        next.addActionListener(event -> advance());
        buttons.add(back);
        buttons.add(next);
        navigation.add(buttons, BorderLayout.EAST);
        controls.add(navigation, BorderLayout.SOUTH);
        add(controls, BorderLayout.SOUTH);
        refresh();
    }

    void refresh() {
        content.removeAll();
        back.setEnabled(step > 0);
        next.setText(msg(step == Step.values().length - 1 ? "weekly.finish" : "weekly.next"));
        Step current = Step.values()[step];
        String key = current.name().toLowerCase(Locale.ROOT);
        phase.setText(msg(step < 2 ? "weekly.phase.clear" : step < 9
                ? "weekly.phase.current" : "weekly.phase.creative"));
        title.setText(msg("weekly.step", step + 1, Step.values().length, msg("weekly." + key)));
        progress.setValue(step + 1);
        instructions.setText(msg("weekly." + key + ".help"));
        if (!sameData()) {
            processPanel = null;
            status.setText(msg("weekly.file.changed"));
            next.setEnabled(false);
            content.revalidate();
            content.repaint();
            return;
        }
        next.setEnabled(true);
        snapshot = WeeklyReviewModel.build(data, LocalDate.now(), ZoneId.systemDefault(),
                current == Step.PAST || current == Step.UPCOMING, current == Step.CHECKLISTS);
        status.setText(blockingMessage(current, snapshot));
        if (current != Step.INBOX) {
            processPanel = null;
        }
        switch (current) {
            case INBOX -> inbox();
            case CAPTURE -> capture();
            case ACTIONS -> {
                JPanel card = section(msg("weekly.actions"));
                snapshot.actions.forEach(action -> actionRow(card, action));
                if (snapshot.actions.isEmpty()) {
                    empty(card, msg("weekly.actions.empty"));
                }
            }
            case PAST -> calendar(snapshot.firstDay, snapshot.nextWeek);
            case UPCOMING -> calendar(snapshot.nextWeek, snapshot.endExclusive);
            case WAITING -> {
                JPanel card = section(msg("weekly.waiting"));
                snapshot.waiting.forEach(action -> actionRow(card, action));
                if (snapshot.waiting.isEmpty()) {
                    empty(card, msg("weekly.waiting.empty"));
                }
            }
            case PROJECTS -> projects();
            case CHECKLISTS -> {
                JPanel card = section(msg("weekly.checklists"));
                snapshot.checklists.forEach(item -> itemRow(card,
                        msg("weekly.checklist.row", msg("weekly.type." + item.type()), item.description()),
                        msg("weekly.edit.notes"), () -> openNotes(item)));
                if (snapshot.checklists.isEmpty()) {
                    empty(card, msg("weekly.checklists.empty"));
                }
            }
            case SOMEDAY -> {
                JPanel card = section(msg("weekly.someday"));
                snapshot.someday.forEach(item -> {
                    JPanel buttons = itemRow(card, item.getDescription(), msg("weekly.edit"),
                            () -> editFuture(item));
                    rowButton(buttons, msg("weekly.someday.activate"), () -> reprocessFuture(item));
                    rowButton(buttons, msg("weekly.delete"), () -> deleteFuture(item));
                });
                if (snapshot.someday.isEmpty()) {
                    empty(card, msg("weekly.someday.empty"));
                }
            }
            case IDEAS -> finishReview();
        }
        for (Component child : content.getComponents()) {
            if (current != Step.INBOX && child instanceof DashboardPanel.DashboardCard card) {
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
            }
        }
        content.add(Box.createVerticalGlue());
        content.revalidate();
        content.repaint();
    }

    private void inbox() {
        if (snapshot.inbox.isEmpty()) {
            processPanel = null;
            empty(msg("weekly.inbox.empty"));
            return;
        }
        JPanel card = section(msg("weekly.inbox.count", snapshot.inbox.size()));
        if (processPanel == null) {
            processPanel = new ProcessPanel(node -> { });
        } else {
            processPanel.refreshIfNeeded();
        }
        processPanel.setAlignmentX(LEFT_ALIGNMENT);
        card.add(processPanel);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 5));
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);
        JButton process = new JButton(msg("weekly.process.item"));
        process.addActionListener(event -> {
            if (sameData()) {
                processPanel.process();
            }
            refresh();
        });
        JButton another = new JButton(msg("weekly.process.another"));
        another.addActionListener(event -> {
            if (sameData()) {
                if (processPanel.canProcessAdd()) {
                    processPanel.processAdd();
                } else {
                    JOptionPane.showMessageDialog(this, msg("weekly.process.another.unavailable"),
                            msg("weekly.title"), JOptionPane.INFORMATION_MESSAGE);
                }
            }
            refresh();
        });
        buttons.add(process);
        buttons.add(another);
        card.add(buttons);
    }

    private void capture() {
        empty(msg("weekly.capture.prompt"));
        JPanel areas = section(msg("weekly.areas.heading"));
        if (snapshot.areas.isEmpty()) {
            empty(areas, msg("weekly.areas.empty"));
            return;
        }
        for (Topic topic : snapshot.areas) {
            JLabel label = new JLabel();
            label.putClientProperty("html.disable", Boolean.TRUE);
            label.setText(topic.getName());
            label.setName("weekly.area");
            label.setOpaque(true);
            label.setBackground(topic.getBackground());
            label.setForeground(topic.getForeground());
            label.setBorder(BorderFactory.createEmptyBorder(5, 9, 5, 9));
            label.setAlignmentX(LEFT_ALIGNMENT);
            label.setMaximumSize(new Dimension(Integer.MAX_VALUE, label.getPreferredSize().height));
            areas.add(label);
            areas.add(Box.createVerticalStrut(4));
        }
    }

    private void projects() {
        JPanel projects = section(msg("weekly.projects.heading"));
        for (Project project : snapshot.missingActions) {
            projectRow(projects, project, true);
        }
        snapshot.projects.stream().filter(project -> !snapshot.missingActions.contains(project))
                .forEach(project -> projectRow(projects, project, false));
        if (snapshot.projects.isEmpty()) {
            empty(projects, msg("weekly.projects.empty"));
        }
        JPanel goals = section(msg("weekly.goals.heading"));
        snapshot.goals.forEach(goal -> itemRow(goals, goal.getDescr(), msg("weekly.edit"),
                () -> editGoal(goal)));
        if (snapshot.goals.isEmpty()) {
            empty(goals, msg("weekly.goals.empty"));
        }
    }

    private void finishReview() {
        if (!snapshot.inbox.isEmpty()) {
            JPanel card = section(msg("weekly.inbox"));
            empty(card, msg("weekly.return.inbox"));
        }
        if (!snapshot.missingActions.isEmpty()) {
            JPanel card = section(msg("weekly.projects.heading"));
            snapshot.missingActions.forEach(project -> projectRow(card, project, true));
        }
        if (snapshot.inbox.isEmpty() && snapshot.missingActions.isEmpty()) {
            empty(msg("weekly.ready"));
        }
    }

    private void actionRow(JPanel card, Action action) {
        itemRow(card, action.getDescription(), msg("weekly.edit"), () -> editAction(action));
    }

    private void projectRow(JPanel card, Project project, boolean missing) {
        String label = missing ? msg("weekly.missing.row", project.getDescription()) : project.getDescription();
        JPanel buttons = itemRow(card, label, msg("weekly.edit"), () -> editProject(project));
        rowButton(buttons, msg("weekly.add.action"), () -> addAction(project));
    }

    private void calendar(LocalDate start, LocalDate end) {
        ZoneId zone = ZoneId.systemDefault();
        DateTimeFormatter dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault());
        DateTimeFormatter timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        for (LocalDate week = start; week.isBefore(end); week = week.plusWeeks(1)) {
            JPanel card = section(msg("weekly.calendar.week",
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(week)));
            JPanel days = new JPanel(new GridLayout(1, 7, 4, 0));
            days.setOpaque(false);
            days.setAlignmentX(LEFT_ALIGNMENT);
            for (int i = 0; i < 7; i++) {
                LocalDate day = week.plusDays(i);
                JPanel cell = new JPanel();
                cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
                Color border = UIManager.getColor("Separator.foreground");
                cell.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(border == null ? Color.LIGHT_GRAY : border),
                        BorderFactory.createEmptyBorder(6, 5, 6, 5)));
                JLabel heading = new JLabel(dayFormat.format(day));
                heading.setFont(heading.getFont().deriveFont(Font.BOLD));
                if (day.equals(LocalDate.now(zone))) {
                    heading.setForeground(DashboardPanel.linkColor());
                }
                cell.add(heading);
                for (WeeklyReviewModel.CalendarRow event : snapshot.calendar) {
                    if (occursOn(event, day, zone)) {
                        String time = event.allDay() ? msg("weekly.calendar.all.day")
                                : event.start().toInstant().atZone(zone).toLocalDate().equals(day)
                                ? timeFormat.format(event.start().toInstant().atZone(zone))
                                : msg("weekly.calendar.continues");
                        JButton button = linkButton("<html><body width='110'><b>" + DashboardPanel.escape(time) + "</b><br>"
                                + DashboardPanel.escape(event.description()) + "</body></html>", () -> editAction(event.action()));
                        button.setName("weekly.calendar.event");
                        button.setAlignmentX(LEFT_ALIGNMENT);
                        cell.add(Box.createVerticalStrut(5));
                        cell.add(button);
                    }
                }
                cell.add(Box.createVerticalGlue());
                days.add(cell);
            }
            card.add(Box.createVerticalStrut(6));
            card.add(days);
        }
    }

    static boolean occursOn(WeeklyReviewModel.CalendarRow event, LocalDate day, ZoneId zone) {
        var start = event.start().toInstant();
        var end = event.end().toInstant();
        var dayStart = day.atStartOfDay(zone).toInstant();
        var dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant();
        return start.isBefore(dayEnd) && (end.isAfter(dayStart)
                || !end.isAfter(start) && !start.isBefore(dayStart));
    }

    private JPanel section(String heading) {
        JPanel card = new DashboardPanel.DashboardCard(10, 12);
        JLabel label = new JLabel(heading);
        label.setForeground(DashboardPanel.linkColor());
        label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + 1));
        label.setAlignmentX(LEFT_ALIGNMENT);
        card.add(label);
        card.add(Box.createVerticalStrut(5));
        content.add(card);
        content.add(Box.createVerticalStrut(10));
        return card;
    }

    private void empty(String text) {
        JPanel card = section(msg("weekly.title"));
        empty(card, text);
    }

    private static void empty(JPanel card, String text) {
        JLabel label = new JLabel(text);
        label.setAlignmentX(LEFT_ALIGNMENT);
        card.add(label);
    }

    private static JPanel itemRow(JPanel card, String label, String actionLabel, Runnable action) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        JButton item = linkButton(label == null ? "" : label, action);
        item.setToolTipText(actionLabel);
        row.add(item, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 4, 0));
        buttons.setOpaque(false);
        row.add(buttons, BorderLayout.EAST);
        card.add(row);
        return buttons;
    }

    private static void rowButton(JPanel buttons, String label, Runnable action) {
        JButton button = new JButton(label);
        button.addActionListener(event -> action.run());
        buttons.add(button);
    }

    private static JButton linkButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setHorizontalAlignment(SwingConstants.LEADING);
        button.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        button.setContentAreaFilled(false);
        button.setForeground(DashboardPanel.linkColor());
        button.addActionListener(event -> action.run());
        return button;
    }

    static String blockingMessage(Step step, WeeklyReviewModel model) {
        if ((step == Step.INBOX || step == Step.IDEAS) && !model.inbox.isEmpty()) {
            return msg("weekly.block.inbox", model.inbox.size());
        }
        if ((step == Step.PROJECTS || step == Step.IDEAS) && !model.missingActions.isEmpty()) {
            return msg("weekly.block.projects", model.missingActions.size());
        }
        return " ";
    }

    void advance() {
        if (!sameData()) {
            refresh();
            return;
        }
        snapshot = WeeklyReviewModel.build(data, LocalDate.now(), ZoneId.systemDefault(), false, false);
        if (!blockingMessage(Step.values()[step], snapshot).isBlank()) {
            refresh();
            return;
        }
        if (step == Step.values().length - 1) {
            finish.run();
        } else if (step == Step.INBOX.ordinal() && returnAfterInbox >= 0) {
            step = returnAfterInbox;
            returnAfterInbox = -1;
            refresh();
            scroll.getVerticalScrollBar().setValue(0);
        } else {
            step++;
            refresh();
            scroll.getVerticalScrollBar().setValue(0);
        }
    }

    private boolean sameData() {
        return DataLookup.instance().lookup(Data.class) == data;
    }

    private void editAction(Action action) {
        if (!sameData()) {
            refresh();
            return;
        }
        ActionPanel editor = new ActionPanel();
        editor.initModel(action);
        try {
            showEditor(editor, msg("weekly.edit.action"));
        } finally {
            editor.disposeEditor();
            refresh();
        }
    }

    private void editProject(Project project) {
        if (!sameData()) {
            refresh();
            return;
        }
        ProjectPanel editor = new ProjectPanel();
        editor.initModel(project);
        try {
            showEditor(editor, msg("weekly.edit.project"));
        } finally {
            editor.disposeEditor();
            refresh();
        }
    }

    private void editGoal(Goal goal) {
        if (!sameData()) {
            refresh();
            return;
        }
        GoalCtrl controller = GoalsCtrlLookup.getGoalsCtrl().getGoalCtrl(goal.getID());
        if (controller != null) {
            new GoalDialog().showModifyDialog(controller);
        }
        refresh();
    }

    private void editFuture(Future future) {
        if (!sameData()) {
            refresh();
            return;
        }

        SomedayPanel editor = new SomedayPanel();
        editor.initModel(future);
        try {
            showEditor(editor, msg("weekly.edit.someday"));
        } finally {
            editor.flushTextEdits();
            editor.initModel(null);
            refresh();
        }
    }

    private void deleteFuture(Future future) {
        if (!sameData()) {
            refresh();
            return;
        }
        if (JOptionPane.showConfirmDialog(this, msg("weekly.someday.delete.confirm", future.getDescription()),
                msg("weekly.delete"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE)
                == JOptionPane.YES_OPTION && sameData()) {
            data.getFutureManager().remove(future);
        }
        refresh();
    }

    private void reprocessFuture(Future future) {
        if (!sameData()) {
            refresh();
            return;
        }
        if (JOptionPane.showConfirmDialog(this, msg("weekly.someday.activate.confirm", future.getDescription()),
                msg("weekly.someday.activate"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE)
                == JOptionPane.YES_OPTION && sameData()) {
            sendToInbox(future);
        } else {
            refresh();
        }
    }

    void sendToInbox(Future future) {
        if (sameData()) {
            new SomedayNode(future).reprocess();
            returnAfterInbox = step;
            step = Step.INBOX.ordinal();
        }
        refresh();
    }

    private void showEditor(Component editor, String title) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setPreferredSize(new Dimension(850, 620));
        holder.add(editor);
        JOptionPane.showMessageDialog(this, holder, title, JOptionPane.PLAIN_MESSAGE);
    }

    private void openNotes(WeeklyReviewModel.ChecklistRow row) {
        if (!sameData()) {
            refresh();
            return;
        }
        Object item = row.item();
        if (item instanceof Goal goal) {
            item = GoalsCtrlLookup.getGoalsCtrl().getGoalCtrl(goal.getID());
        }
        if (item == null) {
            refresh();
            return;
        }
        NotesEditorPanel editor = notesEditor(item);
        editor.setPreferredSize(new Dimension(650, 400));
        JOptionPane.showMessageDialog(this, editor, row.description(), JOptionPane.PLAIN_MESSAGE);
        if (item instanceof Notable) {
            editor.setNotable(null);
        }
        refresh();
    }

    static NotesEditorPanel notesEditor(Object item) {
        NotesEditorPanel editor = new NotesEditorPanel();
        if (item instanceof Notable notable) {
            editor.setNotable(notable);
            if (item instanceof GoalCtrl goal) {
                editor.addChangeListener(event -> goal.update());
            }
        } else if (item instanceof Thought thought) {
            editor.reset(thought.getNotes());
            editor.addChangeListener(event -> thought.setNotes(editor.getText()));
        } else {
            throw new IllegalArgumentException("Unsupported checklist owner: " + item);
        }
        return editor;
    }

    private void addAction(Project selectedProject) {
        if (!sameData()) {
            refresh();
            return;
        }
        snapshot = WeeklyReviewModel.build(data, LocalDate.now(), ZoneId.systemDefault(), false, false);
        JTextField description = new JTextField();
        DefaultComboBoxModel<ProjectChoice> choices = new DefaultComboBoxModel<>();
        choices.addElement(new ProjectChoice(null));
        for (Project project : snapshot.projects) {
            choices.addElement(new ProjectChoice(project));
        }
        JComboBox<ProjectChoice> target = new JComboBox<>(choices);
        for (int i = 0; i < choices.getSize(); i++) {
            if (choices.getElementAt(i).project() == selectedProject) {
                target.setSelectedIndex(i);
            }
        }
        JPanel form = form(msg("weekly.action.description"), description, msg("weekly.action.target"), target);
        while (true) {
            if (JOptionPane.showConfirmDialog(this, form, msg("weekly.add.action"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            if (!sameData()) {
                refresh();
                return;
            }
            if (!description.getText().isBlank()) {
                break;
            }
            error("weekly.error.description");
        }
        ProjectChoice choice = (ProjectChoice) target.getSelectedItem();
        Project parent = choice.project() == null ? data.getRootActions() : choice.project();
        Action action = new Action(data);
        action.setDescription(description.getText().strip());
        if (!parent.add(action)) {
            error("weekly.error.add");
        }
        refresh();
    }

    private void addProject() {
        if (!sameData()) {
            refresh();
            return;
        }
        JTextField description = new JTextField();
        JTextField actionText = new JTextField();
        JPanel form = form(msg("weekly.project.description"), description, msg("weekly.project.first.action"), actionText);
        while (true) {
            if (JOptionPane.showConfirmDialog(this, form, msg("weekly.add.project"),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            if (!sameData()) {
                refresh();
                return;
            }
            if (!description.getText().isBlank() && !actionText.getText().isBlank()) {
                break;
            }
            error("weekly.error.project");
        }
        Project project = new Project(data);
        project.setDescription(description.getText().strip());
        Action action = new Action(data);
        action.setDescription(actionText.getText().strip());
        if (!project.add(action) || !data.getRootProjects().add(project)) {
            error("weekly.error.add");
        }
        refresh();
    }

    private static JPanel form(String firstLabel, Component first, String secondLabel, Component second) {
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 5));
        form.add(new JLabel(firstLabel));
        form.add(first);
        form.add(new JLabel(secondLabel));
        form.add(second);
        return form;
    }

    private void error(String key) {
        JOptionPane.showMessageDialog(this, msg(key), msg("weekly.title"), JOptionPane.ERROR_MESSAGE);
    }

    private record ProjectChoice(Project project) {
        @Override public String toString() {
            return project == null ? msg("weekly.action.single") : project.getDescription();
        }
    }

    private static String msg(String key, Object... args) {
        return NbBundle.getMessage(WeeklyReviewPanel.class, key, args);
    }
}
