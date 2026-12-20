/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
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
                assertTrue(listContains(panel, "Needs an action: New empty project"));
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

    private static boolean listContains(java.awt.Container parent, String text) {
        for (java.awt.Component child : parent.getComponents()) {
            if (child instanceof javax.swing.JList<?> list) {
                for (int i = 0; i < list.getModel().getSize(); i++) {
                    if (list.getModel().getElementAt(i).toString().contains(text)) {
                        return true;
                    }
                }
            }
            if (child instanceof java.awt.Container nested && listContains(nested, text)) {
                return true;
            }
        }
        return false;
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

    private static Date date(LocalDate day) {
        return Date.from(day.atStartOfDay(ZONE).toInstant());
    }
}
