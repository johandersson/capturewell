/*
 * ThinkingRock, a project management tool for Personal Computers.
 * Copyright (C) 2026 Johan Andersson
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package au.com.trgtd.tr.view.overview.dashboard;

import au.com.trgtd.tr.util.DateUtils;
import au.com.trgtd.tr.runtime.Open;
import au.com.trgtd.tr.view.notes.NotesLink;
import au.com.trgtd.tr.view.notes.NotesUtils;
import au.com.trgtd.tr.view.actns.RAAction;
import au.com.trgtd.tr.view.actns.screens.ActionsScreen;
import au.com.trgtd.tr.view.collect.AddThoughtsAction;
import au.com.trgtd.tr.view.goals.GoalsAction;
import au.com.trgtd.tr.view.goals.GoalsTopComponent;
import au.com.trgtd.tr.view.overview.dashboard.DashboardModel.GoalInfo;
import au.com.trgtd.tr.view.overview.dashboard.DashboardModel.ProjectInfo;
import au.com.trgtd.tr.view.overview.dashboard.DashboardModel.ScheduledRow;
import au.com.trgtd.tr.view.process.ProcessThoughtsAction;
import au.com.trgtd.tr.view.projects.ProjectsAction;
import au.com.trgtd.tr.view.projects.ProjectsTreeTopComponent;
import au.com.trgtd.tr.view.projects.actions.SingleActionsTopComponent;
import au.com.trgtd.tr.view.someday.FuturesAction;
import au.com.trgtd.tr.view.someday.screen.SomedaysTopComponent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Desktop;
import java.awt.Rectangle;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.jdesktop.swingx.border.DropShadowBorder;
import org.openide.util.NbBundle;
import org.openide.DialogDisplayer;
import org.openide.NotifyDescriptor;
import org.openide.util.actions.CallableSystemAction;
import org.openide.util.actions.SystemAction;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
import tr.model.future.Future;
import tr.model.goals.ctrl.GoalCtrl;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.goals.data.Goal;
import tr.model.project.Project;
import tr.model.topic.Topic;

/**
 * GTD dashboard shown next to the overview diagram.
 */
public final class DashboardPanel extends JPanel implements Scrollable {

    private static final long serialVersionUID = 1L;
    static final int UPCOMING_DAYS = 2;
    private static final int COLLAPSED_ROWS = 8;

