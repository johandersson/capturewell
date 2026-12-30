/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view;

import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.AbstractAction;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.Test;
import org.openide.explorer.ExplorerManager;
import org.openide.nodes.AbstractNode;
import org.openide.nodes.Children;
import org.openide.nodes.Node;
import org.openide.util.lookup.Lookups;
import tr.model.Data;
import tr.model.Item.Item;
import tr.model.action.Action;
import tr.model.project.Project;
import static org.junit.Assert.*;

public class ActionDeleteConfirmationTest {
    @Test
    public void descriptionIncludesIdentificationAndDeletionImpact() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data data = new Data();
            Project project = new Project(data);
            project.setDescription("Home project");
            Action action = new Action(data);
            action.setDescription("Review the plan <draft>");
            action.setNotes("Important notes");
            action.setDueDate(Date.from(LocalDate.of(2026, 12, 12)
                    .atStartOfDay(ZoneId.systemDefault()).toInstant()));
            project.add(action);
            StringBuilder text = new StringBuilder();
            collectText(ActionDeleteConfirmation.createContent(List.of(action)), text);
            assertTrue(text.toString().contains("Review the plan <draft>"));
            assertTrue(text.toString().contains("Home project"));
            assertTrue(text.toString().contains(action.getContext().getName()));
            assertTrue(text.toString().contains("Do ASAP"));
            assertTrue(text.toString().contains("2026"));
        });
    }

    private static void collectText(Container container, StringBuilder text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JTextArea area) {
                text.append(area.getText()).append('\n');
            } else if (component instanceof Container child) {
                collectText(child, text);
            }
        }
    }

    @Test
    public void notesAreShownOnlyForItemsWithNotesAndAreReadOnly() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data data = new Data();
            Action action = new Action(data);
            action.setDescription("Action");
            action.setNotes("Action note");
            Project project = new Project(data);
            project.setDescription("Project");
            project.setNotes("Project note");
            Action empty = new Action(data);
            empty.setNotes("  ");
            Project emptyProject = new Project(data);
            JPanel panel = ActionDeleteConfirmation.createContent(List.of(action, project, empty, emptyProject));
            List<JScrollPane> previews = new ArrayList<>();
            findPreviews(panel, previews);
            assertEquals(2, previews.size());
            JEditorPane actionPreview = (JEditorPane) previews.get(0).getViewport().getView();
            JEditorPane projectPreview = (JEditorPane) previews.get(1).getViewport().getView();
            assertTrue(documentText(actionPreview).contains("Action note"));
            assertTrue(documentText(projectPreview).contains("Project note"));
            assertFalse(actionPreview.isEditable());
            assertFalse(projectPreview.isEditable());
            actionPreview.dispatchEvent(new MouseEvent(actionPreview, MouseEvent.MOUSE_CLICKED,
                    System.currentTimeMillis(), 0, 5, 5, 2, false));
            assertSame(actionPreview, previews.get(0).getViewport().getView());

            for (Item item : List.of(action, project)) {
                JPanel single = ActionDeleteConfirmation.createContent(List.of(item));
                single.setSize(single.getPreferredSize());
                layoutTree(single);
                List<JScrollPane> singlePreview = new ArrayList<>();
                findPreviews(single, singlePreview);
                assertEquals(1, singlePreview.size());
                assertTrue(singlePreview.get(0).getWidth() >= 200);
                assertTrue(singlePreview.get(0).getHeight() >= 70);
            }
        });
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (Component component : container.getComponents()) {
            if (component instanceof Container child) {
                layoutTree(child);
            }
        }
    }

    private static String documentText(JEditorPane editor) {
        try {
            return editor.getDocument().getText(0, editor.getDocument().getLength());
        } catch (javax.swing.text.BadLocationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void findPreviews(Container container, List<JScrollPane> previews) {
        for (Component component : container.getComponents()) {
            if (component instanceof JScrollPane scroll
                    && "Notes".equals(scroll.getAccessibleContext().getAccessibleName())) {
                previews.add(scroll);
            }
            if (component instanceof Container child) {
                findPreviews(child, previews);
            }
        }
    }

    @Test
    public void reviewDeletionHonorsConfirmationForEverySelectedAction() {
        Data data = new Data();
        Action first = new Action(data);
        Action second = new Action(data);
        AtomicInteger deleted = new AtomicInteger();
        Node[] nodes = {reviewNode(first, deleted), reviewNode(second, deleted)};
        DeleteAction delete = new DeleteAction();
        delete.performAction(nodes, actions -> {
            assertEquals(List.of(first, second), actions);
            return false;
        });
        assertEquals(0, deleted.get());
        delete.performAction(nodes, actions -> true);
        assertEquals(2, deleted.get());
    }

    @Test
    public void projectAndMixedDeletionHonorsConfirmation() {
        Data data = new Data();
        Action action = new Action(data);
        Project project = new Project(data);
        AtomicInteger deleted = new AtomicInteger();
        Node actionNode = reviewNode(action, deleted);
        Node projectNode = reviewNode(project, deleted);
        DeleteAction delete = new DeleteAction();
        delete.performAction(new Node[]{projectNode}, items -> {
            assertEquals(List.of(project), items);
            return false;
        });
        delete.performAction(new Node[]{actionNode, projectNode}, items -> {
            assertEquals(List.of(action, project), items);
            return false;
        });
        assertEquals(0, deleted.get());
        delete.performAction(new Node[]{actionNode, projectNode}, items -> true);
        assertEquals(2, deleted.get());
    }

    private static Node reviewNode(Item item, AtomicInteger deleted) {
        class ReviewNode extends AbstractNode implements DeleteCookie {
            ReviewNode() {
                super(Children.LEAF, Lookups.singleton(item));
            }

            @Override
            public boolean canDelete() {
                return true;
            }

            @Override
            public void delete() {
                deleted.incrementAndGet();
            }

            @Override
            public <T extends Node.Cookie> T getCookie(Class<T> type) {
                return type == DeleteCookie.class ? type.cast(this) : super.getCookie(type);
            }
        }
        return new ReviewNode();
    }

    @Test
    public void explorerDeletesOnlyAfterConfirmation() throws Exception {
        AtomicInteger deleted = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            Data data = new Data();
            Action action = new Action(data);
            Node node = new AbstractNode(Children.LEAF, Lookups.singleton(action)) {
                @Override
                public boolean canDestroy() {
                    return true;
                }

                @Override
                public void destroy() {
                    deleted.incrementAndGet();
                }
            };
            Children.Array children = new Children.Array();
            children.add(new Node[]{node});
            ExplorerManager manager = new ExplorerManager();
            manager.setRootContext(new AbstractNode(children));
            try {
                manager.setSelectedNodes(new Node[]{node});
            } catch (java.beans.PropertyVetoException ex) {
                throw new AssertionError(ex);
            }
            ActionEvent event = new ActionEvent(manager, ActionEvent.ACTION_PERFORMED, "delete");
            javax.swing.Action cancel = ActionDeleteConfirmation.explorerAction(manager, actions -> false);
            assertTrue(cancel.isEnabled());
            cancel.actionPerformed(event);
            assertEquals(0, deleted.get());
            ActionDeleteConfirmation.explorerAction(manager, actions -> true).actionPerformed(event);
        });
        SwingUtilities.invokeAndWait(() -> assertEquals(1, deleted.get()));
    }

    @Test
    public void explorerOnlyDeletesConfirmedActionsAndRetainsOtherDeletionBehavior() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data data = new Data();
            Action first = new Action(data);
            Action second = new Action(data);
            Project project = new Project(data);
            Node firstNode = new AbstractNode(Children.LEAF, Lookups.singleton(first));
            Node secondNode = new AbstractNode(Children.LEAF, Lookups.singleton(second));
            Node projectNode = new AbstractNode(Children.LEAF, Lookups.singleton(project));
            Node other = new AbstractNode(Children.LEAF);
            Children.Array children = new Children.Array();
            children.add(new Node[]{firstNode, secondNode, projectNode, other});
            ExplorerManager manager = new ExplorerManager();
            manager.setRootContext(new AbstractNode(children));
            AtomicInteger regularCount = new AtomicInteger();
            AtomicInteger confirmedCount = new AtomicInteger();
            javax.swing.Action regular = counter(regularCount);
            javax.swing.Action confirmed = counter(confirmedCount);
            ActionEvent event = new ActionEvent(manager, ActionEvent.ACTION_PERFORMED, "delete");
            try {
                manager.setSelectedNodes(new Node[]{firstNode, secondNode});
                javax.swing.Action cancel = ActionDeleteConfirmation.explorerAction(manager, regular, confirmed, actions -> {
                    assertEquals(List.of(first, second), actions);
                    return false;
                });
                cancel.actionPerformed(event);
                assertEquals(0, confirmedCount.get());
                javax.swing.Action accept = ActionDeleteConfirmation.explorerAction(manager, regular, confirmed, actions -> true);
                accept.actionPerformed(event);
                assertEquals(1, confirmedCount.get());
                manager.setSelectedNodes(new Node[]{firstNode, projectNode});
                javax.swing.Action acceptMixed = ActionDeleteConfirmation.explorerAction(manager, regular, confirmed, items -> {
                    assertEquals(List.of(first, project), items);
                    return true;
                });
                acceptMixed.actionPerformed(event);
                assertEquals(2, confirmedCount.get());
                manager.setSelectedNodes(new Node[]{firstNode, other});
                cancel.actionPerformed(event);
                assertEquals(1, regularCount.get());
                assertEquals(2, confirmedCount.get());
                regular.setEnabled(false);
                assertFalse(cancel.isEnabled());
                regular.setEnabled(true);
                assertTrue(cancel.isEnabled());
            } catch (java.beans.PropertyVetoException ex) {
                throw new AssertionError(ex);
            }
        });
    }

    private static javax.swing.Action counter(AtomicInteger count) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                count.incrementAndGet();
            }
        };
    }
}
