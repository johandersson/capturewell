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

import au.com.trgtd.tr.appl.Constants;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import tr.model.Data;
import tr.model.Item.Item;
import tr.model.Item.ItemList;
import tr.model.action.Action;
import tr.model.action.ActionState;
import tr.model.action.ActionStateDelegated;
import tr.model.action.ActionStateScheduled;
import tr.model.action.ImportedCalendarOccurrences;
import tr.model.action.ImportedCalendarOccurrences.Occurrence;
import tr.model.future.Future;
import tr.model.goals.data.Goal;
import tr.model.project.Project;
import tr.model.thought.Thought;

/**
 * Snapshot of the data shown on the overview dashboard. Built with a single
 * pass over the projects tree and the single actions.
 */
public final class DashboardModel {

    /** Number of next actions shown before the list is expanded. */
    static final int NEXT_ACTIONS_LIMIT = 10;
    private static final Comparator<Action> NEXT_ACTION_ORDER = Comparator
            .comparing((Action action) -> action.getContext().getName(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Action::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Action::getDescription, String.CASE_INSENSITIVE_ORDER);
    private static final Comparator<Action> DUE_ORDER = Comparator
            .comparing(Action::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Action::getDescription, String.CASE_INSENSITIVE_ORDER);

    /** A project, its depth in the projects tree and its active action count. */
    public record ProjectInfo(Project project, int depth, int activeActions) {}

    /** A goal and the projects directly linked to it. */
    public record GoalInfo(Goal goal, List<Project> projects) {}

    /** A scheduled action or a projected occurrence, linked to its master action. */
    public record ScheduledRow(Action action, Date start, Date end, String description,
            String identity, boolean allDay) {}

    /** Scheduled actions for today, sorted by time. */
    public final List<ScheduledRow> today = new ArrayList<>();
    /** Scheduled actions for the upcoming days after today, sorted by time. */
    public final List<ScheduledRow> upcoming = new ArrayList<>();
    /** Unfinished scheduled actions whose scheduled time has passed. */
    public final List<ScheduledRow> missedScheduled = new ArrayList<>();
    /** Not done, non-scheduled actions due today or earlier. */
    public final List<Action> due = new ArrayList<>();
    /** Not done, non-scheduled actions due before today. */
    public final List<Action> overdue = new ArrayList<>();
    /** Not done, non-scheduled actions due today. */
    public final List<Action> dueToday = new ArrayList<>();
    /** Not done, non-scheduled actions due in the upcoming days after today. */
    public final List<Action> dueUpcoming = new ArrayList<>();
    /** Delegated actions with a follow-up date today or earlier. */
    public final List<Action> followUps = new ArrayList<>();
    /** Available non-Calls Do ASAP actions, sorted by context then due date. */
    public final List<Action> nextActions = new ArrayList<>();
    /** All unfinished Calls actions, earliest due date first. */
    public final List<Action> calls = new ArrayList<>();
    /** Available delegated actions or actions in the Waiting For context. */
    public final List<Action> waitingFor = new ArrayList<>();
    /** Someday/Maybe records, independent of action contexts. */
    public final List<Future> somedayMaybe = new ArrayList<>();
    /** Not done projects with at least one active action, in tree order. */
    public final List<ProjectInfo> activeProjects = new ArrayList<>();
    /** Started, not done projects without any active action, in tree order. */
    public final List<ProjectInfo> stalledProjects = new ArrayList<>();
    /** Unfinished projects with a due date, earliest first. */
    public final List<Project> dueProjects = new ArrayList<>();
    /** Goals and their directly linked projects. */
    public final List<GoalInfo> goals = new ArrayList<>();
    public int inboxCount;
    public int doAsapCount;
    public int nextActionsCount;
    public int callsCount;

    private final long startToday;
    private final long startTomorrow;
    private final long endUpcoming;
    private final long now;
    private final Map<Integer, Project> projectsById = new HashMap<>();

    private DashboardModel(Date now, int upcomingDays) {
        this.now = now.getTime();
        Calendar c = Calendar.getInstance();
        c.setTime(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        startToday = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        startTomorrow = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, upcomingDays);
        endUpcoming = c.getTimeInMillis();
    }

    /**
     * Builds the dashboard model.
     * @param data The data, may be null.
     * @param now The current time.
     * @param upcomingDays The number of days after today to list as upcoming.
     * @return The model.
     */
    public static DashboardModel build(Data data, Date now, int upcomingDays) {
        DashboardModel model = new DashboardModel(now, upcomingDays);
        if (data == null) {
            return model;
        }
        for (Thought thought : data.getThoughtManager().list()) {
            if (!thought.isProcessed()) {
                model.inboxCount++;
            }
        }
        model.visit(data.getRootProjects(), -1, true);
        model.visit(data.getRootActions(), -1, false);
        for (Goal goal : data.getGoals()) {
            if (goal.getID() == Constants.ID_ROOT_GOAL) {
                continue;
            }
            List<Project> projects = new ArrayList<>();
            List<Integer> ids = data.getGoalProjectsMap().get(goal.getID());
            if (ids != null) {
                for (Integer id : ids) {
                    Project project = model.projectsById.get(id);
                    if (project != null) {
                        projects.add(project);
                    }
                }
            }
            model.goals.add(new GoalInfo(goal, projects));
        }
        model.goals.sort(Comparator.comparing((GoalInfo info) -> info.goal().getAchievedDate() != null)
                .thenComparing(info -> info.goal().getDescr(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        model.dueProjects.sort(Comparator.comparing(Project::getDueDate)
                .thenComparing(Project::getDescription, String.CASE_INSENSITIVE_ORDER));
        model.somedayMaybe.addAll(data.getFutureManager().list());
        model.somedayMaybe.sort(Comparator.comparing(Future::getDescription, String.CASE_INSENSITIVE_ORDER));
        model.nextActions.sort(NEXT_ACTION_ORDER);
        model.waitingFor.sort(DUE_ORDER);
        model.calls.sort(DUE_ORDER);

        Comparator<ScheduledRow> byScheduled = Comparator.comparing(ScheduledRow::start);
        model.today.sort(byScheduled);
        model.upcoming.sort(byScheduled);
        model.missedScheduled.sort(byScheduled);
        model.due.sort(Comparator.comparing(Action::getDueDate));
        model.overdue.sort(Comparator.comparing(Action::getDueDate));
        model.dueToday.sort(Comparator.comparing(Action::getDueDate));
        model.dueUpcoming.sort(DUE_ORDER);
        model.followUps.sort(Comparator.comparing(a -> ((ActionStateDelegated) a.getState()).getDate()));
        return model;
    }

    /* Returns the number of active actions in the subtree of the project. */
    private int visit(Project project, int depth, boolean projectsTree) {
        boolean listed = depth >= 0 && !project.isDone();
        if (depth >= 0 && projectsTree) {
            projectsById.put(project.getID(), project);
            if (listed && project.getDueDate() != null) {
                dueProjects.add(project);
            }
        }
        int activeIndex = activeProjects.size();
        int stalledIndex = stalledProjects.size();
        int active = 0;
        for (Item child : project.getChildren()) {
            if (child instanceof Action action) {
                if (classify(action)) {
                    active++;
                }
            } else if (child instanceof Project sub) {
                active += visit(sub, depth + 1, projectsTree);
            }
        }
        if (listed) {
            if (active > 0) {
                activeProjects.add(activeIndex, new ProjectInfo(project, depth, active));
            } else if (!isNotStarted(project)) {
                stalledProjects.add(stalledIndex, new ProjectInfo(project, depth, 0));
            }
        }
        return active;
    }

    /* Adds the action to the matching dashboard lists and returns whether it is active. */
    private boolean classify(Action action) {
        ActionState state = action.getState();
        boolean series = state instanceof ActionStateScheduled && ImportedCalendarOccurrences.isSeries(action);
        if (series && state instanceof ActionStateScheduled scheduled) {
            classifySeries(action, scheduled);
        }
        if (action.isDone()) {
            return false;
        }
        Date start = action.getStartDate();
        if (action.isActive() && (state instanceof ActionStateDelegated
                || action.getContext().hasName("Waiting For"))
                && (start == null || start.getTime() < startTomorrow)) {
            waitingFor.add(action);
        }
        boolean call = action.getContext().hasName("Calls");
        if (call) {
            callsCount++;
            calls.add(action);
        }
        if (state instanceof ActionStateScheduled scheduled && !series) {
            Date date = scheduled.getDate();
            if (date != null) {
                ScheduledRow row = actualRow(action, date);
                long t = date.getTime();
                if (t < now) {
                    missedScheduled.add(row);
                }
                if (t >= startToday && t < startTomorrow) {
                    today.add(row);
                } else if (t >= startTomorrow && t < endUpcoming) {
                    upcoming.add(row);
                }
            }
        } else if (!(state instanceof ActionStateScheduled)) {
            if (state instanceof ActionStateDelegated delegated) {
                Date followUp = delegated.getDate();
                if (followUp != null && followUp.getTime() < startTomorrow) {
                    followUps.add(action);
                }
            } else if (action.isStateASAP()) {
                if (start == null || start.getTime() < startTomorrow) {
                    doAsapCount++;
                    if (!call) {
                        nextActionsCount++;
                        nextActions.add(action);
                    }
                }
            }
            Date dueDate = action.getDueDate();
            if (dueDate != null) {
                if (dueDate.getTime() < startTomorrow) {
                    due.add(action);
                    if (dueDate.getTime() < startToday) {
                        overdue.add(action);
                    } else {
                        dueToday.add(action);
                    }
                } else if (dueDate.getTime() < endUpcoming) {
                    dueUpcoming.add(action);
                }
            }
        }
        return action.isActive();
    }

    private void classifySeries(Action action, ActionStateScheduled scheduled) {
        Date actual = scheduled.getDate();
        if (!action.isDone() && actual != null && actual.getTime() < now) {
            missedScheduled.add(actualRow(action, actual));
        }
        for (Occurrence occurrence : ImportedCalendarOccurrences.between(
                action, new Date(startToday), new Date(endUpcoming))) {
            Date start = occurrence.start();
            Date end = occurrence.end();
            if (start == null || end == null || !start.before(end)
                    || (action.isDone() && start.equals(actual))) {
                continue;
            }
            ScheduledRow row = new ScheduledRow(action, start, end, occurrence.description(),
                    occurrence.identity(), occurrence.allDay());
            if (start.getTime() < startTomorrow && end.getTime() > startToday) {
                today.add(row);
            }
            if (endUpcoming > startTomorrow && start.getTime() < endUpcoming && end.getTime() > startTomorrow) {
                upcoming.add(row);
            }
        }
    }

    private static ScheduledRow actualRow(Action action, Date date) {
        return new ScheduledRow(action, date, null, action.getDescription(), null, false);
    }

    private boolean isNotStarted(Project project) {
        Date start = project.getStartDate();
        return start != null && start.getTime() >= startTomorrow;
    }

    /**
     * Gets the project that directly contains the action.
     * @param action The action.
     * @return The project or null for single actions.
     */
    public static Project getProject(Action action) {
        ItemList parent = action.getParent();
        if (parent instanceof Project project && !project.isRoot()) {
            return project;
        }
        return null;
    }
}
