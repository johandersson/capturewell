/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view;

import au.com.trgtd.tr.view.notes.NotesEditorPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import org.openide.explorer.ExplorerManager;
import org.openide.explorer.ExplorerUtils;
import org.openide.nodes.Node;
import org.openide.util.NbBundle;
import org.openide.windows.WindowManager;
import tr.model.Item.Item;
import tr.model.Item.Notable;
import tr.model.action.Action;
import tr.model.action.ActionState;
import tr.model.action.ActionStateDelegated;
import tr.model.action.ActionStateScheduled;
import tr.model.project.Project;

/** Confirmation and Explorer action for deleting actions and projects. */
public final class ActionDeleteConfirmation {
    private ActionDeleteConfirmation() {
    }

    public static boolean confirm(List<Item> items) {
        boolean actions = items.stream().allMatch(Action.class::isInstance);
        boolean projects = items.stream().allMatch(Project.class::isInstance);
        String title = message(actions ? (items.size() == 1 ? "delete.action.title" : "delete.actions.title")
                : projects ? (items.size() == 1 ? "delete.project.title" : "delete.projects.title")
                : "delete.items.title");
        JPanel content = createContent(items);
        Object delete = message("delete.action.button");
        Object cancel = message("cancel");
        return JOptionPane.showOptionDialog(WindowManager.getDefault().getMainWindow(), content, title,
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null,
                new Object[]{delete, cancel}, cancel) == 0;
    }

