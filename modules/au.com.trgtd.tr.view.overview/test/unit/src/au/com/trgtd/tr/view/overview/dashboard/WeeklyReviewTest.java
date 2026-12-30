/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
import tr.model.action.Recurrence;
import tr.model.action.ActionStateInactive;
import tr.model.action.ActionStateScheduled;
import tr.model.action.ImportedCalendarOccurrences.Occurrence;
import tr.model.future.Future;
import tr.model.goals.data.Goal;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.information.Information;
import tr.model.project.Project;
import tr.model.thought.Thought;
import tr.model.topic.Topic;
import au.com.trgtd.tr.view.process.ProcessPanel;
import au.com.trgtd.tr.view.actn.ActionPanel;
import au.com.trgtd.tr.view.project.ProjectPanel;
import au.com.trgtd.tr.view.someday.screen.SomedayPanel;
import java.awt.Color;
import java.util.ArrayList;
import javax.swing.JTable;
import javax.swing.JTree;
import javax.swing.text.JTextComponent;

public class WeeklyReviewTest {
    private static final ZoneId ZONE = ZoneId.of("America/New_York");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 4);

    @Test
    public void gatesInboxAndEveryUnfinishedProjectIncludingFutureAndNestedProjects() {
        Data data = new Data();
        Thought thought = new Thought(data.getNextID());
        data.getThoughtManager().add(thought);
        Project parent = project(data, "Parent");
        Project child = project(data, "Child");
        parent.add(child);
        Project future = project(data, "Future");
        future.setStartDate(date(TODAY.plusMonths(1)));
        Action inactive = new Action(data);
        inactive.setState(new ActionStateInactive());
        future.add(inactive);
        Project complete = project(data, "Complete");
        complete.setDone(true);
        data.getRootProjects().add(parent);
        data.getRootProjects().add(future);
        data.getRootProjects().add(complete);
        WeeklyReviewModel model = build(data);
        assertEquals(1, model.inbox.size());
        assertEquals(List.of(child, parent, future), model.missingActions);
        assertFalse(WeeklyReviewPanel.blockingMessage(WeeklyReviewPanel.Step.INBOX, model).isBlank());
        assertFalse(WeeklyReviewPanel.blockingMessage(WeeklyReviewPanel.Step.PROJECTS, model).isBlank());
        assertFalse(WeeklyReviewPanel.blockingMessage(WeeklyReviewPanel.Step.IDEAS, model).isBlank());
        thought.setProcessed(true);
        child.add(new Action(data));
        future.add(new Action(data));
        model = build(data);
        assertTrue(model.missingActions.isEmpty());
        assertTrue(WeeklyReviewPanel.blockingMessage(WeeklyReviewPanel.Step.INBOX, model).isBlank());
        assertTrue(WeeklyReviewPanel.blockingMessage(WeeklyReviewPanel.Step.IDEAS, model).isBlank());
    }

    @Test
    public void actualAndRecurringEventsCoverExactlyFiveCalendarWeeks() {
        Data data = new Data();
        LocalDate monday = LocalDate.of(2026, 11, 2);
        Action before = scheduled(data, monday.minusWeeks(2).minusDays(1), "Before");
        Action first = scheduled(data, monday.minusWeeks(2), "First");
        Action thisWeek = scheduled(data, monday.plusDays(5), "This week");
        Action last = scheduled(data, monday.plusWeeks(3).minusDays(1), "Last");
        Action after = scheduled(data, monday.plusWeeks(3), "After");
        Action series = scheduled(data, monday.minusMonths(1), "Series");
        for (Action action : List.of(before, first, thisWeek, last, after, series)) {
            data.getRootActions().add(action);
        }

        try {
            Date start = date(monday.plusWeeks(1));
            TestOccurrencesProvider.SERIES.put(series,
                    List.of(new Occurrence(start, date(monday.plusWeeks(1).plusDays(1)), "Occurrence", "one", true)));
            WeeklyReviewModel model = build(data);
            assertEquals(monday.minusWeeks(2), model.firstDay);
            assertEquals(monday.plusWeeks(1), model.nextWeek);
            assertEquals(monday.plusWeeks(3), model.endExclusive);
            assertEquals(List.of("First", "This week", "Occurrence", "Last"),
                    model.calendar.stream().map(WeeklyReviewModel.CalendarRow::description).toList());
        } finally {
            TestOccurrencesProvider.SERIES.clear();
        }
    }

    @Test
    public void actionsListShowsScheduledItemsWithTheSameNameOnlyOnce() {
        Data data = new Data();
        Recurrence recurrence = new Recurrence(data.getNextID());
        Action first = recurring(data, TODAY, "Repeated", recurrence);
        Action second = recurring(data, TODAY.plusDays(1), "Repeated", recurrence);
        Action third = recurring(data, TODAY.plusDays(2), "Repeated", recurrence);
        Action ordinary = scheduled(data, TODAY.plusDays(3), "Repeated");
        data.getRootActions().add(first);
        data.getRootActions().add(second);
        data.getRootActions().add(third);
        data.getRootActions().add(ordinary);

        WeeklyReviewModel model = build(data);

        assertEquals(List.of(first), model.actions);
        assertEquals(4, model.calendar.size());
    }

    @Test
    public void actionsListKeepsOrdinaryActionsWithTheSameName() {
        Data data = new Data();
        Action first = new Action(data);
        first.setDescription("Repeated");
        Action second = new Action(data);
        second.setDescription("Repeated");
        data.getRootActions().add(first);
        data.getRootActions().add(second);

        WeeklyReviewModel model = build(data);

        assertEquals(List.of(first, second), model.actions);
    }

    @Test
    public void calendarShowsOverlappingEventsOnEachDayWithoutIncludingExclusiveEnd() {
        Data data = new Data();
        LocalDate first = TODAY.with(java.time.DayOfWeek.MONDAY).minusWeeks(2);
        Action series = scheduled(data, first.minusDays(10), "Spanning event");
        data.getRootActions().add(series);
        try {
            TestOccurrencesProvider.SERIES.put(series, List.of(new Occurrence(
                    date(first.minusDays(1)), date(first.plusDays(2)), "Spanning event", "one", true)));
            WeeklyReviewModel model = build(data);
            assertEquals(1, model.calendar.size());
            WeeklyReviewModel.CalendarRow event = model.calendar.get(0);
            assertTrue(WeeklyReviewPanel.occursOn(event, first, ZONE));
            assertTrue(WeeklyReviewPanel.occursOn(event, first.plusDays(1), ZONE));
            assertFalse(WeeklyReviewPanel.occursOn(event, first.plusDays(2), ZONE));
        } finally {
            TestOccurrencesProvider.SERIES.clear();
        }
    }

    @Test
    public void checklistsIncludeAllSupportedNoteOwnersAndAllProjectTrees() {
        Data data = new Data();
        Thought thought = new Thought(data.getNextID());
        thought.setNotes("\u2610 Inbox");
        data.getThoughtManager().add(thought);
        Information reference = new Information(data.getNextID());
        reference.setNotes("\u2611 Reference");
        data.getInformationManager().add(reference);
        Future someday = new Future(data.getNextID());
        someday.setNotes("ordinary text\n\u2610 Maybe");
        data.getFutureManager().add(someday);
        Goal goal = new Goal(data.getNextID(), 1, null, "Goal", null, null, null, null,
                null, null, "\u2610 Goal", new Date(), null, null, null);
        data.getGoals().add(goal);
        Project project = project(data, "Project");
        project.setNotes("\u2610 Project");
        Action action = new Action(data);
        action.setNotes("\u2610 Action");
        project.add(action);
        data.getRootProjects().add(project);
        Project template = project(data, "Template");
        template.setNotes("\u2610 Template");
        data.getRootTemplates().add(template);
        Action notChecklist = new Action(data);
        notChecklist.setNotes("Literal \u2610 and \u2611no space");
        data.getRootActions().add(notChecklist);

        List<Object> items = build(data).checklists.stream().map(WeeklyReviewModel.ChecklistRow::item).toList();
        assertEquals(7, items.size());
        assertTrue(items.containsAll(List.of(thought, reference, someday, goal, project, action, template)));
        assertFalse(items.contains(notChecklist));
    }

    @Test
    public void panelRechecksDataOnAdvanceAndBeforeFinish() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                boolean[] finished = {false};
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> finished[0] = true);
                Thought thought = new Thought(data.getNextID());
                data.getThoughtManager().add(thought);
                panel.advance();
                assertTrue(containsText(panel, "Step 1 of 10"));
                thought.setProcessed(true);
                for (int i = 0; i < 9; i++) {
                    panel.advance();
                }
                assertTrue(containsText(panel, "Step 10 of 10"));
                Project empty = project(data, "New empty project");
                data.getRootProjects().add(empty);
                panel.advance();
                assertFalse(finished[0]);
                assertTrue(containsText(panel, "projects need a current action"));
                assertTrue(treeContains(panel, "Needs an action: New empty project"));
                empty.add(new Action(data));
                data.getThoughtManager().add(new Thought(data.getNextID()));
                panel.advance();
                assertFalse(finished[0]);
                assertTrue(containsText(panel, "remaining inbox items"));
                data.getThoughtManager().list().getLast().setProcessed(true);
                panel.advance();
                assertTrue(finished[0]);

                DataLookup.instance().setData(new Data());
                finished[0] = false;
                panel.advance();
                assertFalse(finished[0]);
                assertTrue(containsText(panel, "data file changed"));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void clearYourMindShowsAllAreasInTheirColorsWithoutLinkedItems() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });
                panel.advance();
                assertTrue(containsText(panel, "There are no Areas of Focus to review yet."));

                Topic work = new Topic(data.getNextID());
                work.setName("Work");
                work.setBackground(new Color(0x33, 0x66, 0x99));
                work.setForeground(Color.WHITE);
                Topic health = new Topic(data.getNextID());
                health.setName("Health");
                health.setBackground(new Color(0xdd, 0xee, 0xaa));
                health.setForeground(Color.BLACK);
                data.getTopicManager().add(work);
                data.getTopicManager().add(health);
                Project project = project(data, "Linked project");
                project.setTopic(work);
                Action action = new Action(data);
                action.setDescription("Linked action");
                action.setTopic(work);
                project.add(action);
                data.getRootProjects().add(project);

                panel.refresh();
                List<javax.swing.JLabel> labels = new ArrayList<>();
                collectAreaLabels(panel, labels);
                assertEquals(List.of("Health", "Work"), labels.stream().map(javax.swing.JLabel::getText).toList());
                assertEquals(health.getBackground(), labels.get(0).getBackground());
                assertEquals(health.getForeground(), labels.get(0).getForeground());
                assertEquals(work.getBackground(), labels.get(1).getBackground());
                assertEquals(work.getForeground(), labels.get(1).getForeground());
                assertNull(findButton(panel, "Linked action"));
                assertNull(findButton(panel, "Linked project"));
                assertNotNull(findButton(panel, "Add Action"));

                health.setName("Wellbeing");
                panel.refresh();
                labels.clear();
                collectAreaLabels(panel, labels);
                assertEquals(List.of("Wellbeing", "Work"), labels.stream().map(javax.swing.JLabel::getText).toList());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void inboxCanBeProcessedInsideTheReview() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Process inside review");
                data.getThoughtManager().add(thought);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });
                assertNotNull(findComponent(panel, ProcessPanel.class));
                findButton(panel, "Process Item").doClick();
                assertTrue(thought.isProcessed());
                assertEquals("Process inside review",
                        data.getRootActions().getChildren(Action.class).get(0).getDescription());
                panel.advance();
                assertTrue(containsText(panel, "Step 2 of 10"));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void reviewRefreshesAnInboxItemProcessedInAnotherView() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Thought first = new Thought(data.getNextID());
                first.setDescription("First");
                Thought second = new Thought(data.getNextID());
                second.setDescription("Second");
                data.getThoughtManager().add(first);
                data.getThoughtManager().add(second);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });
                first.setProcessed(true);
                panel.refresh();
                findButton(panel, "Process Item").doClick();
                assertTrue(second.isProcessed());
                assertEquals(1, data.getRootActions().size());
                assertEquals("Second", data.getRootActions().getChildren(Action.class).get(0).getDescription());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void refreshingVisibleReviewPreservesUnfinishedInboxEdits() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            WeeklyReviewPanel panel = null;
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Original");
                data.getThoughtManager().add(thought);
                panel = new WeeklyReviewPanel(data, () -> { });
                panel.addNotify();
                ProcessPanel process = findComponent(panel, ProcessPanel.class);
                field(process, "descrField").setText("Unfinished edit");
                panel.refresh();
                assertSame(process, findComponent(panel, ProcessPanel.class));
                assertEquals("Unfinished edit", field(process, "descrField").getText());
                assertEquals("Unfinished edit", thought.getProcessingDraft().description);
                findButton(panel, "Process Item").doClick();
                assertEquals("Unfinished edit",
                        data.getRootActions().getChildren(Action.class).get(0).getDescription());
            } finally {
                if (panel != null) {
                    panel.removeNotify();
                }
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void somedayReprocessingReturnsToReviewAfterInboxIsClear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Future future = new Future(data.getNextID());
                future.setDescription("New possibility");
                future.setNotes("Keep these notes");
                data.getFutureManager().add(future);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });
                for (int i = 0; i < 8; i++) {
                    panel.advance();
                }
                assertTrue(containsText(panel, "Step 9 of 10"));
                panel.sendToInbox(future);
                assertTrue(containsText(panel, "Step 1 of 10"));
                assertEquals(0, data.getFutureManager().size());
                assertEquals("Keep these notes", data.getThoughtManager().list().get(0).getNotes());
                panel.advance();
                assertTrue(containsText(panel, "Step 1 of 10"));
                findButton(panel, "Process Item").doClick();
                panel.advance();
                assertTrue(containsText(panel, "Step 9 of 10"));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void calendarRendersEventsInWeekAndDayGrids() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                LocalDate today = LocalDate.now();
                Action current = scheduled(data, today, "Current event");
                Action upcoming = scheduled(data, today.plusWeeks(2), "Future event");
                data.getRootActions().add(current);
                data.getRootActions().add(upcoming);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });
                for (int i = 0; i < 3; i++) {
                    panel.advance();
                }
                assertEquals(3, countWeekGrids(panel));
                assertNotNull(findButton(panel, "Current event"));
                assertNull(findButton(panel, "Future event"));
                panel.advance();
                assertEquals(2, countWeekGrids(panel));
                assertNotNull(findButton(panel, "Future event"));
                assertNull(findButton(panel, "Current event"));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void reviewUsesNativeListsForActionsProjectsAndFinalInbox() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Project project = project(data, "Native project");
                Action action = new Action(data);
                action.setDescription("Native action");
                project.add(action);
                data.getRootProjects().add(project);
                WeeklyReviewPanel panel = new WeeklyReviewPanel(data, () -> { });

                panel.advance();
                panel.advance();
                JTable actions = findNamedComponent(panel, JTable.class, "weekly.actions.table");
                assertNotNull(actions);
                assertEquals(1, actions.getRowCount());
                assertEquals("Native action", actions.getValueAt(0, 2).toString());
                assertTrue(actions.isCellEditable(0, 1));
                assertNull(findButton(panel, "Native action"));

                for (int i = 0; i < 4; i++) {
                    panel.advance();
                }
                JTree projects = findNamedComponent(panel, JTree.class, "weekly.projects.tree");
                assertNotNull(projects);
                assertTrue(treeContains(panel, "Native project"));

                for (int i = 0; i < 3; i++) {
                    panel.advance();
                }
                Thought remaining = new Thought(data.getNextID());
                remaining.setDescription("Remaining inbox item");
                data.getThoughtManager().add(remaining);
                panel.refresh();
                assertNotNull(findComponent(panel, ProcessPanel.class));
                assertTrue(containsText(panel, "Inbox items remaining: 1"));
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void temporaryEditorsFlushPendingTextBeforeClosing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Action action = new Action(data);
                ActionPanel actionEditor = new ActionPanel();
                actionEditor.initModel(action);
                actionEditor.addNotify();
                field(actionEditor, "descriptionText").setText("Edited action");
                field(actionEditor, "successText").setText("Edited outcome");
                actionEditor.removeNotify();
                actionEditor.disposeEditor();
                assertEquals("Edited action", action.getDescription());
                assertEquals("Edited outcome", action.getSuccess());

                Project project = project(data, "Before");
                ProjectPanel projectEditor = new ProjectPanel();
                projectEditor.initModel(project);
                projectEditor.addNotify();
                field(projectEditor, "descriptionText").setText("Edited project");
                field(projectEditor, "purposeTextArea").setText("Edited purpose");
                projectEditor.removeNotify();
                projectEditor.disposeEditor();
                assertEquals("Edited project", project.getDescription());
                assertEquals("Edited purpose", project.getPurpose());

                Future future = new Future(data.getNextID());
                SomedayPanel futureEditor = new SomedayPanel();
                futureEditor.initModel(future);
                futureEditor.addNotify();
                field(futureEditor, "descrField").setText("Edited someday");
                futureEditor.removeNotify();
                futureEditor.flushTextEdits();
                futureEditor.initModel(null);
                assertEquals("Edited someday", future.getDescription());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void checklistEditorsPersistThoughtAndGoalChanges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                Thought thought = new Thought(data.getNextID());
                thought.setNotes("\u2610 Thought");
                data.getThoughtManager().add(thought);
                var thoughtEditor = WeeklyReviewPanel.notesEditor(thought);
                thoughtEditor.setTextMode();
                thoughtEditor.setText("\u2611 Thought");
                assertEquals("\u2611 Thought", thought.getNotes());

                var goal = GoalsCtrlLookup.getGoalsCtrl().getRootGoal().insert(1, Topic.getDefault().getID(),
                        "Goal", null, null, null, null, null, null, "\u2610 Goal", null, null, null);
                var goalEditor = WeeklyReviewPanel.notesEditor(goal);
                goalEditor.setTextMode();
                goalEditor.setText("\u2611 Goal");
                assertEquals("\u2611 Goal", data.getGoals().stream()
                        .filter(item -> item.getID() == goal.getID()).findFirst().orElseThrow().getNotes());
                goalEditor.setNotable(null);
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static boolean containsText(java.awt.Container parent, String text) {
        for (java.awt.Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JLabel label && label.getText().contains(text)) {
                return true;
            }
            if (child instanceof java.awt.Container nested && containsText(nested, text)) {
                return true;
            }
        }
        return false;
    }

    private static void collectAreaLabels(java.awt.Container parent, List<javax.swing.JLabel> labels) {
        for (java.awt.Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JLabel label && "weekly.area".equals(label.getName())) {
                labels.add(label);
            }
            if (child instanceof java.awt.Container nested) {
                collectAreaLabels(nested, labels);
            }
        }
    }

    private static JButton findButton(java.awt.Container parent, String text) {
        for (java.awt.Component child : parent.getComponents()) {
            if (child instanceof JButton button && button.getText() != null && button.getText().contains(text)) {
                return button;
            }
            if (child instanceof java.awt.Container nested) {
                JButton result = findButton(nested, text);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static <T> T findComponent(java.awt.Container parent, Class<T> type) {
        for (java.awt.Component child : parent.getComponents()) {
            if (type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof java.awt.Container nested) {
                T result = findComponent(nested, type);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static <T extends java.awt.Component> T findNamedComponent(
            java.awt.Container parent, Class<T> type, String name) {
        for (java.awt.Component child : parent.getComponents()) {
            if (type.isInstance(child) && name.equals(child.getName())) {
                return type.cast(child);
            }
            if (child instanceof java.awt.Container nested) {
                T result = findNamedComponent(nested, type, name);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static boolean treeContains(java.awt.Container parent, String text) {
        JTree tree = findComponent(parent, JTree.class);
        if (tree == null) {
            return false;
        }
        for (int row = 0; row < tree.getRowCount(); row++) {
            Object node = tree.getPathForRow(row).getLastPathComponent();
            if (node.toString().contains(text)) {
                return true;
            }
        }
        return false;
    }

    private static int countWeekGrids(java.awt.Container parent) {
        int count = parent.getLayout() instanceof java.awt.GridLayout grid && grid.getColumns() == 7 ? 1 : 0;
        for (java.awt.Component child : parent.getComponents()) {
            if (child instanceof java.awt.Container nested) {
                count += countWeekGrids(nested);
            }
        }
        return count;
    }

    private static JTextComponent field(Object panel, String name) {
        try {
            var field = panel.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (JTextComponent) field.get(panel);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static WeeklyReviewModel build(Data data) {
        return WeeklyReviewModel.build(data, TODAY, ZONE);
    }

    private static Project project(Data data, String name) {
        Project project = new Project(data);
        project.setDescription(name);
        return project;
    }

    private static Action scheduled(Data data, LocalDate when, String name) {
        Action action = new Action(data);
        action.setDescription(name);
        ActionStateScheduled scheduled = new ActionStateScheduled();
        scheduled.setDate(date(when));
        action.setState(scheduled);
        return action;
    }

    private static Action recurring(Data data, LocalDate when, String name, Recurrence recurrence) {
        Action action = scheduled(data, when, name);
        action.setRecurrence(recurrence);
        return action;
    }

    private static Date date(LocalDate day) {
        return Date.from(day.atStartOfDay(ZONE).toInstant());
    }
}
