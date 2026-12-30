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
import au.com.trgtd.tr.swing.StyledString;
import au.com.trgtd.tr.swing.StyledStringRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumn;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import org.openide.util.NbBundle;
import org.openide.util.actions.SystemAction;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.Item.Notable;
import tr.model.action.Action;
import tr.model.action.ActionStateDelegated;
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
        if (current != Step.INBOX && current != Step.IDEAS) {
            processPanel = null;
        }
        switch (current) {
            case INBOX -> inbox();
            case CAPTURE -> capture();
            case ACTIONS -> {
                JPanel card = section(msg("weekly.actions"));
                if (snapshot.actions.isEmpty()) {
                    empty(card, msg("weekly.actions.empty"));
                } else {
                    actionTable(card, snapshot.actions, "weekly.actions.table");
                }
            }
            case PAST -> calendar(snapshot.firstDay, snapshot.nextWeek);
            case UPCOMING -> calendar(snapshot.nextWeek, snapshot.endExclusive);
            case WAITING -> {
                JPanel card = section(msg("weekly.waiting"));
                if (snapshot.waiting.isEmpty()) {
                    empty(card, msg("weekly.waiting.empty"));
                } else {
                    actionTable(card, snapshot.waiting, "weekly.waiting.table");
                }
            }
            case PROJECTS -> projects();
            case CHECKLISTS -> {
                JPanel card = section(msg("weekly.checklists"));
                if (snapshot.checklists.isEmpty()) {
                    empty(card, msg("weekly.checklists.empty"));
                } else {
                    itemList(card, snapshot.checklists,
                            item -> msg("weekly.checklist.row",
                                    msg("weekly.type." + item.type()), item.description()),
                            msg("weekly.edit.notes"), this::openNotes, "weekly.checklists.list");
                }
            }
            case SOMEDAY -> {
                JPanel card = section(msg("weekly.someday"));
                if (snapshot.someday.isEmpty()) {
                    empty(card, msg("weekly.someday.empty"));
                } else {
                    itemList(card, snapshot.someday, Future::getDescription, msg("weekly.edit"),
                            this::editFuture, "weekly.someday.list",
                            new ListAction<>(msg("weekly.someday.activate"), this::reprocessFuture),
                            new ListAction<>(msg("weekly.delete"), this::deleteFuture));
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
        addInboxProcessor(card);
    }

    private void addInboxProcessor(JPanel card) {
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
        if (snapshot.projects.isEmpty()) {
            empty(projects, msg("weekly.projects.empty"));
        } else {
            projectTree(projects, snapshot.projects);
        }
        JPanel goals = section(msg("weekly.goals.heading"));
        if (snapshot.goals.isEmpty()) {
            empty(goals, msg("weekly.goals.empty"));
        } else {
            itemList(goals, snapshot.goals, Goal::getDescr, msg("weekly.edit"),
                    this::editGoal, "weekly.goals.list");
        }
    }

    private void finishReview() {
        if (!snapshot.inbox.isEmpty()) {
            JPanel card = section(msg("weekly.inbox.count", snapshot.inbox.size()));
            empty(card, msg("weekly.return.inbox"));
            addInboxProcessor(card);
        }
        if (!snapshot.missingActions.isEmpty()) {
            JPanel card = section(msg("weekly.projects.heading"));
            projectTree(card, snapshot.missingActions);
        }
        if (snapshot.inbox.isEmpty() && snapshot.missingActions.isEmpty()) {
            empty(msg("weekly.ready"));
        }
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
                        JButton button = eventButton("<html><body width='110'><b>" + DashboardPanel.escape(time) + "</b><br>"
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

    private static JButton eventButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setHorizontalAlignment(SwingConstants.LEADING);
        button.addActionListener(event -> action.run());
        return button;
    }

    private void actionTable(JPanel card, List<Action> actions, String name) {
        String[] headings = {
            "", msg("weekly.column.done"), msg("weekly.column.action"),
            msg("weekly.column.delegated"), msg("weekly.column.date"),
            msg("weekly.column.context"), msg("weekly.column.area"),
            msg("weekly.column.project")
        };
        JTable table = new JTable(new AbstractTableModel() {
            @Override
            public int getRowCount() {
                return actions.size();
            }

            @Override
            public int getColumnCount() {
                return headings.length;
            }

            @Override
            public String getColumnName(int column) {
                return headings[column];
            }

            @Override
            public Class<?> getColumnClass(int column) {
                return switch (column) {
                    case 0 -> javax.swing.Icon.class;
                    case 1 -> Boolean.class;
                    default -> StyledString.class;
                };
            }

            @Override
            public Object getValueAt(int row, int column) {
                Action action = actions.get(row);
                return switch (column) {
                    case 0 -> action.getIcon(false);
                    case 1 -> action.isDone();
                    case 2 -> styled(action, action.getDescription());
                    case 3 -> styled(action, action.getState() instanceof ActionStateDelegated delegated
                            ? delegated.getTo() : "");
                    case 4 -> styled(action, action.getActionDate() == null ? ""
                            : DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                                    .format(action.getActionDate().toInstant()
                                            .atZone(ZoneId.systemDefault()).toLocalDate()));
                    case 5 -> styled(action, action.getContext().toString());
                    case 6 -> styled(action,
                            Topic.isDefault(action.getTopic()) ? "" : action.getTopic().getName());
                    case 7 -> styled(action, projectPath(action));
                    default -> styled(action, "");
                };
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return column == 1;
            }

            @Override
            public void setValueAt(Object value, int row, int column) {
                if (column == 1 && value instanceof Boolean done && sameData()) {
                    actions.get(row).setDone(done);
                    fireTableRowsUpdated(row, row);
                }
            }
        });
        table.setName(name);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setShowGrid(false);
        table.setRowSelectionAllowed(true);
        table.setAutoCreateRowSorter(true);
        table.setDefaultRenderer(StyledString.class, new StyledStringRenderer());
        int[] widths = {28, 45, 280, 100, 80, 100, 100, 160};
        for (int i = 0; i < widths.length; i++) {
            TableColumn column = table.getColumnModel().getColumn(i);
            column.setPreferredWidth(widths[i]);
        }
        Runnable edit = () -> {
            int selected = table.getSelectedRow();
            if (selected >= 0) {
                editAction(actions.get(table.convertRowIndexToModel(selected)));
            }
        };
        table.addMouseListener(doubleClick(edit));
        table.addKeyListener(enterKey(edit));
        if (!actions.isEmpty()) {
            table.setRowSelectionInterval(0, 0);
        }
        addNativeList(card, table, actions.size(), msg("weekly.edit"), edit);
    }

    private static StyledString styled(Action action, String text) {
        StyledString styled = new StyledString(text);
        styled.setForeground(action.getTopic().getForeground());
        styled.setBackground(action.getTopic().getBackground());
        styled.setStrike(action.isDone());
        return styled;
    }

    private static String projectPath(Action action) {
        if (!(action.getParent() instanceof Project project) || project.isRoot()) {
            return "";
        }
        StringBuilder path = new StringBuilder(project.getDescription());
        while (project.getParent() instanceof Project parent && !parent.isRoot()) {
            path.insert(0, parent.getDescription() + " / ");
            project = parent;
        }
        return path.toString();
    }

    private void projectTree(JPanel card, List<Project> projects) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        Map<Project, DefaultMutableTreeNode> nodes = new HashMap<>();
        for (Project project : projects) {
            nodes.put(project, new DefaultMutableTreeNode(new ProjectEntry(
                    project, snapshot.missingActions.contains(project))));
        }
        for (Project project : projects) {
            Object parent = project.getParent();
            DefaultMutableTreeNode parentNode = parent instanceof Project
                    ? nodes.get((Project) parent) : null;
            (parentNode == null ? root : parentNode).add(nodes.get(project));
        }
        JTree tree = new JTree(new DefaultTreeModel(root));
        tree.setName("weekly.projects.tree");
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.getSelectionModel().setSelectionMode(
                javax.swing.tree.TreeSelectionModel.SINGLE_TREE_SELECTION);
        for (int row = 0; row < tree.getRowCount(); row++) {
            tree.expandRow(row);
        }
        Runnable edit = () -> {
            Project project = selectedProject(tree);
            if (project != null) {
                editProject(project);
            }
        };
        tree.addMouseListener(doubleClick(edit));
        tree.addKeyListener(enterKey(edit));
        if (tree.getRowCount() > 0) {
            tree.setSelectionRow(0);
        }
        JScrollPane pane = nativeScroll(tree, projects.size());
        card.add(pane);
        JPanel buttons = nativeButtons();
        addButton(buttons, msg("weekly.edit"), edit);
        addButton(buttons, msg("weekly.add.action"), () -> {
            Project project = selectedProject(tree);
            if (project != null) {
                addAction(project);
            }
        });
        card.add(buttons);
    }

    @SafeVarargs
    private final <T> void itemList(JPanel card, List<T> items, Function<T, String> label,
            String editLabel, Consumer<T> edit, String name, ListAction<T>... actions) {
        DefaultListModel<T> model = new DefaultListModel<>();
        model.addAll(items);
        JList<T> list = new JList<>(model);
        list.setName(name);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        DefaultListCellRenderer renderer = new DefaultListCellRenderer();
        list.setCellRenderer((source, value, index, selected, focused) -> {
            JLabel component = (JLabel) renderer.getListCellRendererComponent(
                    source, value, index, selected, focused);
            component.setText(label.apply(value));
            return component;
        });
        Runnable editSelected = () -> {
            T selected = list.getSelectedValue();
            if (selected != null) {
                edit.accept(selected);
            }
        };
        list.addMouseListener(doubleClick(editSelected));
        list.addKeyListener(enterKey(editSelected));
        list.setSelectedIndex(0);
        card.add(nativeScroll(list, items.size()));
        JPanel buttons = nativeButtons();
        addButton(buttons, editLabel, editSelected);
        for (ListAction<T> action : actions) {
            addButton(buttons, action.label(), () -> {
                T selected = list.getSelectedValue();
                if (selected != null) {
                    action.action().accept(selected);
                }
            });
        }
        card.add(buttons);
    }

    private static void addNativeList(JPanel card, JTable table, int rows,
            String editLabel, Runnable edit) {
        card.add(nativeScroll(table, rows));
        JPanel buttons = nativeButtons();
        addButton(buttons, editLabel, edit);
        card.add(buttons);
    }

    private static JScrollPane nativeScroll(Component view, int rows) {
        JScrollPane pane = new JScrollPane(view);
        int rowHeight = view instanceof JTable table ? table.getRowHeight()
                : view instanceof JList<?> list ? list.getFixedCellHeight() : 20;
        if (rowHeight <= 0) {
            rowHeight = 20;
        }
        int height = Math.min(280, Math.max(90, rowHeight * Math.min(rows, 10) + 28));
        pane.setPreferredSize(new Dimension(700, height));
        pane.setAlignmentX(LEFT_ALIGNMENT);
        return pane;
    }

    private static JPanel nativeButtons() {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 5, 5));
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);
        return buttons;
    }

    private static void addButton(JPanel buttons, String label, Runnable action) {
        JButton button = new JButton(label);
        button.addActionListener(event -> action.run());
        buttons.add(button);
    }

    private static MouseAdapter doubleClick(Runnable action) {
        return new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    action.run();
                }
            }
        };
    }

    private static KeyAdapter enterKey(Runnable action) {
        return new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) {
                    event.consume();
                    action.run();
                }
            }
        };
    }

    private static Project selectedProject(JTree tree) {
        TreePath path = tree.getSelectionPath();
        if (path == null || !(path.getLastPathComponent() instanceof DefaultMutableTreeNode node)
                || !(node.getUserObject() instanceof ProjectEntry entry)) {
            return null;
        }
        return entry.project();
    }

    private record ProjectEntry(Project project, boolean missing) {
        @Override
        public String toString() {
            return missing ? msg("weekly.missing.row", project.getDescription())
                    : project.getDescription();
        }
    }

    private record ListAction<T>(String label, Consumer<T> action) {}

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