    private final Set<String> expanded = new HashSet<>();
    private final Map<String, JComponent> sectionTargets = new HashMap<>();
    private final DateFormat timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT);
    private final DateFormat dayFormat = new SimpleDateFormat("EEE d MMM");
    private final DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
    private final Consumer<URI> callLauncher;
    private final Consumer<Action> actionNavigation;
    private final Consumer<Future> somedayNavigation;
    private final Consumer<String> linkLauncher;
    private final Consumer<Goal> goalNavigation;
    private final Consumer<Project> projectNavigation;

    public DashboardPanel() {
        this(DashboardPanel::openCall, DashboardPanel::openAction, DashboardPanel::openSomeday);
    }

    DashboardPanel(Consumer<URI> callLauncher) {
        this(callLauncher, DashboardPanel::openAction, DashboardPanel::openSomeday);
    }

    DashboardPanel(Consumer<URI> callLauncher, Consumer<Action> actionNavigation,
            Consumer<Future> somedayNavigation) {
        this(callLauncher, actionNavigation, somedayNavigation, DashboardPanel::openExternalLink);
    }

    DashboardPanel(Consumer<URI> callLauncher, Consumer<Action> actionNavigation,
            Consumer<Future> somedayNavigation, Consumer<String> linkLauncher) {
        this(callLauncher, actionNavigation, somedayNavigation, linkLauncher,
                DashboardPanel::openGoal, DashboardPanel::openProject);
    }

    DashboardPanel(Consumer<URI> callLauncher, Consumer<Action> actionNavigation,
            Consumer<Future> somedayNavigation, Consumer<String> linkLauncher,
            Consumer<Goal> goalNavigation, Consumer<Project> projectNavigation) {
        this.callLauncher = callLauncher;
        this.actionNavigation = actionNavigation;
        this.somedayNavigation = somedayNavigation;
        this.linkLauncher = linkLauncher;
        this.goalNavigation = goalNavigation;
        this.projectNavigation = projectNavigation;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        addMouseWheelListener(event -> {
            JScrollPane scroll = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, this);
            if (scroll != null) {
                MouseEvent forwarded = SwingUtilities.convertMouseEvent(this, event, scroll);
                scroll.dispatchEvent(forwarded);
                if (forwarded.isConsumed()) {
                    event.consume();
                }
            }
        });
    }

    /** Rebuilds the dashboard from the current data. Must be called on the EDT. */
    public void refresh() {
        Data data = DataLookup.instance().lookup(Data.class);
        DashboardModel model = DashboardModel.build(data, new Date(), UPCOMING_DAYS);
        removeAll();
        sectionTargets.clear();
        if (data == null) {
            add(text(msg("dashboard.no.data")));
        } else {
            render(model);
        }
        add(Box.createVerticalGlue());
        revalidate();
        repaint();
    }

    private void render(DashboardModel model) {
        JLabel title = text(msg("dashboard.title"));
        title.setFont(title.getFont().deriveFont(Font.BOLD, title.getFont().getSize2D() + 4f));
        title.setAlignmentX(LEFT_ALIGNMENT);
        add(title);
        add(Box.createVerticalStrut(6));

        JPanel summary = new JPanel(new GridLayout(2, 2, 16, 4));
        summary.setOpaque(false);
        summary.setAlignmentX(LEFT_ALIGNMENT);
        summary.add(link(msg("dashboard.inbox", model.inboxCount), () -> perform(ProcessThoughtsAction.class)));
        summary.add(link(msg("dashboard.doasap", model.doAsapCount), DashboardPanel::openDoAsap));
        summary.add(link(msg("dashboard.capture"), () -> perform(AddThoughtsAction.class)));
        summary.add(link(msg("dashboard.refresh"), this::refresh));
        summary.setMaximumSize(new Dimension(Integer.MAX_VALUE, summary.getPreferredSize().height));
        add(summary);

        attention(model);

        JPanel plan = group(msg("dashboard.group.plan"));
        section(plan, "overdue", msg("dashboard.overdue"), model.overdue,
                a -> "<b>" + dateFormat.format(a.getDueDate()) + "</b> " + escape(a.getDescription()) + projectSuffix(a),
                actionNavigation, null);
        section(plan, "dueToday", msg("dashboard.due.today"), model.dueToday,
                a -> escape(a.getDescription()) + projectSuffix(a), actionNavigation, null);
        section(plan, "dueUpcoming", msg("dashboard.due.upcoming", DashboardPanel.UPCOMING_DAYS), model.dueUpcoming,
                a -> dueDate(a) + escape(a.getDescription()) + projectSuffix(a), actionNavigation, null);
        section(plan, "dueProjects", msg("dashboard.due.projects"), model.dueProjects,
                p -> "<b>" + dateFormat.format(p.getDueDate()) + "</b> " + escape(p.getDescription()),
                projectNavigation, null);
        section(plan, "today", msg("dashboard.today"), model.today,
                a -> time(a, false) + escape(a.description()) + projectSuffix(a.action()),
                a -> actionNavigation.accept(a.action()),
                msg("dashboard.today.none"));
        section(plan, "missed", msg("dashboard.missed"), model.missedScheduled,
                a -> time(a, true) + escape(a.description()) + projectSuffix(a.action()),
                a -> actionNavigation.accept(a.action()), null);
        section(plan, "upcoming", msg("dashboard.upcoming", DashboardPanel.UPCOMING_DAYS), model.upcoming,
                a -> time(a, true) + escape(a.description()) + projectSuffix(a.action()),
                a -> actionNavigation.accept(a.action()),
                msg("dashboard.upcoming.none"));

        JPanel act = group(msg("dashboard.group.act"));
        nextActions(act, model);
        calls(act, model);

        JPanel followUp = group(msg("dashboard.group.followup"));
        section(followUp, "followups", msg("dashboard.followups"), model.followUps,
                a -> escape(a.getDescription()) + projectSuffix(a), actionNavigation, null);
        section(followUp, "waiting", msg("dashboard.waiting"), model.waitingFor,
                a -> escape(a.getDescription()) + projectSuffix(a), actionNavigation,
                msg("dashboard.waiting.none"));

        JPanel review = group(msg("dashboard.group.review"));
        goals(review, model.goals);
        section(review, "someday", msg("dashboard.someday"), model.somedayMaybe,
                f -> escape(f.getDescription()), somedayNavigation, msg("dashboard.someday.none"));
        section(review, "stalled", msg("dashboard.stalled"), model.stalledProjects,
                p -> indent(p) + escape(p.project().getDescription()), p -> projectNavigation.accept(p.project()),
                msg("dashboard.stalled.none"));
        section(review, "projects", msg("dashboard.projects"), model.activeProjects,
                p -> indent(p) + escape(p.project().getDescription()) + " <font color='gray'>("
                        + msg("dashboard.actions", p.activeActions()) + ")</font>",
                p -> projectNavigation.accept(p.project()), msg("dashboard.projects.none"));

        JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
        columns.setOpaque(false);
        columns.setAlignmentX(LEFT_ALIGNMENT);
        columns.setMinimumSize(new Dimension(0, 0));
        columns.add(column(plan, act));
        columns.add(column(followUp, review));
        add(Box.createVerticalStrut(16));
        add(columns);
    }

    private void goals(JPanel target, List<GoalInfo> goals) {
        sectionHeader(target, "goals", msg("dashboard.goals"), goals.size());
        if (goals.isEmpty()) {
            target.add(text("<html><i>" + escape(msg("dashboard.goals.none")) + "</i></html>"));
            return;
        }
        boolean showAll = expanded.contains("goals") || goals.size() <= COLLAPSED_ROWS + 1;
        int shown = showAll ? goals.size() : COLLAPSED_ROWS;
        for (int i = 0; i < shown; i++) {
            GoalInfo info = goals.get(i);
            Goal goal = info.goal();
            String achieved = goal.getAchievedDate() == null ? ""
                    : " <font color='gray'>(" + escape(msg("dashboard.goal.achieved")) + ")</font>";
            target.add(link("<html><b>" + escape(goal.getDescr()) + "</b>" + achieved + "</html>",
                    () -> goalNavigation.accept(goal)));
            if (info.projects().isEmpty()) {
                target.add(text("<html>&nbsp;&nbsp;&nbsp;<i>"
                        + escape(msg("dashboard.goal.no.projects")) + "</i></html>"));
            } else {
                String key = "goal.projects." + goal.getID();
                boolean allProjects = expanded.contains(key) || info.projects().size() <= COLLAPSED_ROWS + 1;
                int projectCount = allProjects ? info.projects().size() : COLLAPSED_ROWS;
                for (int j = 0; j < projectCount; j++) {
                    Project project = info.projects().get(j);
                    String done = project.isDone()
                            ? " <font color='gray'>(" + escape(msg("dashboard.goal.project.done")) + ")</font>" : "";
                    target.add(itemLink("<html>&nbsp;&nbsp;&nbsp;&#8627; " + escape(project.getDescription())
                            + done + "</html>", () -> projectNavigation.accept(project), project));
                }
                if (info.projects().size() > COLLAPSED_ROWS + 1) {
                    String label = allProjects ? msg("dashboard.show.less")
                            : msg("dashboard.show.all", info.projects().size());
                    target.add(link("<html>&nbsp;&nbsp;&nbsp;<i>" + escape(label) + "</i></html>", () -> {
                        if (!expanded.remove(key)) {
                            expanded.add(key);
                        }
                        refresh();
                    }));
                }
            }
        }
        if (goals.size() > COLLAPSED_ROWS + 1) {
            String label = showAll ? msg("dashboard.show.less") : msg("dashboard.show.all", goals.size());
            target.add(link("<html><i>" + label + "</i></html>", () -> {
                if (!expanded.remove("goals")) {
                    expanded.add("goals");
                }
                refresh();
            }));
        }
    }

    private void attention(DashboardModel model) {
        JPanel panel = new DashboardCard(8, 10);

        JLabel heading = text(msg("dashboard.attention"));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        heading.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(heading);
        panel.add(Box.createVerticalStrut(3));

        int count = 0;
        count += attentionLink(panel, model.inboxCount,
                msg("dashboard.attention.inbox", model.inboxCount),
                () -> perform(ProcessThoughtsAction.class));
        count += attentionLink(panel, model.stalledProjects.size(),
                msg("dashboard.attention.stalled", model.stalledProjects.size()),
                () -> scrollToSection("stalled"));
        count += attentionLink(panel, model.missedScheduled.size(),
                msg("dashboard.attention.missed", model.missedScheduled.size()),
                () -> scrollToSection("missed"));
        count += attentionLink(panel, model.followUps.size(),
                msg("dashboard.attention.followups", model.followUps.size()),
                () -> scrollToSection("followups"));
        count += attentionLink(panel, model.overdue.size(),
                msg("dashboard.attention.overdue", model.overdue.size()),
                () -> scrollToSection("overdue"));
        if (count == 0) {
            JLabel clear = text("<html><i>" + escape(msg("dashboard.attention.none")) + "</i></html>");
            panel.add(clear);
        }

        Dimension preferred = panel.getPreferredSize();
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, preferred.height));
        add(Box.createVerticalStrut(10));
        add(panel);
    }

    private static int attentionLink(JPanel panel, int count, String label, Runnable onClick) {
        if (count == 0) {
            return 0;
        }
        panel.add(link("<html><b>" + count + "</b> " + escape(label) + "</html>", onClick));
        return 1;
    }

    private static JPanel group(String heading) {
        JPanel panel = new DashboardCard(12, 12);
        JLabel label = text(heading);
        label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + 1f));
        label.setForeground(linkColor());
        label.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(label);
        return panel;
    }

    private static final class DashboardCard extends JPanel {
        private static final long serialVersionUID = 1L;
        private final DropShadowBorder shadow = new DropShadowBorder(
                Color.BLACK, 4, 0.12f, 8, false, false, true, true);

        DashboardCard(int verticalPadding, int horizontalPadding) {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setAlignmentX(LEFT_ALIGNMENT);
            setOpaque(false);
            setBackground(attentionBackground());
            setBorder(BorderFactory.createCompoundBorder(shadow, BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(separatorColor()),
                    BorderFactory.createEmptyBorder(verticalPadding, horizontalPadding,
                            verticalPadding, horizontalPadding))));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Insets insets = shadow.getBorderInsets(this);
            Graphics g = graphics.create();
            try {
                g.setColor(getBackground());
                g.fillRect(insets.left, insets.top,
                        getWidth() - insets.left - insets.right,
                        getHeight() - insets.top - insets.bottom);
            } finally {
                g.dispose();
            }
        }
    }

    private static JPanel column(JPanel... groups) {
        JPanel column = new JPanel();
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        column.setOpaque(false);
        column.setMinimumSize(new Dimension(0, 0));
        for (JPanel group : groups) {
            int height = group.getPreferredSize().height;
            group.setMinimumSize(new Dimension(0, height));
            group.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
            column.add(group);
            column.add(Box.createVerticalStrut(14));
        }
        column.add(Box.createVerticalGlue());
        return column;
    }

    private void calls(JPanel target, DashboardModel model) {
        sectionHeader(target, "calls", msg("dashboard.calls"), model.callsCount);
        if (model.calls.isEmpty()) {
            target.add(text("<html><i>" + escape(msg("dashboard.calls.none")) + "</i></html>"));
            return;
        }
        for (Action action : model.calls) {
            String due = dueDate(action);
            target.add(itemLink("<html>" + due + escape(action.getDescription()) + projectSuffix(action) + "</html>",
                    () -> actionNavigation.accept(action), action));
            for (PhoneLinks.Phone phone : PhoneLinks.find(action.getDescription(), action.getNotes())) {
                target.add(link("<html>&nbsp;&nbsp;" + escape(phone.label()) + "</html>",
                        () -> callLauncher.accept(phone.uri())));
            }
        }
        target.add(link(msg("dashboard.calls.all", model.callsCount), () -> perform(ProjectsAction.class)));
    }

    private static void openCall(URI uri) {
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                throw new UnsupportedOperationException("Desktop URI handling is unavailable");
            }
            Desktop.getDesktop().browse(uri);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            Logger.getLogger(DashboardPanel.class.getName()).log(Level.WARNING, "Could not open call link", ex);
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                    msg("dashboard.calls.error"), NotifyDescriptor.ERROR_MESSAGE));
        }
    }

    private static void openExternalLink(String url) {
        try {
            Open.open(new URI(url).toURL());
        } catch (MalformedURLException | URISyntaxException ex) {
            Logger.getLogger(DashboardPanel.class.getName()).log(Level.WARNING, "Could not open external link", ex);
            DialogDisplayer.getDefault().notify(new NotifyDescriptor.Message(
                    msg("dashboard.link.error"), NotifyDescriptor.ERROR_MESSAGE));
        }
    }

    private void nextActions(JPanel target, DashboardModel model) {
        section(target, "next", msg("dashboard.next"), model.nextActions, action -> "<b>"
                + escape(action.getContext().getName()) + "</b> - " + dueDate(action)
                + escape(action.getDescription()) + projectSuffix(action),
                actionNavigation, msg("dashboard.next.none"), DashboardModel.NEXT_ACTIONS_LIMIT);
    }

    private String dueDate(Action action) {
        return action.getDueDate() == null ? "" : "<b>" + dateFormat.format(action.getDueDate()) + "</b> ";
    }

    private static void openDoAsap() {
        RAAction action = SystemAction.get(RAAction.class);
        if (action.isEnabled()) {
            action.performAction(ActionsScreen.DO_ASAP_KEY);
        }
    }

    private <T> void section(JPanel target, String key, String heading, List<T> items, Function<T, String> html,
            java.util.function.Consumer<T> onClick, String emptyText) {
        section(target, key, heading, items, html, onClick, emptyText, COLLAPSED_ROWS);
    }

    private <T> void section(JPanel target, String key, String heading, List<T> items, Function<T, String> html,
            java.util.function.Consumer<T> onClick, String emptyText, int collapsedRows) {
        if (items.isEmpty() && emptyText == null) {
            return;
        }
        sectionHeader(target, key, heading, items.size());
        if (items.isEmpty()) {
            target.add(text("<html><i>" + escape(emptyText) + "</i></html>"));
            return;
        }
        boolean showAll = expanded.contains(key) || items.size() <= collapsedRows + 1;
        int shown = showAll ? items.size() : collapsedRows;
        for (int i = 0; i < shown; i++) {
            T item = items.get(i);
            addItemLinks(target, "<html>" + html.apply(item) + "</html>", () -> onClick.accept(item), item);
        }
        if (items.size() > collapsedRows + 1) {
            String label = showAll ? msg("dashboard.show.less") : msg("dashboard.show.all", items.size());
            target.add(link("<html><i>" + label + "</i></html>", () -> {
                if (!expanded.remove(key)) {
                    expanded.add(key);
                }
                refresh();
            }));
        }
    }

    private void sectionHeader(JPanel target, String key, String heading, int count) {
        target.add(Box.createVerticalStrut(14));
        JLabel header = text(heading + (count == 0 ? "" : " (" + count + ")"));
        header.setFont(header.getFont().deriveFont(Font.BOLD));
        header.setAlignmentX(LEFT_ALIGNMENT);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, separatorColor()),
                BorderFactory.createEmptyBorder(0, 0, 3, 0)));
        sectionTargets.put(key, header);
        target.add(header);
        target.add(Box.createVerticalStrut(3));
    }

    private void scrollToSection(String key) {
        EventQueue.invokeLater(() -> {
            JComponent target = sectionTargets.get(key);
            if (target != null) {
                Rectangle visible = getVisibleRect();
                Rectangle bounds = SwingUtilities.convertRectangle(target.getParent(), target.getBounds(), this);
                scrollRectToVisible(new Rectangle(visible.x, bounds.y,
                        visible.width, visible.height));
            }
        });
    }

    private String time(ScheduledRow row, boolean withDay) {
        Date date = row.start();
        StringBuilder sb = new StringBuilder("<b>");
        if (withDay) {
            sb.append(dayFormat.format(date)).append(' ');
        }
        if (!row.allDay() && DateUtils.hasTime(date)) {
            sb.append(timeFormat.format(date));
        }
        return sb.append("</b> ").toString();
    }

    private static String indent(ProjectInfo info) {
        return "&nbsp;".repeat(Math.max(0, info.depth()) * 4);
    }

    private static String projectSuffix(Action action) {
        Project project = DashboardModel.getProject(action);
        return project == null ? "" : " <font color='gray'>- " + escape(project.getDescription()) + "</font>";
    }

    private static void openProject(Project project) {
        perform(ProjectsAction.class);
        EventQueue.invokeLater(() -> {
            ProjectsTreeTopComponent tc = ProjectsTreeTopComponent.findInstance();
            if (tc != null) {
                tc.select(project);
            }
        });
    }

    private static void openGoal(Goal goal) {
        perform(GoalsAction.class);
        EventQueue.invokeLater(() -> {
            GoalCtrl controller = GoalsCtrlLookup.getGoalsCtrl().getGoalCtrl(goal.getID());
            if (controller != null) {
                GoalsTopComponent.findInstance().select(controller);
            }
        });
    }

    private static void openAction(Action action) {
        perform(ProjectsAction.class);
        EventQueue.invokeLater(() -> {
            if (action.isSingleAction()) {
                SingleActionsTopComponent tc = SingleActionsTopComponent.findInstance();
                if (tc != null) {
                    tc.select(action);
                }
            } else {
                ProjectsTreeTopComponent tc = ProjectsTreeTopComponent.findInstance();
                if (tc != null) {
                    tc.select(action);
                }
            }
        });
    }

    private static void openSomeday(Future future) {
        perform(FuturesAction.class);
        EventQueue.invokeLater(() -> SomedaysTopComponent.findInstance().select(future));
    }

    private static void perform(Class<? extends CallableSystemAction> type) {
        CallableSystemAction action = SystemAction.get(type);
        if (action != null && action.isEnabled()) {
            action.performAction();
        }
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return 16;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(16, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 16);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return false;
    }

    private static JLabel text(String text) {
        JLabel label = new JLabel(text);
        label.setFont(bodyFont());
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private static Font bodyFont() {
        int customSize = UIManager.getInt("customFontSize");
        return UIManager.getFont("Label.font").deriveFont(Font.PLAIN, customSize > 0 ? customSize : 12f);
    }

    private static JLabel link(String text, Runnable onClick) {
        LinkLabel label = new LinkLabel(text);
        label.setForeground(linkColor());
        label.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        label.setBorder(BorderFactory.createEmptyBorder(1, 0, 1, 0));
        label.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                onClick.run();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                label.setHovered(true);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                label.setHovered(false);
            }
        });
        return label;
    }

    private static final class LinkLabel extends JLabel {
        private static final long serialVersionUID = 1L;
        private boolean hovered;

        LinkLabel(String text) {
            super(text);
            setFont(bodyFont());
            setAlignmentX(LEFT_ALIGNMENT);
        }

        void setHovered(boolean hovered) {
            this.hovered = hovered;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            // Font changes rebuild Swing HTML views and can reflow the whole card.
            if (hovered) {
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    Color color = getForeground();
                    g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 24));
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.fillRoundRect(0, 0, getWidth(), getHeight(), 4, 4);
                } finally {
                    g.dispose();
                }
            }
            super.paintComponent(graphics);
        }
    }

    private static JLabel itemLink(String text, Runnable onClick, Object item) {
        JLabel label = link(text, onClick);
        Topic topic = item instanceof Action action ? action.getTopic()
                : item instanceof ScheduledRow scheduled ? scheduled.action().getTopic()
                : item instanceof ProjectInfo info ? info.project().getTopic()
                : item instanceof Project project ? project.getTopic() : null;
        // White is the model's default background for topics without a chosen color.
        if (!Topic.isDefault(topic) && !Color.WHITE.equals(topic.getBackground())
                && topic.getBackground().getAlpha() > 0) {
            label.setIcon(new TopicColorIcon(topic.getBackground()));
            label.setIconTextGap(6);
            label.setToolTipText(topic.getName());
        }
        return label;
    }

    private void addItemLinks(JPanel target, String text, Runnable onClick, Object item) {
        target.add(itemLink(text, onClick, item));
        Action action = item instanceof Action value ? value
                : item instanceof ScheduledRow row ? row.action() : null;
        if (action == null || !action.getContext().hasName("Read/Review")) {
            return;
        }
        String description = item instanceof ScheduledRow row ? row.description() : action.getDescription();
        for (NotesLink external : NotesUtils.findExternalLinks(description, action.getNotes())) {
            JLabel shortcut = link("<html>&nbsp;&nbsp;" + escape(external.text == null ? external.url : external.text)
                    + "</html>", () -> linkLauncher.accept(external.url));
            shortcut.setToolTipText(external.url);
            target.add(shortcut);
        }
    }

    private record TopicColorIcon(Color color) implements Icon {
        @Override
        public int getIconWidth() {
            return 10;
        }

        @Override
        public int getIconHeight() {
            return 10;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(x, y, 10, 10, 3, 3);
                g.setColor(new Color(0, 0, 0, 60));
                g.drawRoundRect(x, y, 9, 9, 3, 3);
            } finally {
                g.dispose();
            }
        }
    }

    private static Color linkColor() {
        Color c = UIManager.getColor("Component.linkColor");
        if (c == null) {
            c = UIManager.getColor("nb.html.link.foreground");
        }
        return c != null ? c : new Color(0x1a, 0x5f, 0xb4);
    }

    private static Color separatorColor() {
        Color c = UIManager.getColor("Separator.foreground");
        return c != null ? c : Color.LIGHT_GRAY;
    }

    private static Color attentionBackground() {
        Color c = UIManager.getColor("TextField.background");
        return c != null ? c : UIManager.getColor("Panel.background");
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '&' -> sb.append("&amp;");
                case '"' -> sb.append("&quot;");
                default -> sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static String msg(String key, Object... args) {
        return NbBundle.getMessage(DashboardPanel.class, key, args);
    }
}
