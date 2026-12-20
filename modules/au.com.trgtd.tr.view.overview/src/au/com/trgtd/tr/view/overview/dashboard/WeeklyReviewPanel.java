/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import au.com.trgtd.tr.view.collect.CollectThoughtsAction;
import au.com.trgtd.tr.view.collect.screen.CollectThoughtsTopComponent;
import au.com.trgtd.tr.view.goals.GoalsAction;
import au.com.trgtd.tr.view.goals.GoalsTopComponent;
import au.com.trgtd.tr.view.notes.NotesEditorPanel;
import au.com.trgtd.tr.view.process.ProcessThoughtsAction;
import au.com.trgtd.tr.view.projects.ProjectsAction;
import au.com.trgtd.tr.view.projects.ProjectsTreeTopComponent;
import au.com.trgtd.tr.view.projects.actions.SingleActionsTopComponent;
import au.com.trgtd.tr.view.reference.ReferenceAddAction;
import au.com.trgtd.tr.view.someday.FuturesAction;
import au.com.trgtd.tr.view.someday.screen.SomedaysTopComponent;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import org.openide.util.NbBundle;
import org.openide.util.actions.CallableSystemAction;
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

/** Modeless review panel: navigation is checked against the current data every time. */
final class WeeklyReviewPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    enum Step { INBOX, CAPTURE, ACTIONS, PAST, UPCOMING, WAITING, PROJECTS, CHECKLISTS, SOMEDAY, IDEAS }
    record Row(String label, Object item) {
        @Override public String toString() { return label; }
    }

    private final Data data;
    private final Runnable finish;
    private final JLabel title = new JLabel();
    private final JTextArea instructions = new JTextArea();
    private final JLabel status = new JLabel(" ");
    private final DefaultListModel<Row> rows = new DefaultListModel<>();
    private final JList<Row> list = new JList<>(rows);
    private final JButton back = new JButton(msg("weekly.back"));
    private final JButton next = new JButton();
    private int step;
    private WeeklyReviewModel snapshot;

    WeeklyReviewPanel(Data data, Runnable finish) {
        super(new BorderLayout(8, 8));
        this.data = data;
        this.finish = finish;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        setPreferredSize(new Dimension(790, 590));
        JPanel header = new JPanel(new BorderLayout(0, 6));
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 3));
        header.add(title, BorderLayout.NORTH);
        instructions.setEditable(false);
        instructions.setFocusable(false);
        instructions.setOpaque(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        instructions.setFont(title.getFont().deriveFont(Font.PLAIN));
        header.add(instructions, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && list.locationToIndex(event.getPoint()) >= 0) {
                    openSelected();
                }
            }
        });
        add(new JScrollPane(list), BorderLayout.CENTER);

        JPanel controls = new JPanel(new BorderLayout());
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JButton open = new JButton(msg("weekly.open"));
        open.addActionListener(event -> openSelected());
        JButton addAction = new JButton(msg("weekly.add.action"));
        addAction.addActionListener(event -> addAction());
        JButton addProject = new JButton(msg("weekly.add.project"));
        addProject.addActionListener(event -> addProject());
        JButton addReference = new JButton(msg("weekly.add.reference"));
        addReference.addActionListener(event -> {
            if (sameData()) {
                perform(ReferenceAddAction.class);
                refresh();
            }
        });
        JButton process = new JButton(msg("weekly.process"));
        process.addActionListener(event -> {
            if (sameData()) {
                hideForNavigation();
                perform(ProcessThoughtsAction.class);
            }
        });
        JButton refresh = new JButton(msg("weekly.refresh"));
        refresh.addActionListener(event -> refresh());
        for (JButton button : new JButton[]{open, addAction, addProject, addReference, process, refresh}) {
            tools.add(button);
        }
        controls.add(tools, BorderLayout.NORTH);
        JPanel navigation = new JPanel(new BorderLayout());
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
        rows.clear();
        back.setEnabled(step > 0);
        next.setText(msg(step == Step.values().length - 1 ? "weekly.finish" : "weekly.next"));
        Step current = Step.values()[step];
        String key = current.name().toLowerCase(java.util.Locale.ROOT);
        title.setText(msg("weekly.step", step + 1, Step.values().length, msg("weekly." + key)));
        instructions.setText(msg("weekly." + key + ".help"));
        if (!sameData()) {
            status.setText(msg("weekly.file.changed"));
            next.setEnabled(false);
            return;
        }
        next.setEnabled(true);
        snapshot = WeeklyReviewModel.build(data, LocalDate.now(), ZoneId.systemDefault(),
                current == Step.PAST || current == Step.UPCOMING, current == Step.CHECKLISTS);
        status.setText(blockingMessage(current, snapshot));
        switch (current) {
            case INBOX -> snapshot.inbox.forEach(item -> row(item.getDescription(), item));
            case ACTIONS -> snapshot.actions.forEach(item -> row(item.getDescription(), item));
            case PAST -> calendar(false);
            case UPCOMING -> calendar(true);
            case WAITING -> snapshot.waiting.forEach(item -> row(item.getDescription(), item));
            case PROJECTS -> {
                snapshot.missingActions.forEach(project -> row(msg("weekly.missing.row", project.getDescription()), project));
                snapshot.projects.stream().filter(project -> !snapshot.missingActions.contains(project))
                        .forEach(project -> row(msg("weekly.project.row", project.getDescription()), project));
                snapshot.goals.forEach(goal -> row(msg("weekly.goal.row", goal.getDescr()), goal));
            }
            case CHECKLISTS -> snapshot.checklists.forEach(item ->
                    row(msg("weekly.checklist.row", msg("weekly.type." + item.type()), item.description()), item));
            case SOMEDAY -> snapshot.someday.forEach(item -> row(item.getDescription(), item));
            case IDEAS -> {
                if (!snapshot.inbox.isEmpty()) {
                    snapshot.inbox.forEach(item -> row(item.getDescription(), item));
                } else {
                    snapshot.missingActions.forEach(project ->
                            row(msg("weekly.missing.row", project.getDescription()), project));
                }
            }
            default -> { }
        }
    }

    private void calendar(boolean upcoming) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("EEE d MMM yyyy HH:mm");
        ZoneId zone = ZoneId.systemDefault();
        for (WeeklyReviewModel.CalendarRow item : snapshot.calendar) {
            LocalDate day = item.start().toInstant().atZone(zone).toLocalDate();
            if (upcoming == !day.isBefore(snapshot.nextWeek)) {
                String date = item.allDay() ? day.toString() : format.format(item.start().toInstant().atZone(zone));
                row(date + "  " + item.description(), item.action());
            }
        }
    }

    private void row(String label, Object value) {
        rows.addElement(new Row(label == null ? "" : label, value));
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
        String message = blockingMessage(Step.values()[step], snapshot);
        if (!message.isBlank()) {
            refresh();
            return;
        }
        if (step == Step.values().length - 1) {
            finish.run();
        } else {
            step++;
            refresh();
        }
    }

    private boolean sameData() {
        return DataLookup.instance().lookup(Data.class) == data;
    }

    private void openSelected() {
        if (!sameData()) {
            refresh();
            return;
        }
        Row selected = list.getSelectedValue();
        if (selected == null) {
            return;
        }
        Object item = selected.item();
        if (item instanceof WeeklyReviewModel.ChecklistRow checklist) {
            openNotes(checklist);
        } else if (item instanceof Project project) {
            hideForNavigation();
            perform(ProjectsAction.class);
            EventQueue.invokeLater(() -> ProjectsTreeTopComponent.findInstance().select(project));
        } else if (item instanceof Action action) {
            hideForNavigation();
            perform(ProjectsAction.class);
            EventQueue.invokeLater(() -> {
                if (action.isSingleAction()) {
                    SingleActionsTopComponent.findInstance().setShowDone(action.isDone());
                    SingleActionsTopComponent.findInstance().select(action);
                } else {
                    ProjectsTreeTopComponent.findInstance().setShowDone(action.isDone());
                    ProjectsTreeTopComponent.findInstance().select(action);
                }
            });
        } else if (item instanceof Goal goal) {
            hideForNavigation();
            perform(GoalsAction.class);
            EventQueue.invokeLater(() -> {
                GoalCtrl controller = GoalsCtrlLookup.getGoalsCtrl().getGoalCtrl(goal.getID());
                if (controller != null) {
                    GoalsTopComponent.findInstance().select(controller);
                }
            });
        } else if (item instanceof Thought thought) {
            hideForNavigation();
            perform(CollectThoughtsAction.class);
            EventQueue.invokeLater(() -> CollectThoughtsTopComponent.findInstance().select(thought));
        } else if (item instanceof Future future) {
            hideForNavigation();
            perform(FuturesAction.class);
            EventQueue.invokeLater(() -> SomedaysTopComponent.findInstance().select(future));
        }
    }

    private void hideForNavigation() {
        java.awt.Window window = javax.swing.SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.setVisible(false);
        }
    }

    private void openNotes(WeeklyReviewModel.ChecklistRow row) {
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

    private void addAction() {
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
        Row selected = list.getSelectedValue();
        if (selected != null && selected.item() instanceof Project project) {
            for (int i = 0; i < choices.getSize(); i++) {
                if (choices.getElementAt(i).project() == project) {
                    target.setSelectedIndex(i);
                }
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

    private static JPanel form(String firstLabel, java.awt.Component first,
            String secondLabel, java.awt.Component second) {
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

    private static void perform(Class<? extends CallableSystemAction> type) {
        CallableSystemAction action = SystemAction.get(type);
        if (action != null && action.isEnabled()) {
            action.performAction();
        }
    }

    private static String msg(String key, Object... args) {
        return NbBundle.getMessage(WeeklyReviewPanel.class, key, args);
    }
}
