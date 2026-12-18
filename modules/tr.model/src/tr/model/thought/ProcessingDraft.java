/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package tr.model.thought;

import java.util.Date;
import tr.model.action.Action;
import tr.model.context.Context;
import tr.model.criteria.Value;
import tr.model.project.Project;

/** Unfinished choices in the Inbox processing screen. */
public final class ProcessingDraft {
    public Action action;
    public Action delegationOriginalAction;
    public Project recurrenceProject;
    public boolean actionable;
    public String notActionableChoice;
    public String notes;
    public String success;
    public String description;
    public Context context;
    public Value time;
    public Value energy;
    public Value priority;
    public String status;
    public Date dueDate;
    public Date startDate;
    public Date scheduledDate;
    public int scheduledHour;
    public int scheduledMinute;
    public int durationHour;
    public int durationMinute;
    public Integer delegateId;
    public String delegateName;
    public Date followupDate;
    public boolean done;
    public Date doneDate;
    public Date createdDate;
    public boolean newProject;
    public String newProjectDescription;
    public boolean addToProject;
    public Project project;
    public Date tickleDate;
    public Integer goalLevelId;
    public Integer supergoalId;
}
