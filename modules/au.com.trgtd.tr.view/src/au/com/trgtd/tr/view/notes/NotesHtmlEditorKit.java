/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.notes;

import java.awt.Component;
import java.awt.FontMetrics;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.text.Element;
import javax.swing.text.StyleConstants;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;
import javax.swing.text.html.FormView;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import org.openide.util.NbBundle;

/** Renders note checklists as Swing controls. */
public final class NotesHtmlEditorKit extends HTMLEditorKit {
    private final BiConsumer<Integer, Boolean> onToggle;
    private final BooleanSupplier canToggle;

    public NotesHtmlEditorKit() {
        this(null, () -> false);
    }

    NotesHtmlEditorKit(BiConsumer<Integer, Boolean> onToggle, BooleanSupplier canToggle) {
        this.onToggle = onToggle;
        this.canToggle = canToggle;
    }

    private final ViewFactory factory = new HTMLFactory() {
        @Override
        public View create(Element element) {
            if (element.getAttributes().getAttribute(StyleConstants.NameAttribute) == HTML.Tag.INPUT) {
                return new FormView(element) {
                    @Override
                    protected Component createComponent() {
                        Component component = super.createComponent();
                        if (component instanceof JCheckBox checkbox) {
                            checkbox.setEnabled(onToggle != null && canToggle.getAsBoolean());
                            checkbox.setOpaque(false);
                            checkbox.getAccessibleContext().setAccessibleName(
                                    NbBundle.getMessage(NotesEditorField.class, "notes.checklist.item"));
                            if (getContainer() instanceof JComponent container) {
                                alignCheckbox(checkbox, container);
                            }
                            if (onToggle != null) {
                                String name = (String) element.getAttributes().getAttribute(HTML.Attribute.NAME);
                                int offset = Integer.parseInt(name);
                                checkbox.addActionListener(event -> {
                                    if (canToggle.getAsBoolean()) {
                                        onToggle.accept(offset, checkbox.isSelected());
                                    }
                                });
                            }
                        }
                        return component;
                    }
                };
            }
            return super.create(element);
        }
    };

    @Override
    public ViewFactory getViewFactory() {
        return factory;
    }

    static void alignCheckbox(JCheckBox checkbox, JComponent text) {
        FontMetrics metrics = text.getFontMetrics(text.getFont());
        int height = checkbox.getPreferredSize().height;
        if (height > 0) {
            float alignment = (height + metrics.getAscent() - metrics.getDescent()) / (2f * height);
            checkbox.setAlignmentY(Math.max(0f, Math.min(1f, alignment)));
        }
    }
}
