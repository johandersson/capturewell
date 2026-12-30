/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.overview.dashboard;

import au.com.trgtd.tr.appl.Constants;
import au.com.trgtd.tr.view.notes.NotesUtils;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import tr.model.Data;
import tr.model.Item.Item;
import tr.model.action.Action;
import tr.model.action.ActionStateDelegated;
import tr.model.action.ActionStateScheduled;
import tr.model.action.ImportedCalendarOccurrences;
import tr.model.future.Future;
import tr.model.goals.data.Goal;
import tr.model.information.Information;
import tr.model.project.Project;
import tr.model.thought.Thought;
import tr.model.topic.Topic;

/** Snapshot used by the weekly review; no changes are made while reviewing. */
final class WeeklyReviewModel {
    record CalendarRow(Action action, Date start, Date end, String description, boolean allDay) {}
    record ChecklistRow(Object item, String type, String description) {}

    final List<Thought> inbox = new ArrayList<>();
    final List<Action> actions = new ArrayList<>();
    final List<Action> waiting = new ArrayList<>();
    final List<Project> projects = new ArrayList<>();
    final List<Project> missingActions = new ArrayList<>();
    final List<Goal> goals = new ArrayList<>();
    final List<Topic> areas = new ArrayList<>();
    final List<Future> someday = new ArrayList<>();
    final List<CalendarRow> calendar = new ArrayList<>();
    final List<ChecklistRow> checklists = new ArrayList<>();
    final LocalDate firstDay;
    final LocalDate nextWeek;
    final LocalDate endExclusive;
    private final Date from;
    private final Date to;
    private final boolean includeCalendar;
    private final boolean includeChecklists;
    private final Set<String> reviewedScheduledDescriptions = new HashSet<>();

    private WeeklyReviewModel(LocalDate today, ZoneId zone, boolean includeCalendar, boolean includeChecklists) {
        LocalDate week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        firstDay = week.minusWeeks(2);
        nextWeek = week.plusWeeks(1);
        endExclusive = week.plusWeeks(3);
        from = Date.from(firstDay.atStartOfDay(zone).toInstant());
        to = Date.from(endExclusive.atStartOfDay(zone).toInstant());
        this.includeCalendar = includeCalendar;
        this.includeChecklists = includeChecklists;
    }

    static WeeklyReviewModel build(Data data, LocalDate today, ZoneId zone) {
        return build(data, today, zone, true, true);
    }

    static WeeklyReviewModel build(Data data, LocalDate today, ZoneId zone,
            boolean includeCalendar, boolean includeChecklists) {
        WeeklyReviewModel model = new WeeklyReviewModel(today, zone, includeCalendar, includeChecklists);
        for (Topic topic : data.getTopicManager().list()) {
            if (!Topic.isDefault(topic)) {
                model.areas.add(topic);
            }
        }
        for (Thought thought : data.getThoughtManager().list()) {
            if (!thought.isProcessed()) {
                model.inbox.add(thought);
            }
            model.check(thought, "thought", thought.getDescription(), thought.getNotes());
        }
        for (Information reference : data.getInformationManager().list()) {
            model.check(reference, "reference", reference.getDescription(), reference.getNotes());
        }
        for (Future future : data.getFutureManager().list()) {
            model.someday.add(future);
            model.check(future, "someday", future.getDescription(), future.getNotes());
        }
        for (Goal goal : data.getGoals()) {
            if (goal.getID() != Constants.ID_ROOT_GOAL) {
                model.goals.add(goal);
                model.check(goal, "goal", goal.getDescr(), goal.getNotes());
            }
        }
        model.visit(data.getRootProjects(), true, true, false);
        model.visit(data.getRootActions(), false, true, false);
        if (includeChecklists) {
            model.visit(data.getRootFutures(), false, false, false);
            model.visit(data.getRootTemplates(), false, false, false);
        }
        model.calendar.sort(Comparator.comparing(CalendarRow::start)
                .thenComparing(CalendarRow::description, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        model.goals.sort(Comparator.comparing(Goal::getDescr, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        model.areas.sort(Comparator.naturalOrder());
        model.checklists.sort(Comparator.comparing(ChecklistRow::description,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return model;
    }

    private boolean visit(Project project, boolean activeTree, boolean reviewTree, boolean includeProject) {
        if (includeProject) {
            check(project, "project", project.getDescription(), project.getNotes());
            if (activeTree && !project.isDone()) {
                projects.add(project);
            }
        }
        boolean hasCurrentAction = false;
        for (Item item : project.getChildren()) {
            if (item instanceof Project child) {
                boolean childCurrent = visit(child, activeTree, reviewTree, true);
                if (!child.isDone() && childCurrent) {
                    hasCurrentAction = true;
                }
            } else if (item instanceof Action action) {
                check(action, "action", action.getDescription(), action.getNotes());
                if (reviewTree) {
                    if (!action.isDone() && firstReviewOccurrence(action)) {
                        actions.add(action);
                        if (action.getState() instanceof ActionStateDelegated
                                || action.getContext().hasName("Waiting For")) {
                            waiting.add(action);
                        }
                    }
                    if (includeCalendar) {
                        addCalendar(action);
                    }
                }
                if (action.isActive()) {
                    hasCurrentAction = true;
                }
            }
        }
        if (activeTree && includeProject && !project.isDone() && !hasCurrentAction) {
            missingActions.add(project);
        }
        return hasCurrentAction;
    }

    private boolean firstReviewOccurrence(Action action) {
        if (!(action.getState() instanceof ActionStateScheduled)) {
            return true;
        }
        String description = action.getDescription().strip().toLowerCase(Locale.ROOT);
        return description.isEmpty() || reviewedScheduledDescriptions.add(description);
    }

    private void addCalendar(Action action) {
        if (!(action.getState() instanceof ActionStateScheduled scheduled)) {
            return;
        }
        if (ImportedCalendarOccurrences.isSeries(action)) {
            for (var occurrence : ImportedCalendarOccurrences.between(action, from, to)) {
                if (occurrence.start() != null && occurrence.end() != null
                        && occurrence.start().before(to) && occurrence.end().after(from)) {
                    calendar.add(new CalendarRow(action, occurrence.start(), occurrence.end(),
                            occurrence.description(), occurrence.allDay()));
                }
            }
        } else if (scheduled.getDate() != null) {
            Date start = scheduled.getDate();
            long duration = scheduled.getDurationHours() * 3600L + scheduled.getDurationMinutes() * 60L;
            Date end = Date.from(start.toInstant().plusSeconds(duration));
            if (start.before(to) && (end.after(from) || !start.before(from))) {
                calendar.add(new CalendarRow(action, start, end, action.getDescription(), false));
            }
        }
    }

    private void check(Object item, String type, String description, String notes) {
        if (includeChecklists && NotesUtils.hasChecklist(notes)) {
            checklists.add(new ChecklistRow(item, type, description));
        }
    }
}