    static JPanel createContent(List<Item> items) {
        boolean actions = items.stream().allMatch(Action.class::isInstance);
        boolean projects = items.stream().allMatch(Project.class::isInstance);
        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        String headingKey = actions ? (items.size() == 1 ? "delete.action.heading" : "delete.actions.heading")
                : projects ? (items.size() == 1 ? "delete.project.heading" : "delete.projects.heading")
                : "delete.items.heading";
        JLabel heading = new JLabel(message(headingKey, items.size()));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, heading.getFont().getSize2D() + 2f));
        content.add(heading, BorderLayout.NORTH);

        JPanel cards = new JPanel();
        cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
        int height = 0;
        for (Item item : items) {
            JPanel card = new JPanel(new BorderLayout(0, 8));
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEtchedBorder(), BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            JPanel summary = new JPanel(new BorderLayout(0, 5));
            JTextArea name = textArea(item.getDescription(), card);
            name.setFont(name.getFont().deriveFont(Font.BOLD));
            summary.add(name, BorderLayout.NORTH);
            String description = item instanceof Action action
                    ? describeActionDetails(action) : describeProjectDetails((Project) item);
            if (!description.isEmpty()) {
                summary.add(textArea(description, card), BorderLayout.CENTER);
            }
            card.add(summary, BorderLayout.NORTH);

            String notes = ((Notable) item).getNotes();
            if (notes != null && !notes.isBlank()) {
                JPanel notePanel = new JPanel(new BorderLayout(0, 4));
                JLabel noteLabel = new JLabel(message("delete.item.notes"));
                noteLabel.setFont(noteLabel.getFont().deriveFont(Font.BOLD));
                notePanel.add(noteLabel, BorderLayout.NORTH);
                JComponent preview = NotesEditorPanel.createPreview(notes);
                preview.setPreferredSize(new Dimension(400, 110));
                preview.getAccessibleContext().setAccessibleName(message("delete.item.notes"));
                notePanel.add(preview, BorderLayout.CENTER);
                card.add(notePanel, BorderLayout.CENTER);
                height += 140;
            }
            card.setAlignmentX(JComponent.LEFT_ALIGNMENT);
            cards.add(card);
            cards.add(Box.createVerticalStrut(8));
            height += item instanceof Action ? 125 : 80;
        }
        JScrollPane scroll = new JScrollPane(cards);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(460, Math.min(420, Math.max(100, height))));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        content.add(scroll, BorderLayout.CENTER);
        content.add(new JLabel(message(actions ? "delete.action.warning" : "delete.items.warning")), BorderLayout.SOUTH);
        return content;
    }

    private static JTextArea textArea(String text, JPanel parent) {
        JTextArea area = new JTextArea(text);
        area.setColumns(36);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBackground(parent.getBackground());
        return area;
    }

    private static String describeProjectDetails(Project project) {
        if (project.getParent() instanceof Project parent && !parent.isRoot()) {
            return message("delete.project.parent") + ": " + parent.getDescription();
        }
        return "";
    }

    private static String describeActionDetails(Action action) {
        DateFormat dates = DateFormat.getDateInstance(DateFormat.MEDIUM);
        StringBuilder text = new StringBuilder(message("delete.action.project")).append(": ");
        if (action.getParent() instanceof Project project && !project.isRoot()) {
            text.append(project.getDescription());
        } else {
            text.append(message("delete.action.single"));
        }
        text.append('\n').append(message("delete.action.context")).append(": ")
                .append(action.getContext().getName());
        String actionStatus = action.isDone() ? message("delete.action.done") : status(action.getState().getType());
        text.append('\n').append(message("LBL_Status")).append(": ").append(actionStatus);
        if (action.getDueDate() != null) {
            text.append('\n').append(message("LBL_DueDate")).append(": ")
                    .append(dates.format(action.getDueDate()));
        }
        if (action.getState() instanceof ActionStateScheduled scheduled && scheduled.getDate() != null) {
            text.append('\n').append(message("ActionStateScheduled")).append(": ")
                    .append(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(scheduled.getDate()));
        } else if (action.getState() instanceof ActionStateDelegated delegated) {
            if (!delegated.getTo().isBlank()) {
                text.append('\n').append(message("LBL_Delegate")).append(": ").append(delegated.getTo());
            }
            if (delegated.getDate() != null) {
                text.append('\n').append(message("LBL_Followup")).append(": ")
                        .append(dates.format(delegated.getDate()));
            }
        }
        if (action.getRecurrence() != null) {
            text.append('\n').append(message("delete.action.recurring"));
        }
        return text.toString();
    }

    private static String status(ActionState.Type type) {
        return message(switch (type) {
            case DOASAP -> "ActionStateDoASAP";
            case INACTIVE -> "ActionStateInactive";
            case DELEGATED -> "ActionStateDelegated";
            case SCHEDULED -> "ActionStateScheduled";
        });
    }

    private static String message(String key, Object... args) {
        return NbBundle.getMessage(ActionDeleteConfirmation.class, key, args);
    }

    static List<Item> items(Node[] nodes) {
        List<Item> items = new ArrayList<>();
        for (Node node : nodes) {
            Action action = node.getLookup().lookup(Action.class);
            Project project = node.getLookup().lookup(Project.class);
            if (action != null) {
                items.add(action);
            } else if (project != null) {
                items.add(project);
            } else {
                return List.of();
            }
        }
        return items;
    }

    public static javax.swing.Action explorerAction(ExplorerManager manager) {
        return explorerAction(manager, ActionDeleteConfirmation::confirm);
    }

    static javax.swing.Action explorerAction(ExplorerManager manager, Predicate<List<Item>> confirmation) {
        javax.swing.Action regular = ExplorerUtils.actionDelete(manager, true);
        javax.swing.Action confirmed = ExplorerUtils.actionDelete(manager, false);
        return explorerAction(manager, regular, confirmed, confirmation);
    }

    static javax.swing.Action explorerAction(ExplorerManager manager, javax.swing.Action regular,
            javax.swing.Action confirmed, Predicate<List<Item>> confirmation) {
        AbstractAction wrapper = new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (!regular.isEnabled()) {
                    return;
                }
                Node[] selected = manager.getSelectedNodes();
                List<Item> items = items(selected);
                if (items.isEmpty()) {
                    regular.actionPerformed(event);
                } else if (confirmation.test(items)) {
                    if (Arrays.equals(selected, manager.getSelectedNodes())) {
                        confirmed.actionPerformed(event);
                    } else {
                        JOptionPane.showMessageDialog(WindowManager.getDefault().getMainWindow(),
                                message("delete.item.selection.changed"), message("delete.items.title"),
                                JOptionPane.WARNING_MESSAGE);
                    }
                }
            }
        };
        wrapper.setEnabled(regular.isEnabled());
        regular.addPropertyChangeListener(event -> {
            if ("enabled".equals(event.getPropertyName())) {
                wrapper.setEnabled(regular.isEnabled());
            }
        });
        return wrapper;
    }
}
