/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.project;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.beans.PropertyChangeListener;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import org.openide.util.NbBundle;
import tr.model.goals.ctrl.GoalCtrl;
import tr.model.goals.ctrl.GoalsCtrl;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.goals.ctrl.LevelCtrl;
import tr.model.goals.ctrl.LevelsCtrlLookup;
import tr.model.project.Project;
import tr.model.topic.Topic;

final class ProjectGoalsPanel extends JPanel {
    private final JComboBox<GoalChoice> choices = new JComboBox<>();
    private final JButton add = new JButton(msg("ProjectPanel.goals.add"));
    private final JButton create = new JButton(msg("ProjectPanel.goals.create"));
    private final JPanel linked = new JPanel();
    private final JLabel empty = new JLabel(msg("ProjectPanel.goals.empty"));
    private final PropertyChangeListener linksListener = event -> refresh();
    private Project project;

    ProjectGoalsPanel() {
        super(new BorderLayout(4, 4));
        setName("project.goals.panel");
        setOpaque(false);
        choices.setName("project.goals.choices");
        choices.getAccessibleContext().setAccessibleName(msg("ProjectPanel.goals.choose"));
        add.setName("project.goals.add");
        linked.setName("project.goals.linked");
        linked.setOpaque(false);
        linked.setLayout(new BoxLayout(linked, BoxLayout.Y_AXIS));
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        controls.setOpaque(false);
        controls.add(choices);
        controls.add(add);
        create.setName("project.goals.create");
        controls.add(create);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(new JLabel(msg("ProjectPanel.goals.help")), BorderLayout.NORTH);
        header.add(controls, BorderLayout.CENTER);
        header.add(empty, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(linked, BorderLayout.CENTER);
        add.addActionListener(event -> addSelected());
        choices.addActionListener(event -> add.setEnabled(project != null && choices.getSelectedItem() != null));
        create.addActionListener(event -> createGoal());
        choices.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent event) {
                refresh();
            }
            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent event) {
            }
            @Override
            public void popupMenuCanceled(PopupMenuEvent event) {
            }
        });
    }

    void setProject(Project project) {
        if (this.project != null) {
            this.project.removePropertyChangeListener(Project.PROP_GOAL_LINKS, linksListener);
        }
        this.project = project;
        if (project != null) {
            project.addPropertyChangeListener(Project.PROP_GOAL_LINKS, linksListener);
        }
        refresh();
    }

    private void refresh() {
        choices.removeAllItems();
        linked.removeAll();
        GoalsCtrl goals = GoalsCtrlLookup.getGoalsCtrl();
        if (project != null && goals != null) {
            List<GoalCtrl> projectGoals = goals.getProjectGoals(project.getID());
            Set<Integer> linkedIds = new HashSet<>();
            for (GoalCtrl goal : projectGoals) {
                if (goal != null) {
                    linkedIds.add(goal.getID());
                    JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
                    row.setOpaque(false);
                    row.add(new JLabel(goal.getDescr()));
                    JButton remove = new JButton(msg("ProjectPanel.goals.remove"));
                    remove.setName("project.goals.remove");
                    remove.getAccessibleContext().setAccessibleName(
                            NbBundle.getMessage(ProjectGoalsPanel.class, "ProjectPanel.goals.remove.named", goal.getDescr()));
                    remove.addActionListener(event -> remove(goal));
                    row.add(remove);
                    linked.add(row);
                }
            }
            GoalCtrl root = goals.getRootGoal();
            if (root != null) {
                addChoices(root, "", linkedIds);
            }
        }
        choices.setSelectedIndex(-1);
        choices.setEnabled(project != null && choices.getItemCount() > 0);
        add.setEnabled(false);
        create.setEnabled(project != null);
        empty.setVisible(project != null && choices.getItemCount() == 0);
        revalidate();
        repaint();
    }

    private void addChoices(GoalCtrl parent, String path, Set<Integer> linkedIds) {
        for (GoalCtrl goal : parent.getSubgoals()) {
            if (goal == null) {
                continue;
            }
            String name = path.isEmpty() ? goal.getDescr() : path + " / " + goal.getDescr();
            LevelCtrl level = goal.getLevel();
            if (!goal.isAchieved() && level != null && level.isGoalsHaveProjects()
                    && !linkedIds.contains(goal.getID())) {
                choices.addItem(new GoalChoice(goal, name));
            }
            if (!goal.isAchieved()) {
                addChoices(goal, name, linkedIds);
            }
        }
    }

    private void createGoal() {
        GoalsCtrl goals = GoalsCtrlLookup.getGoalsCtrl();
        if (project == null || goals == null || goals.getRootGoal() == null) {
            return;
        }
        JComboBox<LevelCtrl> levels = new JComboBox<>();
        for (LevelCtrl level : LevelsCtrlLookup.getLevelsCtrl().getLevels()) {
            if (level.isGoalsHaveProjects()) {
                levels.addItem(level);
            }
        }
        if (levels.getItemCount() == 0) {
            JOptionPane.showMessageDialog(this, msg("ProjectPanel.goals.no.level"),
                    msg("ProjectPanel.goals.title"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JComboBox<GoalChoice> parents = new JComboBox<>();
        GoalCtrl root = goals.getRootGoal();
        parents.addItem(new GoalChoice(root, msg("ProjectPanel.goals.top.level")));
        addParents(parents, root, "");
        JTextField description = new JTextField(24);
        JPanel fields = new JPanel(new GridLayout(0, 1, 4, 4));
        fields.add(new JLabel(msg("ProjectPanel.goals.description")));
        fields.add(description);
        fields.add(new JLabel(msg("ProjectPanel.goals.level")));
        fields.add(levels);
        fields.add(new JLabel(msg("ProjectPanel.goals.parent")));
        fields.add(parents);
        while (JOptionPane.showConfirmDialog(this, fields, msg("ProjectPanel.goals.create"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            String name = description.getText().strip();
            if (name.isEmpty()) {
                JOptionPane.showMessageDialog(this, msg("ProjectPanel.goals.description.required"),
                        msg("ProjectPanel.goals.title"), JOptionPane.WARNING_MESSAGE);
                continue;
            }
            GoalChoice parent = (GoalChoice) parents.getSelectedItem();
            LevelCtrl level = (LevelCtrl) levels.getSelectedItem();
            if (!createAndLink(parent.goal(), level, name)) {
                JOptionPane.showMessageDialog(this, msg("ProjectPanel.goals.create.error"),
                        msg("ProjectPanel.goals.title"), JOptionPane.ERROR_MESSAGE);
            }
            refresh();
            return;
        }
    }

    boolean createAndLink(GoalCtrl parent, LevelCtrl level, String name) {
        if (project == null || parent == null || parent.isAchieved() || level == null
                || !level.isGoalsHaveProjects() || name == null || name.isBlank()) {
            return false;
        }
        GoalCtrl goal = parent.insert(level.getID(), Topic.getDefault().getID(), name.strip(),
                null, null, null, null, null, null, null, null, null, null);
        return goal != null && goal.insertGoalProject(project.getID());
    }

    private void addParents(JComboBox<GoalChoice> parents, GoalCtrl parent, String path) {
        for (GoalCtrl goal : parent.getSubgoals()) {
            if (goal == null || goal.isAchieved()) {
                continue;
            }
            String name = path.isEmpty() ? goal.getDescr() : path + " / " + goal.getDescr();
            parents.addItem(new GoalChoice(goal, name));
            addParents(parents, goal, name);
        }
    }

    private void addSelected() {
        GoalChoice choice = (GoalChoice) choices.getSelectedItem();
        if (choice != null && project != null && !choice.goal().insertGoalProject(project.getID())) {
            JOptionPane.showMessageDialog(this, msg("ProjectPanel.goals.error"), msg("ProjectPanel.goals.title"),
                    JOptionPane.ERROR_MESSAGE);
            refresh();
        }
    }

    private void remove(GoalCtrl goal) {
        if (project != null && !goal.removeGoalProject(project.getID())) {
            JOptionPane.showMessageDialog(this, msg("ProjectPanel.goals.error"), msg("ProjectPanel.goals.title"),
                    JOptionPane.ERROR_MESSAGE);
            refresh();
        }
    }

    private static String msg(String key) {
        return NbBundle.getMessage(ProjectGoalsPanel.class, key);
    }

    private record GoalChoice(GoalCtrl goal, String path) {
        @Override
        public String toString() {
            return path;
        }
    }
}
