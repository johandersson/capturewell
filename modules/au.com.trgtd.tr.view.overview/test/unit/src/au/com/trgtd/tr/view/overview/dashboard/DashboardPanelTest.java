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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package au.com.trgtd.tr.view.overview.dashboard;

import java.awt.Component;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.Test;
import org.openide.util.NbBundle;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
import tr.model.action.ActionStateDelegated;
import tr.model.action.ActionStateInactive;
import tr.model.action.ActionStateScheduled;
import tr.model.action.ImportedCalendarOccurrences.Occurrence;
import tr.model.context.Context;
import tr.model.future.Future;
import tr.model.goals.data.Goal;
import tr.model.project.Project;
import tr.model.thought.Thought;
import tr.model.topic.Topic;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

public class DashboardPanelTest {

    @Test
    public void goalsAndDueProjectsHaveClearGroupsAndNavigateToTheirItems() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setDescription("Due action");
                action.setDueDate(new java.util.Date());
                data.getRootActions().add(action);
                Project project = new Project(data);
                project.setDescription("Linked <project>");
                project.setDueDate(new java.util.Date());
                data.getRootProjects().add(project);
                Goal goal = new Goal(data.getNextID(), 1, null, "Goal <one>", null, null,
                        null, null, null, null, null, new java.util.Date(), null, null, null);
                data.getGoals().add(goal);
                data.getGoalProjectsMap().put(goal.getID(), new java.util.Vector<>(List.of(project.getID())));
                DataLookup.instance().setData(data);
                List<Goal> selectedGoals = new ArrayList<>();
                List<Project> selectedProjects = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> {}, a -> {}, f -> {}, url -> {},
                        selectedGoals::add, selectedProjects::add);
                panel.refresh();

                List<JLabel> plan = labels(group(panel, "dashboard.group.plan"));
                List<String> planText = plan.stream().map(JLabel::getText).toList();
                int actions = planText.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.due.today") + " (1)");
                int projects = planText.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.due.projects") + " (1)");
                assertTrue(actions >= 0 && projects > actions);
                JLabel dueProject = plan.stream().filter(label -> label.getText().contains("Linked &lt;project&gt;"))
                        .findFirst().orElseThrow();
                click(dueProject);

                List<JLabel> review = labels(group(panel, "dashboard.group.review"));
                JLabel goalLink = review.stream().filter(label -> label.getText().contains("Goal &lt;one&gt;"))
                        .findFirst().orElseThrow();
                JLabel projectLink = review.stream().filter(label -> label.getText().contains("Linked &lt;project&gt;"))
                        .findFirst().orElseThrow();
                assertTrue(review.indexOf(projectLink) > review.indexOf(goalLink));
                click(goalLink);
                click(projectLink);
                assertEquals(List.of(goal), selectedGoals);
                assertEquals(List.of(project, project), selectedProjects);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void longGoalProjectListsExpandWithoutHidingOtherGoals() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Goal goal = new Goal(data.getNextID(), 1, null, "First goal", null, null,
                        null, null, null, null, null, new java.util.Date(), null, null, null);
                Goal other = new Goal(data.getNextID(), 1, null, "Second goal", null, null,
                        null, null, null, null, null, new java.util.Date(), null, null, new java.util.Date());
                data.getGoals().addAll(List.of(goal, other));
                java.util.Vector<Integer> ids = new java.util.Vector<>();
                for (int i = 0; i < 10; i++) {
                    Project project = new Project(data);
                    project.setDescription("Goal project " + i);
                    data.getRootProjects().add(project);
                    ids.add(project.getID());
                }
                data.getGoalProjectsMap().put(goal.getID(), ids);
                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                Component review = group(panel, "dashboard.group.review");
                List<JLabel> before = labels(review);
                assertEquals(8, before.stream().filter(label -> label.getText().contains("&#8627; Goal project")).count());
                assertTrue(before.stream().anyMatch(label -> label.getText().contains("Second goal")
                        && label.getText().contains("Achieved")));
                String showAll = NbBundle.getMessage(DashboardPanel.class, "dashboard.show.all", 10);
                click(before.stream().filter(label -> label.getText().contains(showAll)).findFirst().orElseThrow());
                assertEquals(10, labels(group(panel, "dashboard.group.review")).stream()
                        .filter(label -> label.getText().contains("&#8627; Goal project")).count());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void upcomingUnscheduledDueActionsAppearInPlanningAndOpenTheirAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setDescription("Unscheduled deadline");
                action.setDueDate(java.util.Date.from(java.time.LocalDate.now().plusDays(1)
                        .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add,
                        future -> fail("Not a someday item"));
                panel.refresh();

                Component plan = group(panel, "dashboard.group.plan");
                JLabel row = labels(plan).stream()
                        .filter(label -> label.getText().contains("Unscheduled deadline"))
                        .findFirst().orElseThrow();
                click(row);
                assertEquals(List.of(action), selected);
                assertTrue(action.isStateASAP());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void listedTextKeepsTheSameMetricsAcrossPlatformFontDefaults() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            java.awt.Font originalFont = javax.swing.UIManager.getFont("Label.font");
            Object originalCustomSize = javax.swing.UIManager.get("customFontSize");
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setDescription("Consistent dashboard typography");
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                javax.swing.UIManager.put("customFontSize", 0);
                java.awt.Dimension expectedSize = null;
                for (java.awt.Font font : List.of(
                        new java.awt.Font(java.awt.Font.DIALOG, java.awt.Font.PLAIN, 11),
                        new java.awt.Font(java.awt.Font.DIALOG, java.awt.Font.BOLD, 15),
                        new java.awt.Font(java.awt.Font.DIALOG, java.awt.Font.PLAIN, 13))) {
                    javax.swing.UIManager.put("Label.font", font);
                    DashboardPanel panel = new DashboardPanel();
                    panel.refresh();
                    JLabel row = labels(panel).stream()
                            .filter(label -> label.getText().contains("Consistent dashboard typography"))
                            .findFirst().orElseThrow();
                    assertEquals(java.awt.Font.PLAIN, row.getFont().getStyle());
                    assertEquals(12f, row.getFont().getSize2D(), 0f);
                    if (expectedSize == null) {
                        expectedSize = row.getPreferredSize();
                    } else {
                        assertEquals("Native default font weight/size must not change row layout",
                                expectedSize, row.getPreferredSize());
                    }
                }
                javax.swing.UIManager.put("customFontSize", 18);
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                JLabel row = labels(panel).stream()
                        .filter(label -> label.getText().contains("Consistent dashboard typography"))
                        .findFirst().orElseThrow();
                assertEquals("Explicit application font sizing must remain available",
                        18f, row.getFont().getSize2D(), 0f);
            } finally {
                javax.swing.UIManager.put("Label.font", originalFont);
                javax.swing.UIManager.put("customFontSize", originalCustomSize);
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void sectionCardsPaintSoftShadowsOutsideTheirBackground() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                for (String key : List.of("dashboard.attention", "dashboard.group.plan", "dashboard.group.act",
                        "dashboard.group.followup", "dashboard.group.review")) {
                    Component card = group(panel, key);
                    card.setSize(320, Math.max(200, card.getPreferredSize().height));
                    layout(card);
                    java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                            card.getWidth(), card.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    var graphics = image.createGraphics();
                    try {
                        card.paint(graphics);
                    } finally {
                        graphics.dispose();
                    }
                    assertEquals("The card surface must stop before the shadow gutter",
                            card.getBackground().getRGB(), image.getRGB(8, 8));
                    int maxShadowAlpha = 0;
                    for (int y = 0; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) {
                            if (x >= image.getWidth() - 3 || y >= image.getHeight() - 3) {
                                maxShadowAlpha = Math.max(maxShadowAlpha, image.getRGB(x, y) >>> 24);
                            }
                        }
                    }
                    assertTrue("A visible, low-opacity shadow must occupy the outer gutter: " + maxShadowAlpha,
                            maxShadowAlpha > 0 && maxShadowAlpha <= 50);
                    assertEquals("The outer corner must not become an opaque background rectangle",
                            0, image.getRGB(image.getWidth() - 1, 0) >>> 24);
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void fileShortcutsOnlyAppearForReadReviewAndPreserveLabelsAndTargets() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action reading = new Action(data);
                reading.setContext(data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Read/Review")).findFirst().orElseThrow());
                reading.setDescription("File-reading action");
                reading.setNotes("[file:///C:/Documents/Review guide.pdf|Review <PDF>]\n"
                        + "file:/tmp/review.txt\n"
                        + "[file://server/shared/Guide%20notes.pdf|Team guide]\n"
                        + "[file:///C:/Documents/Review%20guide.pdf|Duplicate]\n"
                        + "https://example.com/read\n"
                        + "file:relative.txt file:// file:/tmp/%ZZ notes://private");
                data.getRootActions().add(reading);
                Action other = new Action(data);
                other.setDescription("Online action");
                other.setContext(data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Online")).findFirst().orElseThrow());
                other.setNotes(reading.getNotes());
                data.getRootActions().add(other);
                DataLookup.instance().setData(data);
                List<String> opened = new ArrayList<>();
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add,
                        future -> fail("Not a someday item"), opened::add);
                panel.refresh();
                List<JLabel> shortcuts = fileShortcuts(panel);
                assertEquals("Only distinct valid Read/Review file links should appear", 3, shortcuts.size());
                assertEquals("Web shortcuts must still appear alongside file shortcuts", 1, webShortcuts(panel).size());
                assertTrue(shortcuts.stream().anyMatch(label -> label.getText().contains("Review &lt;PDF&gt;")));
                for (JLabel shortcut : shortcuts) {
                    click(shortcut);
                }
                assertEquals(List.of("file:///C:/Documents/Review%20guide.pdf", "file:/tmp/review.txt",
                        "file://server/shared/Guide%20notes.pdf"), opened);
                assertTrue("File shortcuts must not navigate away from the dashboard", selected.isEmpty());
                reading.setContext(Context.getDefault());
                panel.refresh();
                assertTrue(fileShortcuts(panel).isEmpty());
                click(labels(panel).stream().filter(label -> label.getText().contains("File-reading action"))
                        .findFirst().orElseThrow());
                assertEquals(List.of(reading), selected);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void browserShortcutsAreOnlyShownForReadReviewAndKeepTaskNavigation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action reading = new Action(data);
                reading.setContext(data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Read/Review")).findFirst().orElseThrow());
                reading.setDescription("Read https://example.com/guide?x=1&y=2");
                reading.setNotes("https://example.com/guide?x=1&y=2\n"
                        + "[http://example.org/review|Review <guide>]\n"
                        + "file:/tmp/private.txt notes://private javascript:alert(1)\n"
                        + "http:///missing-host https://example.com/%ZZ");
                data.getRootActions().add(reading);
                for (String name : List.of("Online", "Calls")) {
                    Action other = new Action(data);
                    other.setDescription("Other " + name + " task");
                    other.setNotes("https://example.com/not-read-review");
                    other.setContext(data.getContextManager().list().stream()
                            .filter(context -> context.hasName(name)).findFirst().orElseThrow());
                    data.getRootActions().add(other);
                }
                DataLookup.instance().setData(data);
                List<String> opened = new ArrayList<>();
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add,
                        future -> fail("Not a someday item"), opened::add);
                panel.refresh();
                List<JLabel> shortcuts = webShortcuts(panel);
                assertEquals("Only the two distinct reading URLs should be browser shortcuts", 2, shortcuts.size());
                assertTrue(shortcuts.stream().anyMatch(label -> label.getText().contains("Review &lt;guide&gt;")));
                for (JLabel shortcut : shortcuts) {
                    click(shortcut);
                }
                assertEquals(List.of("https://example.com/guide?x=1&y=2", "http://example.org/review"), opened);
                assertTrue("Browser shortcuts must not navigate away from the dashboard", selected.isEmpty());
                click(labels(panel).stream().filter(label -> label.getText().contains("Read https://"))
                        .findFirst().orElseThrow());
                assertEquals(List.of(reading), selected);
                ActionStateScheduled scheduled = new ActionStateScheduled();
                scheduled.setDate(java.util.Date.from(java.time.LocalDate.now().plusDays(1)
                        .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
                reading.setState(scheduled);
                panel.refresh();
                assertEquals("Scheduled Read/Review rows must use the same shortcut policy",
                        2, webShortcuts(panel).size());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void changingAwayFromReadReviewRemovesShortcutsButKeepsTheTaskClickable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Context reading = data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Read/Review")).findFirst().orElseThrow();
                reading.setName(" @rEaD/ReViEw ");
                Action action = new Action(data);
                action.setContext(reading);
                action.setDescription("Context-changing action");
                action.setNotes("[https://example.com/read|Read this]");
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> {}, selected::add, future -> {},
                        url -> fail("Do not launch a browser"));
                panel.refresh();
                assertEquals(1, webShortcuts(panel).size());
                action.setContext(Context.getDefault());
                panel.refresh();
                assertTrue(webShortcuts(panel).isEmpty());
                click(labels(panel).stream().filter(label -> label.getText().contains("Context-changing action"))
                        .findFirst().orElseThrow());
                assertEquals(List.of(action), selected);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void hoveringLinksDoesNotMoveDashboardCardsOrRows() throws Exception {
        assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            JFrame frame = new JFrame();
            try {
                Data data = new Data();
                Project project = new Project(data);
                project.setDescription("Web planning");
                data.getRootProjects().add(project);
                Action action = new Action(data);
                action.setDescription("Open https://example.com/calendar?view=week&filter=all "
                        + "and review upcoming appointments");
                project.add(action);
                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel(uri -> {}, selected -> {}, future -> {});
                panel.refresh();
                JScrollPane scroll = new JScrollPane(panel);
                frame.add(scroll);
                frame.setVisible(true);
                for (int width : new int[]{1000, 600, 480}) {
                    frame.setSize(width, 600);
                    frame.validate();
                    paintDashboard(scroll, panel);
                    // Painting establishes the wrapped HTML rows' size hints.
                    scroll.validate();
                    layout(panel);
                    List<Component> observed = new ArrayList<>(labels(panel));
                    for (String key : List.of("dashboard.group.plan", "dashboard.group.act",
                            "dashboard.group.followup", "dashboard.group.review")) {
                        observed.add(group(panel, key));
                    }
                    var bounds = observed.stream().map(component -> boundsIn(component, panel)).toList();
                    List<JLabel> links = labels(panel).stream()
                            .filter(label -> label.getCursor().getType() == java.awt.Cursor.HAND_CURSOR)
                            .toList();
                    assertTrue(links.stream().anyMatch(label -> label.getText().contains("https://")));
                    for (JLabel link : links) {
                        for (int event : new int[]{MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_EXITED}) {
                            link.dispatchEvent(new MouseEvent(link, event,
                                    System.currentTimeMillis(), 0, 1, 1, 0, false));
                            paintDashboard(scroll, panel);
                            for (int i = 0; i < observed.size(); i++) {
                                assertEquals("Hovering " + link.getText() + " at width " + width
                                        + " must not move " + observed.get(i).getClass().getSimpleName(),
                                        bounds.get(i), boundsIn(observed.get(i), panel));
                            }
                        }
                    }
                }
            } finally {
                frame.dispose();
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void logicalGroupsStayInTwoEqualColumnsWithinTheViewport() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                JScrollPane scroll = new JScrollPane(panel);
                for (int width : new int[]{1000, 600, 480}) {
                    scroll.setSize(width, 600);
                    scroll.doLayout();
                    scroll.getViewport().doLayout();
                    layout(panel);
                    var plan = boundsIn(group(panel, "dashboard.group.plan"), panel);
                    var act = boundsIn(group(panel, "dashboard.group.act"), panel);
                    var followUp = boundsIn(group(panel, "dashboard.group.followup"), panel);
                    var review = boundsIn(group(panel, "dashboard.group.review"), panel);
                    assertEquals(plan.x, act.x);
                    assertEquals(followUp.x, review.x);
                    assertEquals(plan.y, followUp.y);
                    assertEquals(plan.width, followUp.width);
                    assertTrue(plan.x + plan.width < followUp.x);
                    assertTrue(plan.y + plan.height < act.y);
                    assertTrue(followUp.y + followUp.height < review.y);
                    assertTrue(review.x + review.width <= scroll.getViewport().getExtentSize().width);
                    assertEquals(scroll.getViewport().getExtentSize().width, panel.getWidth());
                    assertFalse(scroll.getHorizontalScrollBar().isVisible());
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void topicSquaresUseBackgroundColorAndKeepRowNavigation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Topic colored = new Topic(data.getNextID());
                colored.setName("Colored topic");
                colored.setBackground(new java.awt.Color(42, 130, 190));
                Topic uncolored = new Topic(data.getNextID());
                uncolored.setName("Uncolored topic");
                Topic transparent = new Topic(data.getNextID());
                transparent.setName("Transparent topic");
                transparent.setBackground(new java.awt.Color(42, 130, 190, 0));
                for (Topic topic : List.of(colored, uncolored, transparent, Topic.getDefault())) {
                    Action action = new Action(data);
                    action.setDescription("Topic-row-" + topic.getName());
                    action.setTopic(topic);
                    data.getRootActions().add(action);
                }
                Action call = new Action(data);
                call.setDescription("Colored-call");
                call.setTopic(colored);
                call.setContext(data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Calls")).findFirst().orElseThrow());
                data.getRootActions().add(call);
                Action scheduled = new Action(data);
                scheduled.setDescription("Colored-scheduled");
                scheduled.setTopic(colored);
                ActionStateScheduled state = new ActionStateScheduled();
                state.setDate(new java.util.Date());
                scheduled.setState(state);
                data.getRootActions().add(scheduled);
                Project project = new Project(data);
                project.setDescription("Colored-project");
                project.setTopic(colored);
                data.getRootProjects().add(project);
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> {}, selected::add, future -> {});
                panel.refresh();
                for (String text : List.of("Topic-row-Colored topic", "Colored-call",
                        "Colored-scheduled", "Colored-project")) {
                    List<JLabel> rows = labels(panel).stream()
                            .filter(label -> label.getText().contains(text)).toList();
                    assertFalse(text, rows.isEmpty());
                    for (JLabel row : rows) {
                        assertNotNull(text, row.getIcon());
                        assertEquals("Colored topic", row.getToolTipText());
                        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                                row.getIcon().getIconWidth(), row.getIcon().getIconHeight(),
                                java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        var graphics = image.createGraphics();
                        try {
                            row.getIcon().paintIcon(row, graphics, 0, 0);
                        } finally {
                            graphics.dispose();
                        }
                        assertEquals(colored.getBackground().getRGB(), image.getRGB(5, 5));
                        if (!text.equals("Colored-project")) {
                            click(row);
                        }
                    }
                }
                assertTrue(selected.contains(call));
                assertTrue(selected.contains(scheduled));
                for (String text : List.of("Topic-row-Uncolored topic", "Topic-row-Transparent topic",
                        "Topic-row-" + Topic.getDefault().getName())) {
                    JLabel row = labels(panel).stream().filter(label -> label.getText().contains(text))
                            .findFirst().orElseThrow();
                    assertNull(text, row.getIcon());
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void dueSectionsComeBeforeTodayAndMissedScheduled() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                for (int daysAgo : new int[]{0, 1}) {
                    Action action = new Action(data);
                    action.setDescription(daysAgo == 0 ? "Today-row" : "Missed-row");
                    ActionStateScheduled scheduled = new ActionStateScheduled();
                    scheduled.setDate(java.util.Date.from(java.time.LocalDate.now().minusDays(daysAgo)
                            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
                    action.setState(scheduled);
                    data.getRootActions().add(action);
                }
                for (int daysAgo : new int[]{0, 1}) {
                    Action action = new Action(data);
                    action.setDescription(daysAgo == 0 ? "Due-today-row" : "Overdue-row");
                    action.setDueDate(java.util.Date.from(java.time.LocalDate.now().minusDays(daysAgo)
                            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
                    data.getRootActions().add(action);
                }
                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                List<String> texts = labels(panel).stream().map(JLabel::getText).toList();
                int overdue = texts.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.overdue") + " (1)");
                int dueToday = texts.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.due.today") + " (1)");
                int today = texts.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.today") + " (1)");
                int missed = texts.indexOf(NbBundle.getMessage(DashboardPanel.class, "dashboard.missed") + " (2)");
                assertTrue(overdue >= 0);
                assertTrue(overdue < dueToday);
                assertTrue(dueToday < today);
                assertTrue(today < missed);
                assertTrue(texts.subList(overdue + 1, dueToday).stream().anyMatch(text -> text.contains("Overdue-row")));
                assertTrue(texts.subList(dueToday + 1, today).stream().anyMatch(text -> text.contains("Due-today-row")));
                assertTrue(texts.subList(today + 1, missed).stream().anyMatch(text -> text.contains("Today-row")));
                assertTrue(texts.subList(missed + 1, texts.size()).stream()
                        .anyMatch(text -> text.contains("Missed-row")));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void wheelOverDashboardScrollsItsViewportInBothDirections() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                JScrollPane scroll = new JScrollPane(panel);
                scroll.getVerticalScrollBar().setUnitIncrement(16);
                scroll.setSize(480, 260);
                scroll.doLayout();
                scroll.getViewport().doLayout();
                layout(panel);
                assertTrue(scroll.getVerticalScrollBar().isVisible());
                for (int type : new int[]{MouseWheelEvent.WHEEL_UNIT_SCROLL, MouseWheelEvent.WHEEL_BLOCK_SCROLL}) {
                    scroll.getVerticalScrollBar().setValue(0);
                    panel.dispatchEvent(new MouseWheelEvent(panel, MouseEvent.MOUSE_WHEEL,
                            System.currentTimeMillis(), 0, 20, 20, 0, false, type, 3, 1));
                    assertTrue("Wheel down must scroll dashboard", scroll.getViewport().getViewPosition().y > 0);
                    panel.dispatchEvent(new MouseWheelEvent(panel, MouseEvent.MOUSE_WHEEL,
                            System.currentTimeMillis(), 0, 20, 20, 0, false, type, 3, -1));
                    assertEquals("Wheel up must scroll back", 0, scroll.getViewport().getViewPosition().y);
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void callsSectionIsVisibleWithoutCalls() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                for (String key : List.of("dashboard.calls", "dashboard.calls.none")) {
                    String text = NbBundle.getMessage(DashboardPanel.class, key);
                    assertTrue(key, labels(panel).stream()
                            .anyMatch(label -> label.getText().contains(text)));
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void allCallsAreRenderedOnlyInCallsWithNoteOnlyPhoneLinks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                var context = data.getContextManager().list().stream()
                        .filter(c -> c.hasName("Calls")).findFirst().orElseThrow();
                for (int i = 0; i < 15; i++) {
                    Action call = new Action(data);
                    call.setContext(context);
                    call.setDescription("Phone-row-" + i);
                    call.setNotes("+46 70 123 45 67");
                    data.getRootActions().add(call);
                }
                DataLookup.instance().setData(data);
                List<URI> dialed = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(dialed::add);
                panel.refresh();
                boolean inCalls = false;
                int rows = 0;
                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label) {
                        if (label.getText().equals(NbBundle.getMessage(
                                DashboardPanel.class, "dashboard.calls") + " (15)")) {
                            inCalls = true;
                        }
                        if (label.getText().contains("Phone-row-")) {
                            assertTrue("Calls must not appear in Next actions", inCalls);
                            rows++;
                        }
                        if (label.getText().contains("&nbsp;&nbsp;+46 70 123 45 67")) {
                            assertTrue(inCalls);
                            click(label);
                        }
                    }
                }
                assertEquals(15, rows);
                assertEquals(15, dialed.size());
                assertTrue(dialed.stream().allMatch(URI.create("tel:+46701234567")::equals));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void waitingAndSomedaySectionsShowEmptyMessages() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                for (String key : List.of("dashboard.waiting", "dashboard.waiting.none",
                        "dashboard.someday", "dashboard.someday.none")) {
                    String text = NbBundle.getMessage(DashboardPanel.class, key);
                    assertTrue(key, labels(panel).stream()
                            .anyMatch(label -> label.getText().contains(text)));
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void waitingAndSomedayRowsAreEscapedAndSomedayRowsSelectTheRecord() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action waiting = new Action(data);
                waiting.setDescription("Waiting <&>");
                waiting.setState(new ActionStateDelegated());
                data.getRootActions().add(waiting);
                Future future = new Future(data.getNextID());
                future.setDescription("Someday <&>");
                data.getFutureManager().add(future);
                DataLookup.instance().setData(data);
                List<Future> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> {}, action -> {}, selected::add);
                panel.refresh();
                int rows = 0;
                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label && (label.getText().contains("Waiting &lt;&amp;&gt;")
                            || label.getText().contains("Someday &lt;&amp;&gt;"))) {
                        rows++;
                        assertTrue(label.getMouseListeners().length > 0);
                        if (label.getText().contains("Someday")) {
                            click(label);
                        }
                    }
                }
                assertEquals(2, rows);
                assertEquals(List.of(future), selected);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void somedayListCanExpandBeyondCollapsedRows() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                for (int i = 0; i < 12; i++) {
                    Future future = new Future(data.getNextID());
                    future.setDescription("Someday-row-" + i);
                    data.getFutureManager().add(future);
                }
                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                assertEquals(8, countSomedayRows(panel));
                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label && label.getText().contains(
                            NbBundle.getMessage(DashboardPanel.class, "dashboard.show.all", 12))) {
                        click(label);
                        break;
                    }
                }
                assertEquals(12, countSomedayRows(panel));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static long countSomedayRows(DashboardPanel panel) {
        return labels(panel).stream()
                .filter(label -> label.getText().contains("Someday-row-")).count();
    }

    @Test
    public void callsSectionIncludesSeparateClickableNumbersFromTitleAndNotes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setContext(data.getContextManager().list().stream()
                        .filter(context -> context.hasName("Calls")).findFirst().orElseThrow());
                action.setDescription("Call <supplier> +46 70 123 45 67");
                action.setNotes("Backup: 020-7946-0958");
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                List<URI> dialed = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(dialed::add);
                panel.refresh();
                boolean inCalls = false;
                int phoneLinks = 0;
                boolean actionLink = false;
                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label) {
                        if (label.getText().equals(NbBundle.getMessage(DashboardPanel.class, "dashboard.calls") + " (1)")) {
                            inCalls = true;
                        } else if (inCalls && label.getText().contains("&nbsp;&nbsp;")) {
                            phoneLinks++;
                            assertTrue(label.getMouseListeners().length > 0);
                            click(label);
                        } else if (inCalls && label.getText().contains("&lt;supplier&gt;")) {
                            actionLink = true;
                        }
                    }
                }
                assertTrue(actionLink);
                assertEquals(2, phoneLinks);
                assertEquals(List.of(URI.create("tel:+46701234567"), URI.create("tel:02079460958")), dialed);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void nextActionRowsSelectTheirAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setDescription("Navigate to Do ASAP");
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add,
                        future -> fail("Not a someday item"));
                panel.refresh();
                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label && label.getText().contains("Navigate to Do ASAP")) {
                        click(label);
                    }
                }
                assertEquals(List.of(action), selected);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void scheduledRowsSelectTheirExactAction() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action action = new Action(data);
                action.setDescription("Scheduled dashboard action");
                ActionStateScheduled state = new ActionStateScheduled();
                state.setDate(new java.util.Date(System.currentTimeMillis() + 60_000L));
                action.setState(state);
                data.getRootActions().add(action);
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add, future -> fail("Not a someday item"));
                panel.refresh();

                for (Component component : labels(panel)) {
                    if (component instanceof JLabel label
                            && label.getText().contains("Scheduled dashboard action")) {
                        click(label);
                    }
                }

                assertEquals(List.of(action), selected);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void projectedRowsShowOccurrenceDatesAndNavigateToMaster() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Action master = new Action(data);
                master.setDescription("Master event");
                ActionStateScheduled state = new ActionStateScheduled();
                java.time.LocalDate today = java.time.LocalDate.now();
                java.time.ZoneId zone = java.time.ZoneId.systemDefault();
                state.setDate(java.util.Date.from(today.minusDays(5).atTime(9, 0).atZone(zone).toInstant()));
                master.setState(state);
                data.getRootActions().add(master);
                java.util.Date todayStart = java.util.Date.from(today.atTime(14, 30).atZone(zone).toInstant());
                java.util.Date tomorrowStart = java.util.Date.from(today.plusDays(1).atTime(16, 45).atZone(zone).toInstant());
                TestOccurrencesProvider.SERIES.put(master, List.of(
                        new Occurrence(tomorrowStart, new java.util.Date(tomorrowStart.getTime() + 3_600_000),
                                "Tomorrow & event", "tomorrow", false),
                        new Occurrence(todayStart, new java.util.Date(todayStart.getTime() + 3_600_000),
                                "Today <event>", "today", false)));
                DataLookup.instance().setData(data);
                List<Action> selected = new ArrayList<>();
                DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add, f -> {});
                panel.refresh();
                List<JLabel> rows = labels(panel);
                JLabel todayRow = rows.stream().filter(l -> l.getText().contains("Today &lt;event&gt;"))
                        .findFirst().orElseThrow();
                JLabel tomorrowRow = rows.stream().filter(l -> l.getText().contains("Tomorrow &amp; event"))
                        .findFirst().orElseThrow();
                assertTrue(todayRow.getText().contains(java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(todayStart)));
                assertTrue(tomorrowRow.getText().contains(new java.text.SimpleDateFormat("EEE d MMM").format(tomorrowStart)));
                assertTrue(tomorrowRow.getText().contains(java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(tomorrowStart)));
                click(todayRow);
                click(tomorrowRow);
                assertEquals(List.of(master, master), selected);
            } finally {
                TestOccurrencesProvider.SERIES.clear();
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void attentionCardShowsEveryRequiredWarningAndDashboardGroups() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                data.getThoughtManager().add(new Thought(data.getNextID()));

                Project stalled = new Project(data);
                stalled.setDescription("Stalled project");
                Action inactive = new Action(data);
                inactive.setState(new ActionStateInactive());
                stalled.add(inactive);
                data.getRootProjects().add(stalled);

                Action missed = new Action(data);
                missed.setDescription("Missed scheduled action");
                ActionStateScheduled scheduled = new ActionStateScheduled();
                scheduled.setDate(new java.util.Date(System.currentTimeMillis() - 86_400_000L));
                missed.setState(scheduled);

                Action followUp = new Action(data);
                ActionStateDelegated delegated = new ActionStateDelegated();
                delegated.setDate(new java.util.Date(System.currentTimeMillis() - 86_400_000L));
                followUp.setState(delegated);

                Action overdue = new Action(data);
                overdue.setDueDate(new java.util.Date(System.currentTimeMillis() - 86_400_000L));
                for (Action action : List.of(missed, followUp, overdue)) {
                    data.getRootActions().add(action);
                }

                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel();
                panel.refresh();
                List<JLabel> labels = labels(panel);

                for (String key : List.of("dashboard.attention.inbox", "dashboard.attention.stalled",
                        "dashboard.attention.missed", "dashboard.attention.followups",
                        "dashboard.attention.overdue")) {
                    String text = NbBundle.getMessage(DashboardPanel.class, key, 1);
                    assertTrue(key, labels.stream().anyMatch(label -> label.getText().contains(text)
                            && label.getMouseListeners().length > 0));
                }
                for (String key : List.of("dashboard.group.plan", "dashboard.group.act",
                        "dashboard.group.followup", "dashboard.group.review")) {
                    String text = NbBundle.getMessage(DashboardPanel.class, key);
                    assertTrue(key, labels.stream().anyMatch(label -> label.getText().equalsIgnoreCase(text)));
                }
                assertTrue(labels.stream().anyMatch(label -> label.getText().contains("Missed scheduled action")
                        && label.getMouseListeners().length > 0));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static List<JLabel> labels(Component component) {
        List<JLabel> labels = new ArrayList<>();
        if (component instanceof JLabel label) {
            labels.add(label);
        }
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                labels.addAll(labels(child));
            }
        }
        return labels;
    }

    private static List<JLabel> webShortcuts(DashboardPanel panel) {
        return labels(panel).stream().filter(label -> label.getToolTipText() != null
                && (label.getToolTipText().startsWith("http://")
                || label.getToolTipText().startsWith("https://"))).toList();
    }

    private static List<JLabel> fileShortcuts(DashboardPanel panel) {
        return labels(panel).stream().filter(label -> label.getToolTipText() != null
                && label.getToolTipText().regionMatches(true, 0, "file:", 0, 5)).toList();
    }

    private static Component group(DashboardPanel panel, String key) {
        String title = NbBundle.getMessage(DashboardPanel.class, key);
        return labels(panel).stream().filter(label -> label.getText().equals(title))
                .findFirst().orElseThrow().getParent();
    }

    private static java.awt.Rectangle boundsIn(Component component, Component ancestor) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), ancestor);
    }

    private static void layout(Component component) {
        if (component instanceof java.awt.Container container) {
            container.doLayout();
            for (Component child : container.getComponents()) {
                layout(child);
            }
        }
    }

    private static void paintDashboard(JScrollPane scroll, DashboardPanel panel) {
        scroll.validate();
        layout(panel);
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                panel.getWidth(), panel.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
    }

    @Test
    public void attentionJumpShowsStalledProjectRowsNotJustTheHeading() throws Exception {
        Data[] original = new Data[1];
        DashboardPanel[] dashboard = new DashboardPanel[1];
        JScrollPane[] scroll = new JScrollPane[1];
        JLabel[] heading = new JLabel[1];
        JLabel[] firstProject = new JLabel[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                original[0] = DataLookup.instance().lookup(Data.class);
                Data data = new Data();
                for (int i = 0; i < 15; i++) {
                    Project project = new Project(data);
                    project.setDescription("Stalled-row-" + i);
                    Action inactive = new Action(data);
                    inactive.setState(new ActionStateInactive());
                    project.add(inactive);
                    data.getRootProjects().add(project);
                }
                DataLookup.instance().setData(data);
                DashboardPanel panel = new DashboardPanel();
                dashboard[0] = panel;
                panel.refresh();
                JScrollPane pane = new JScrollPane(panel);
                scroll[0] = pane;
                pane.setSize(480, 260);
                pane.doLayout();
                pane.getViewport().doLayout();
                layout(panel);
                String stalledHeading = NbBundle.getMessage(DashboardPanel.class, "dashboard.stalled") + " (15)";
                heading[0] = labels(panel).stream()
                        .filter(label -> label.getText().equals(stalledHeading)).findFirst().orElseThrow();
                firstProject[0] = labels(panel).stream()
                        .filter(label -> label.getText().contains("Stalled-row-")).findFirst().orElseThrow();
                assertTrue(boundsIn(heading[0], panel).y > pane.getViewport().getExtentSize().height);
                String warning = NbBundle.getMessage(DashboardPanel.class, "dashboard.attention.stalled");
                click(labels(panel).stream().filter(label -> label.getText().contains(warning))
                        .findFirst().orElseThrow());
            });
            SwingUtilities.invokeAndWait(() -> {
                var viewport = scroll[0].getViewport();
                int expectedY = Math.min(boundsIn(heading[0], dashboard[0]).y,
                        dashboard[0].getHeight() - viewport.getExtentSize().height);
                assertEquals(expectedY, viewport.getViewPosition().y);
                assertTrue("The first project must be fully visible",
                        viewport.getViewRect().contains(boundsIn(firstProject[0], dashboard[0])));
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> DataLookup.instance().setData(original[0]));
        }
    }

    private static void click(JLabel label) {
        MouseEvent click = new MouseEvent(label, MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(), 0, 1, 1, 1, false);
        for (var listener : label.getMouseListeners()) {
            listener.mouseClicked(click);
        }
    }

    @Test
    public void nextActionsShowAllExpandsInPlaceAtEveryBoundary() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                for (int count : new int[]{0, 1, 10, 11, 12, 1000}) {
                    Data data = new Data();
                    for (int i = 0; i < count; i++) {
                        Action action = new Action(data);
                        action.setDescription("Next-action-row-" + i + "<&>");
                        data.getRootActions().add(action);
                    }
                    DataLookup.instance().setData(data);
                    List<Action> selected = new ArrayList<>();
                    DashboardPanel panel = new DashboardPanel(uri -> fail("Not a call"), selected::add,
                            future -> fail("Not a someday item"));
                    panel.refresh();
                    List<JLabel> rows = nextActionRows(panel);
                    JLabel showAll = showAllLink(panel, count);
                    boolean collapsed = count > 11;
                    assertEquals(collapsed ? 10 : count, rows.size());
                    assertEquals(collapsed, showAll != null);
                    if (collapsed) {
                        assertTrue(showAll.getParent().getComponentZOrder(showAll)
                                > showAll.getParent().getComponentZOrder(rows.getLast()));
                        click(showAll);
                        rows = nextActionRows(panel);
                        assertEquals(count, rows.size());
                        click(rows.getLast());
                        assertEquals(1, selected.size());
                        assertTrue(selected.get(0).getDescription().startsWith("Next-action-row-"));
                    }
                }
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static List<JLabel> nextActionRows(DashboardPanel panel) {
        List<JLabel> rows = new ArrayList<>();
        for (Component component : labels(panel)) {
            if (component instanceof JLabel label && label.getText().contains("Next-action-row-")) {
                assertTrue(label.getText().contains("&lt;&amp;&gt;"));
                assertTrue(label.getMouseListeners().length > 0);
                rows.add(label);
            }
        }
        return rows;
    }

    private static JLabel showAllLink(DashboardPanel panel, int count) {
        String text = NbBundle.getMessage(DashboardPanel.class, "dashboard.show.all", count);
        for (Component component : labels(panel)) {
            if (component instanceof JLabel label && label.getText().contains(text)) {
                return label;
            }
        }
        return null;
    }
}
