/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.goals.chooser;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import org.openide.nodes.Node;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.goals.ctrl.GoalCtrl;
import tr.model.goals.ctrl.GoalsCtrlLookup;
import tr.model.goals.ctrl.LevelsCtrlLookup;
import tr.model.topic.Topic;

public class GoalChooserTest {
    @Test
    public void projectChooserShowsOnlyGoalsAtProjectEnabledLevels() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                DataLookup.instance().setData(new Data());
                GoalCtrl root = GoalsCtrlLookup.getGoalsCtrl().getRootGoal();
                var eligible = LevelsCtrlLookup.getLevelsCtrl().insertLevel("Projects", true, false, false,
                        false, false, false, false, false, false, "au/com/trgtd/tr/view/goals/resource/Circle.png");
                var ineligible = LevelsCtrlLookup.getLevelsCtrl().insertLevel("Other", false, false, false,
                        false, false, false, false, false, false, "au/com/trgtd/tr/view/goals/resource/Circle.png");
                GoalCtrl other = root.insert(ineligible.getID(), Topic.getDefault().getID(), "Other", null, null,
                        null, null, null, null, null, null, null, null);
                GoalCtrl goal = other.insert(eligible.getID(), Topic.getDefault().getID(), "A goal", null, null, null, null,
                        null, null, null, null, null, null);
                assertNotNull(goal);
                GoalChooserPanel chooser = new GoalChooserPanel(new JButton(), false);
                Node rootNode = chooser.getExplorerManager().getRootContext();
                Node[] children = rootNode.getChildren().getNodes(true);
                assertEquals(1, children.length);
                assertEquals("Other", children[0].getDisplayName());
                assertFalse(((ChooserGoalNode) children[0]).isSelectable());
                Node[] grandchildren = children[0].getChildren().getNodes(true);
                assertEquals(1, grandchildren.length);
                assertEquals("A goal", grandchildren[0].getDisplayName());
                assertTrue(((ChooserGoalNode) grandchildren[0]).isSelectable());
                assertFalse(((ChooserGoalNode) rootNode).isSelectable());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }
}
