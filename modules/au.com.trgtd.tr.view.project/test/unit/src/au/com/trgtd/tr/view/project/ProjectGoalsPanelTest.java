/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.project;

import java.awt.Component;
import java.awt.Container;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.goals.ctrl.GoalCtrl;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.goals.ctrl.LevelsCtrlLookup;
import tr.model.project.Project;
import tr.model.topic.Topic;

public class ProjectGoalsPanelTest {
    @Test
    public void editorLinksAndUnlinksGoalsWithoutChangingOtherProjects() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            ProjectPanel panel = null;
            try {
                Data data = new Data();
                DataLookup.instance().setData(data);
                var eligible = LevelsCtrlLookup.getLevelsCtrl().insertLevel("Projects", true, false, false,
                        false, false, false, false, false, false, "au/com/trgtd/tr/view/goals/resource/Circle.png");
                var ineligible = LevelsCtrlLookup.getLevelsCtrl().insertLevel("Other", false, false, false,
                        false, false, false, false, false, false, "au/com/trgtd/tr/view/goals/resource/Circle.png");
                GoalCtrl goal = GoalsCtrlLookup.getGoalsCtrl().getRootGoal().insert(
                        eligible.getID(), Topic.getDefault().getID(), "Goal", null, null, null, null, null, null, null, null, null, null);
                GoalsCtrlLookup.getGoalsCtrl().getRootGoal().insert(ineligible.getID(), Topic.getDefault().getID(),
                        "Other", null, null, null, null, null, null, null, null, null, null);
                Project first = new Project(data);
                Project second = new Project(data);
                assertTrue(data.getRootProjects().add(first));
                assertTrue(data.getRootProjects().add(second));
                panel = new ProjectPanel();
                panel.initModel(first);
                JComboBox<?> choices = (JComboBox<?>) find(panel, "project.goals.choices");
                assertEquals(1, choices.getItemCount());
                choices.setSelectedIndex(0);
                ((JButton) find(panel, "project.goals.add")).doClick();
                assertEquals(1, GoalsCtrlLookup.getGoalsCtrl().getProjectGoals(first.getID()).size());
                assertEquals(0, choices.getItemCount());
                panel.initModel(second);
                assertEquals(1, choices.getItemCount());
                panel.initModel(first);
                assertEquals(0, choices.getItemCount());
                assertNotNull(findText(panel, "Goal"));
                ((JButton) find(panel, "project.goals.remove")).doClick();
                assertTrue(GoalsCtrlLookup.getGoalsCtrl().getProjectGoals(first.getID()).isEmpty());
                assertEquals(1, choices.getItemCount());
                assertTrue(GoalsCtrlLookup.getGoalsCtrl().getProjectGoals(second.getID()).isEmpty());
                ProjectGoalsPanel goalPanel = (ProjectGoalsPanel) find(panel, "project.goals.panel");
                assertFalse(goalPanel.createAndLink(goal, ineligible, "Not allowed"));
                assertTrue(goalPanel.createAndLink(goal, eligible, "New goal"));
                assertEquals("New goal", GoalsCtrlLookup.getGoalsCtrl().getProjectGoals(first.getID()).get(0).getDescr());
                assertEquals("New goal", goal.getSubgoals().get(0).getDescr());
            } finally {
                if (panel != null) {
                    panel.disposeEditor();
                }
                DataLookup.instance().setData(original);
            }
        });
    }

    private static Component find(Component component, String name) {
        if (name.equals(component.getName())) {
            return component;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                Component found = find(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JLabel findText(Component component, String text) {
        if (component instanceof JLabel label && text.equals(label.getText())) {
            return label;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JLabel found = findText(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
