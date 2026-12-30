/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.notes;

import java.awt.Component;
import java.awt.Container;
import java.awt.Color;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JCheckBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.DefaultEditorKit;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Item.Notable;
import au.com.trgtd.tr.view.ui.view.NotesView;

public class NotesEditorPanelTest {
    @Test
    public void readOnlyNotesViewsShowDisabledCheckboxes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TestNotable note = new TestNotable("\u2610 Open\n\u2611 Done");
            NotesViewField field = new NotesViewField();
            field.setNotable(note);
            NotesView view = new NotesView();
            view.setNotable(note);
            for (JEditorPane preview : List.of(field, view)) {
                paint(preview);
                List<JCheckBox> boxes = new ArrayList<>();
                collectCheckboxes(preview, boxes);
                assertEquals(2, boxes.size());
                assertFalse(boxes.get(0).isSelected());
                assertTrue(boxes.get(1).isSelected());
                for (JCheckBox checkbox : boxes) {
                    assertFalse(checkbox.isEnabled());
                    assertTrue(checkbox.getAlignmentY() > 0.5f);
                    boolean selected = checkbox.isSelected();
                    checkbox.doClick(0);
                    assertEquals(selected, checkbox.isSelected());
                }
                assertEquals("\u2610 Open\n\u2611 Done", note.getNotes());
            }
        });
    }

    @Test
    public void previewCheckboxesUpdateNotesAndSupportUndoInEditMode() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TestNotable note = new TestNotable("\u2610 First\nText \u2610 literal\n\u2611 Second");
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setNotable(note);
            JEditorPane preview = find(panel, JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            assertEquals(2, boxes.size());
            assertTrue(boxes.get(0).isEnabled());
            assertTrue(boxes.get(1).isEnabled());
            boxes.get(1).doClick(0);
            assertEquals("\u2610 First\nText \u2610 literal\n\u2610 Second", note.getNotes());
            boxes.get(0).doClick(0);
            assertEquals("\u2611 First\nText \u2610 literal\n\u2610 Second", note.getNotes());
            assertFalse(panel.isEditable());
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2610 First\nText \u2610 literal\n\u2610 Second", note.getNotes());
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2611 First\nText \u2610 literal\n\u2610 Second", note.getNotes());
            panel.setHTMLMode();
            preview = find(panel, JEditorPane.class);
            paint(preview);
            boxes.clear();
            collectCheckboxes(preview, boxes);
            assertTrue(boxes.get(0).isSelected());
            assertFalse(boxes.get(1).isSelected());
            panel.setEditable(false);
            paint(preview);
            boxes.clear();
            collectCheckboxes(preview, boxes);
            assertFalse(boxes.get(0).isEnabled());
            boxes.get(0).doClick(0);
            assertEquals("\u2611 First\nText \u2610 literal\n\u2610 Second", note.getNotes());
        });
    }

    @Test
    public void previewCheckboxesUpdateUnboundDialogNotes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("\u2610 Dialog");
            JEditorPane preview = find(panel, JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            boxes.get(0).doClick(0);
            assertEquals("\u2611 Dialog", panel.getText());
            panel.setEnabled(false);
            paint(preview);
            boxes.clear();
            collectCheckboxes(preview, boxes);
            assertFalse(boxes.get(0).isEnabled());
        });
    }

    @Test
    public void checklistChangesUseDocumentOffsetsWithWindowsLineEndings() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("\u2610 First\n\u2610 Second\n\u2611 Third");
            panel.setTextMode();
            JEditorPane edit = find(panel, JEditorPane.class);
            edit.getDocument().putProperty(DefaultEditorKit.EndOfLineStringProperty, "\r\n");
            panel.setHTMLMode();
            JEditorPane preview = find(panel, JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            boxes.get(1).doClick(0);
            assertEquals("\u2610 First\r\n\u2611 Second\r\n\u2611 Third", panel.getText());
            checklistMenuItem(panel, 1).doClick(0);
            assertEquals("\u2610 First\r\n\u2610 Second\r\n\u2610 Third", panel.getText());
            panel.setTextMode();
            edit = find(panel, JEditorPane.class);
            shortcut(edit, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2610 First\r\n\u2611 Second\r\n\u2611 Third", panel.getText());
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("\u2611 First\r\n\u2611 Second\r\n\u2611 Third", panel.getText());
        });
    }

    @Test
    public void windowsLineEndingChecklistChangesPersistAcrossNoteSelection() throws Exception {
        TestNotable note = new TestNotable("\u2610 First\r\n\u2610 Second\r\n\u2611 Third");
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setNotable(note);
            panel.setTextMode();
            find(panel, JEditorPane.class).getDocument()
                    .putProperty(DefaultEditorKit.EndOfLineStringProperty, "\r\n");
            panel.setHTMLMode();
            JEditorPane preview = find(panel, JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            boxes.get(2).doClick(0);
            assertEquals("\u2610 First\r\n\u2610 Second\r\n\u2610 Third", note.getNotes());
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("\u2611 First\r\n\u2611 Second\r\n\u2611 Third", note.getNotes());
            panel.setNotable(null);
            panel.setNotable(note);
            assertEquals(note.getNotes(), panel.getText());
            paint(find(panel, JEditorPane.class));
            boxes.clear();
            collectCheckboxes(find(panel, JEditorPane.class), boxes);
            assertEquals(3, boxes.size());
            assertTrue(boxes.stream().allMatch(JCheckBox::isSelected));
        });
    }

    @Test
    public void checklistMenuUpdatesAllItemsInPreviewAndUndoRestoresThem() throws Exception {
        TestNotable note = new TestNotable("\u2610 First\n\u2611 Second\nText \u2610 literal\n\u2610 Third");
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setNotable(note);
            AbstractButton bulk = button(panel, "checklistBulk");
            assertTrue(bulk.isEnabled());
            assertTrue(bulk.getFontMetrics(bulk.getFont()).stringWidth(bulk.getText())
                    + bulk.getInsets().left + bulk.getInsets().right <= bulk.getPreferredSize().width);
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("\u2611 First\n\u2611 Second\nText \u2610 literal\n\u2611 Third", note.getNotes());
            assertEquals("Bulk changes should publish one complete note", 1, note.changes);
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("An unchanged checklist must not publish an edit", 1, note.changes);
            assertFalse(panel.isEditable());
            JEditorPane preview = find(panel, JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            assertEquals(3, boxes.size());
            assertTrue(boxes.stream().allMatch(JCheckBox::isSelected));
            panel.setTextMode();
            JEditorPane edit = find(panel, JEditorPane.class);
            shortcut(edit, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2610 First\n\u2611 Second\nText \u2610 literal\n\u2610 Third", note.getNotes());
            assertEquals("Undo should publish one complete note", 2, note.changes);
            shortcut(edit, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2611 First\n\u2611 Second\nText \u2610 literal\n\u2611 Third", note.getNotes());
            assertEquals("Redo should publish one complete note", 3, note.changes);
            edit.select(2, 5);
            checklistMenuItem(panel, 1).doClick(0);
            assertEquals("\u2610 First\n\u2610 Second\nText \u2610 literal\n\u2610 Third", note.getNotes());
            assertEquals(2, edit.getSelectionStart());
            assertEquals(5, edit.getSelectionEnd());
            shortcut(edit, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2611 First\n\u2611 Second\nText \u2610 literal\n\u2611 Third", note.getNotes());
        });
    }

    @Test
    public void checklistMenuPreservesLongNotesAndRespectsReadOnly() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            String text = "\u2610 First\n" + "x".repeat(NotesUtils.MAX_CHARACTERS) + "\n\u2610 Last";
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset(text);
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("\u2611 First\n" + "x".repeat(NotesUtils.MAX_CHARACTERS) + "\n\u2611 Last",
                    panel.getText());
            panel.setEditable(false);
            assertFalse(button(panel, "checklistBulk").isEnabled());
            checklistMenuItem(panel, 1).doClick(0);
            assertTrue(panel.getText().startsWith("\u2611 First"));
            panel.setEditable(true);
            panel.setEnabled(false);
            assertFalse(button(panel, "checklistBulk").isEnabled());
            panel.setEnabled(true);
            panel.reset("No checklist");
            checklistMenuItem(panel, 0).doClick(0);
            assertEquals("No checklist", panel.getText());
        });
    }

    private static JMenuItem checklistMenuItem(NotesEditorPanel panel, int index) {
        return (JMenuItem) button(panel, "checklistBulk").getComponentPopupMenu().getComponent(index);
    }

    @Test
    public void previewTracksChangesFromAnotherEditorAndTheSelectedNote() throws Exception {
        TestNotable first = new TestNotable("Symbols & < >\n\u2610 First");
        TestNotable second = new TestNotable("\u2611 Second");
        NotesEditorPanel[] panels = new NotesEditorPanel[2];
        SwingUtilities.invokeAndWait(() -> {
            panels[0] = new NotesEditorPanel();
            panels[1] = new NotesEditorPanel();
            panels[0].setNotable(first);
            panels[1].setNotable(first);
            JEditorPane preview = find(panels[0], JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            boxes.get(0).doClick(0);
        });
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Symbols & < >\n\u2611 First", panels[1].getText());
            panels[0].setNotable(second);
            JEditorPane preview = find(panels[0], JEditorPane.class);
            paint(preview);
            List<JCheckBox> boxes = new ArrayList<>();
            collectCheckboxes(preview, boxes);
            boxes.get(0).doClick(0);
            assertEquals("\u2610 Second", second.getNotes());
            assertEquals("Symbols & < >\n\u2611 First", first.getNotes());
        });
    }

    @Test
    public void previewChecklistLineSpacingMatchesEditMode() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            javax.swing.LookAndFeel original = UIManager.getLookAndFeel();
            Object originalFont = UIManager.getDefaults().get("TextField.font");
            try {
                for (UIManager.LookAndFeelInfo laf : UIManager.getInstalledLookAndFeels()) {
                    try {
                        UIManager.setLookAndFeel(laf.getClassName());
                    } catch (UnsupportedLookAndFeelException ex) {
                        continue;
                    } catch (ReflectiveOperationException ex) {
                        throw new AssertionError(ex);
                    }
                    for (int size : new int[]{10, 12, 16, 20, 24}) {
                        UIManager.put("TextField.font", new javax.swing.plaf.FontUIResource("Dialog", 0, size));
                        assertChecklistSpacing(laf.getName() + " font " + size,
                                "\u2610 First\n\u2611 Second\n\u2610 Third", 400);
                        assertChecklistSpacing(laf.getName() + " font " + size,
                                "\u2610 Some longer checklist text that wraps\n"
                                + "\u2611 Another item with long text that wraps\n\u2610 Third item", 160);
                        assertChecklistSpacing(laf.getName() + " font " + size,
                                "\u2610 First\n\n\u2611 Second\n\n\u2610 Third", 400);
                        assertChecklistSpacing(laf.getName() + " font " + size,
                                "\u2610 First\nA text line\n\u2611 Second\nA text line\n\u2610 Third", 400);
                    }
                }
            } finally {
                try {
                    UIManager.setLookAndFeel(original);
                    UIManager.put("TextField.font", originalFont);
                } catch (UnsupportedLookAndFeelException ex) {
                    throw new AssertionError(ex);
                }
            }
        });
    }

    private static void assertChecklistSpacing(String lookAndFeel, String text, int width) {
        NotesEditorPanel panel = new NotesEditorPanel();
        panel.reset(text);
        JEditorPane preview = find(panel, JEditorPane.class);
        List<Integer> previewPositions = checkboxPositions(preview, width);
        panel.setTextMode();
        JEditorPane edit = find(panel, JEditorPane.class);
        List<Integer> editPositions = checkboxPositions(edit, width);
        assertEquals(3, previewPositions.size());
        assertEquals(3, editPositions.size());
        for (int i = 1; i < previewPositions.size(); i++) {
            int previewGap = previewPositions.get(i) - previewPositions.get(i - 1);
            int editGap = editPositions.get(i) - editPositions.get(i - 1);
            assertTrue(lookAndFeel + " edit spacing should be visible: " + editPositions, editGap > 0);
            assertTrue(lookAndFeel + " preview spacing should be visible: " + previewPositions, previewGap > 0);
            assertEquals(lookAndFeel + " checkbox spacing at row " + i, editGap, previewGap, 1);
        }
    }

    private static List<Integer> checkboxPositions(JEditorPane pane, int width) {
        pane.setSize(width, 400);
        BufferedImage image = new BufferedImage(width, 400, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics graphics = image.getGraphics();
        try {
            pane.paint(graphics);
        } finally {
            graphics.dispose();
        }
        List<JCheckBox> boxes = new ArrayList<>();
        collectCheckboxes(pane, boxes);
        return boxes.stream()
                .map(box -> SwingUtilities.convertPoint(box.getParent(), box.getLocation(), pane).y)
                .sorted().toList();
    }

    @Test
    public void checkboxAndTextAreVisuallyAlignedInEditMode() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                NotesEditorPanel panel = new NotesEditorPanel();
                panel.reset("\u2610 Hello");
                panel.setTextMode();
                JEditorPane input = find(panel, JEditorPane.class);
                input.setBackground(Color.WHITE);
                BufferedImage textImage = paint(input);
                JCheckBox checkbox = checkbox(input, 0);
                BufferedImage iconImage = new BufferedImage(checkbox.getWidth(), checkbox.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics graphics = iconImage.getGraphics();
                try {
                    checkbox.paint(graphics);
                } finally {
                    graphics.dispose();
                }
                Point location = SwingUtilities.convertPoint(checkbox.getParent(), checkbox.getLocation(), input);
                int iconTop = iconImage.getHeight();
                int iconBottom = -1;
                for (int y = 0; y < iconImage.getHeight(); y++) {
                    for (int x = 0; x < iconImage.getWidth(); x++) {
                        if ((iconImage.getRGB(x, y) >>> 24) != 0) {
                            iconTop = Math.min(iconTop, y);
                            iconBottom = Math.max(iconBottom, y);
                        }
                    }
                }
                int textTop = textImage.getHeight();
                int textBottom = -1;
                int startX = (int) input.modelToView2D(2).getX();
                for (int y = 0; y < textImage.getHeight(); y++) {
                    for (int x = startX; x < textImage.getWidth(); x++) {
                        int rgb = textImage.getRGB(x, y);
                        if ((rgb & 0x00ffffff) < 0x00808080) {
                            textTop = Math.min(textTop, y);
                            textBottom = Math.max(textBottom, y);
                        }
                    }
                }
                assertTrue(iconBottom >= iconTop && textBottom >= textTop);
                double iconCenter = location.y + (iconTop + iconBottom) / 2.0;
                double textCenter = (textTop + textBottom) / 2.0;
                assertEquals("Checkbox and text centers", textCenter, iconCenter, 2.5);
            } catch (javax.swing.text.BadLocationException ex) {
                throw new AssertionError(ex);
            }
        });
    }

    private static BufferedImage paint(JEditorPane input) {
        input.setSize(400, 100);
        BufferedImage image = new BufferedImage(400, 100, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics graphics = image.getGraphics();
        try {
            input.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static void collectCheckboxes(Component component, List<JCheckBox> boxes) {
        if (component instanceof JCheckBox checkbox) {
            boxes.add(checkbox);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                collectCheckboxes(child, boxes);
            }
        }
    }

    @Test
    public void checklistComponentsPersistToggleAndUndoWithoutSpuriousModelChanges() throws Exception {
        NotesEditorPanel[] panel = new NotesEditorPanel[1];
        int[] changesAfterClick = new int[1];
        TestNotable note = new TestNotable("First\nSecond");
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new NotesEditorPanel();
            panel[0].setNotable(note);
            panel[0].setTextMode();
            JEditorPane input = find(panel[0], JEditorPane.class);
            input.selectAll();
            button(panel[0], "checklist").doClick(0);
            assertEquals("\u2610 First\n\u2610 Second", note.getNotes());
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            JCheckBox first = checkbox(input, 0);
            assertFalse(first.isSelected());
            assertFalse(checkbox(input, 8).isSelected());
            int changes = note.changes;
            first.doClick(0);
            assertEquals("\u2611 First\n\u2610 Second", note.getNotes());
            assertTrue(note.changes > changes);
            changesAfterClick[0] = note.changes;
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            assertTrue(checkbox(input, 0).isSelected());
            assertEquals("Rendering must not update the model", changesAfterClick[0], note.changes);
            int changes = note.changes;
            panel[0].setHTMLMode();
            assertFalse(button(panel[0], "checklist").isEnabled());
            panel[0].setTextMode();
            assertEquals(changes, note.changes);
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2610 First\n\u2610 Second", note.getNotes());
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            assertFalse(checkbox(input, 0).isSelected());
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2611 First\n\u2610 Second", note.getNotes());
            panel[0].setNotable(null);
            panel[0].setNotable(note);
            panel[0].setTextMode();
            assertTrue(checkbox(find(panel[0], JEditorPane.class), 0).isSelected());
            panel[0].setEditable(false);
            assertFalse(checkbox(find(panel[0], JEditorPane.class), 0).isEnabled());
        });
    }

    @Test
    public void checklistEditingContinuesConvertsAndRespectsLimit() throws Exception {
        NotesEditorPanel[] panel = new NotesEditorPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new NotesEditorPanel();
            panel[0].reset("\u2611 Done");
            panel[0].setTextMode();
            JEditorPane input = find(panel[0], JEditorPane.class);
            input.setCaretPosition(input.getDocument().getLength());
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals("\u2611 Done\n\u2610 ", panel[0].getText());
            input.replaceSelection("Next");
            shortcut(input, KeyEvent.VK_ENTER, 0);
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals("\u2611 Done\n\u2610 Next\n", panel[0].getText());
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            assertTrue(checkbox(input, 0).isSelected());
            assertFalse(checkbox(input, 7).isSelected());
            input.select(0, "\u2611 Done\n\u2610 Next".length());
            button(panel[0], "bullets").doClick(0);
            assertEquals("\u2022 Done\n\u2022 Next\n", panel[0].getText());
            button(panel[0], "checklist").doClick(0);
            assertEquals("\u2610 Done\n\u2610 Next\n", panel[0].getText());
            button(panel[0], "checklist").doClick(0);
            assertEquals("Done\nNext\n", panel[0].getText());
            String full = "x".repeat(NotesUtils.MAX_CHARACTERS);
            panel[0].reset(full);
            panel[0].setTextMode();
            input.select(0, 3);
            button(panel[0], "checklist").doClick(0);
            assertEquals(full, panel[0].getText());
            assertEquals("xxx", input.getSelectedText());
        });
    }

    @Test
    public void typingNearARealCheckboxDoesNotTurnTextIntoAComponent() throws Exception {
        NotesEditorPanel[] panel = new NotesEditorPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new NotesEditorPanel();
            panel[0].reset("\u2610 Item");
            panel[0].setTextMode();
            JEditorPane input = find(panel[0], JEditorPane.class);
            assertNotNull(checkbox(input, 0));
            input.setCaretPosition(1);
            input.replaceSelection("x");
            assertEquals("\u2610x Item", panel[0].getText());
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            StyledDocument doc = (StyledDocument) input.getDocument();
            for (int i = 0; i < doc.getLength(); i++) {
                assertNull(StyleConstants.getComponent(doc.getCharacterElement(i).getAttributes()));
            }
        });
    }

    @Test
    public void checklistCheckboxIsEmbeddedInTheEditorView() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("\u2610 Item");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            JCheckBox checkbox = checkbox(input, 0);
            input.setSize(400, 100);
            BufferedImage image = new BufferedImage(400, 100, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics graphics = image.getGraphics();
            try {
                input.paint(graphics);
            } finally {
                graphics.dispose();
            }
            assertTrue("Checkbox must be an actual child of the editor",
                    SwingUtilities.isDescendingFrom(checkbox, input));
        });
    }

    @Test
    public void checkboxStillTogglesAfterTextIsInsertedBeforeIt() throws Exception {
        NotesEditorPanel[] panel = new NotesEditorPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new NotesEditorPanel();
            panel[0].reset("\u2610 Item");
            panel[0].setTextMode();
            JEditorPane input = find(panel[0], JEditorPane.class);
            input.setCaretPosition(0);
            input.replaceSelection("Heading\n");
        });
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane input = find(panel[0], JEditorPane.class);
            checkbox(input, "Heading\n".length()).doClick(0);
            assertEquals("Heading\n\u2611 Item", panel[0].getText());
        });
    }

    private static JCheckBox checkbox(JEditorPane input, int offset) {
        StyledDocument document = (StyledDocument) input.getDocument();
        Component component = StyleConstants.getComponent(document.getCharacterElement(offset).getAttributes());
        assertTrue("Checklist marker must contain a real checkbox", component instanceof JCheckBox);
        return (JCheckBox) component;
    }

    private static final class TestNotable implements Notable {
        private final PropertyChangeSupport support = new PropertyChangeSupport(this);
        private String notes;
        private int changes;

        TestNotable(String notes) {
            this.notes = notes;
        }

        @Override public String getNotes() { return notes; }
        @Override public void setNotes(String notes) {
            String old = this.notes;
            this.notes = notes;
            changes++;
            support.firePropertyChange(PROP_NOTES, old, notes);
        }
        @Override public void addPropertyChangeListener(String property, PropertyChangeListener listener) {
            support.addPropertyChangeListener(property, listener);
        }
        @Override public void removePropertyChangeListener(String property, PropertyChangeListener listener) {
            support.removePropertyChangeListener(property, listener);
        }
    }

    @Test
    public void formattingButtonsWrapSelectionsAndPreviewUsesSafeFormatting() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setText("Hello world");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            StyledDocument document = (StyledDocument) input.getDocument();
            input.select(0, 5);
            button(panel, "b").doClick(0);
            assertEquals("[b]Hello[/b] world", panel.getText());
            assertTrue(NotesEditorField.isHiddenFormattingMarker(
                    document.getCharacterElement(0).getAttributes()));
            assertTrue(StyleConstants.isBold(document.getCharacterElement(3).getAttributes()));
            assertTrue(NotesEditorField.isHiddenFormattingMarker(
                    document.getCharacterElement(8).getAttributes()));
            input.setSize(400, 100);
            assertEquals(modelX(input, 0), modelX(input, 3), 0.01);
            button(panel, "i").doClick(0);
            assertEquals("[b][i]Hello[/i][/b] world", panel.getText());
            assertTrue(StyleConstants.isBold(document.getCharacterElement(6).getAttributes()));
            assertTrue(StyleConstants.isItalic(document.getCharacterElement(6).getAttributes()));
            assertCounter(panel, panel.getText().length());
            panel.setHTMLMode();
            assertFalse(button(panel, "b").isEnabled());
            assertTrue(NotesUtils.text2html(panel.getText()).contains("<b><i>Hello</i></b>"));
            panel.setTextMode();
            assertTrue(button(panel, "b").isEnabled());
            input.selectAll();
            button(panel, "u").doClick(0);
            assertTrue(panel.getText().startsWith("[u]"));
            assertTrue(panel.getText().endsWith("[/u]"));
        });
    }

    private static double modelX(JEditorPane editor, int offset) {
        try {
            return editor.modelToView2D(offset).getX();
        } catch (javax.swing.text.BadLocationException ex) {
            throw new AssertionError(ex);
        }
    }

    @Test
    public void bulletButtonTogglesSelectedLinesAndSupportsUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("First\n\nThird\nLast");
            assertFalse(button(panel, "bullets").isEnabled());
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.select(0, "First\n\nThird\n".length());
            button(panel, "bullets").doClick(0);
            assertEquals("\u2022 First\n\u2022 \n\u2022 Third\nLast", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("First\n\nThird\nLast", panel.getText());
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2022 First\n\u2022 \n\u2022 Third\nLast", panel.getText());
            input.select(0, "\u2022 First\n\u2022 \n\u2022 Third\n".length());
            button(panel, "bullets").doClick(0);
            assertEquals("First\n\nThird\nLast", panel.getText());

            panel.reset("\u2022 Existing\nOther");
            panel.setTextMode();
            input.selectAll();
            button(panel, "bullets").doClick(0);
            assertEquals("\u2022 Existing\n\u2022 Other", panel.getText());
            panel.setHTMLMode();
            assertFalse(button(panel, "bullets").isEnabled());
            assertTrue(NotesUtils.text2html(panel.getText()).contains("\u2022 Existing<br>\u2022 Other"));

            panel.reset("\u2022 \n\u2022 Second");
            panel.setTextMode();
            input.selectAll();
            button(panel, "bullets").doClick(0);
            assertEquals("\nSecond", panel.getText());
            panel.reset("");
            panel.setTextMode();
            button(panel, "bullets").doClick(0);
            assertEquals("\u2022 ", panel.getText());
            assertEquals(2, input.getCaretPosition());
        });
    }

    @Test
    public void enterContinuesBulletsAndEndsAnEmptyBullet() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("First");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.setCaretPosition(5);
            button(panel, "bullets").doClick(0);
            assertEquals("\u2022 First", panel.getText());
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals("\u2022 First\n\u2022 ", panel.getText());
            input.replaceSelection("Second");
            shortcut(input, KeyEvent.VK_ENTER, 0);
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals("\u2022 First\n\u2022 Second\n", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("\u2022 First\n\u2022 Second\n\u2022 ", panel.getText());
            panel.reset("Plain");
            panel.setTextMode();
            input.setCaretPosition(5);
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals("Plain\n", panel.getText());
        });
    }

    @Test
    public void bulletsRespectTheNotesLimitWithoutLosingSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            String full = "x".repeat(NotesUtils.MAX_CHARACTERS);
            panel.reset(full);
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.select(0, 3);
            button(panel, "bullets").doClick(0);
            assertEquals(full, panel.getText());
            assertEquals("xxx", input.getSelectedText());
            assertTrue(find(panel, JLabel.class).getText().contains("(edit rejected)"));

            panel.reset("\u2022 " + "x".repeat(NotesUtils.MAX_CHARACTERS - 2));
            panel.setTextMode();
            input.setCaretPosition(input.getDocument().getLength());
            shortcut(input, KeyEvent.VK_ENTER, 0);
            assertEquals(NotesUtils.MAX_CHARACTERS, panel.getText().length());
            assertTrue(find(panel, JLabel.class).getText().contains("(edit rejected)"));
        });
    }

    @Test
    public void typingAndPasteRespectExactLimitWithoutDiscardingTheSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setText("x".repeat(NotesUtils.MAX_CHARACTERS - 2));
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.setCaretPosition(input.getDocument().getLength());
            input.replaceSelection("yz");
            assertEquals(NotesUtils.MAX_CHARACTERS, panel.getText().length());
            assertCounter(panel, NotesUtils.MAX_CHARACTERS);
            String full = panel.getText();
            input.replaceSelection("!");
            assertEquals(full, panel.getText());
            assertTrue(find(panel, JLabel.class).getText().contains("(edit rejected)"));
            input.select(0, 1);
            input.replaceSelection("long paste");
            assertEquals("Rejected replacement must leave the selected text intact", full, panel.getText());
            input.select(0, 1);
            button(panel, "b").doClick(0);
            assertEquals("Formatting markup must also fit within the limit", full, panel.getText());
            input.selectAll();
            input.replaceSelection("Shortened");
            assertEquals("Shortened", panel.getText());
            assertCounter(panel, 9);
        });
    }

    @Test
    public void existingOversizedNotesArePreservedAndCanBeReduced() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            String legacy = "x".repeat(NotesUtils.MAX_CHARACTERS + 100);
            panel.setText(legacy);
            assertEquals(legacy, panel.getText());
            assertTrue(find(panel, JLabel.class).getText().contains("(over limit)"));
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.setCaretPosition(input.getDocument().getLength());
            input.replaceSelection("extra");
            assertEquals(legacy, panel.getText());
            input.select(0, 200);
            input.replaceSelection("");
            assertEquals(NotesUtils.MAX_CHARACTERS - 100, panel.getText().length());
            assertCounter(panel, NotesUtils.MAX_CHARACTERS - 100);
        });
    }

    @Test
    public void previewIsTheDefaultAndResetReturnsToPreview() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            assertFalse(panel.isEditable());
            panel.setText("[b]Preview[/b]");
            assertFalse(find(panel, JEditorPane.class).isEditable());
            assertFalse(button(panel, "b").isEnabled());
            JEditorPane preview = find(panel, JEditorPane.class);
            preview.dispatchEvent(new MouseEvent(preview, MouseEvent.MOUSE_CLICKED,
                    System.currentTimeMillis(), 0, 5, 5, 2, false));
            assertTrue(panel.isEditable());
            panel.reset("[i]Next[/i]");
            assertFalse(panel.isEditable());
            assertEquals("[i]Next[/i]", panel.getText());
            assertFalse(button(panel, "b").isEnabled());
        });
    }

    @Test
    public void undoAndRedoRestoreWholeReplacementsAndSurvivePreview() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("Original");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.selectAll();
            input.replaceSelection("Replacement");
            assertEquals("Replacement", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Original", panel.getText());
            assertCounter(panel, 8);
            panel.setHTMLMode();
            panel.setTextMode();
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Replacement", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.META_DOWN_MASK);
            assertEquals("Original", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.META_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
            assertEquals("Replacement", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            input.setCaretPosition(input.getDocument().getLength());
            input.replaceSelection("!");
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Original!", panel.getText());
        });
    }

    @Test
    public void loadingAnotherNoteDiscardsUndoHistory() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("First");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.setCaretPosition(input.getDocument().getLength());
            input.replaceSelection(" changed");
            panel.reset("Second");
            panel.setTextMode();
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Second", panel.getText());
        });
    }

    @Test
    public void undoRestoresFormattingAndPreviouslyOversizedNotes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.reset("Text");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.selectAll();
            button(panel, "b").doClick(0);
            assertEquals("[b]Text[/b]", panel.getText());
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Text", panel.getText());
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("[b]Text[/b]", panel.getText());

            String oversized = "x".repeat(NotesUtils.MAX_CHARACTERS + 1);
            panel.reset(oversized);
            panel.setTextMode();
            input.selectAll();
            input.replaceSelection("Short");
            shortcut(input, KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
            assertEquals(oversized, panel.getText());
            shortcut(input, KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
            assertEquals("Short", panel.getText());
        });
    }

    private static void shortcut(JEditorPane input, int key, int modifiers) {
        Object action = input.getInputMap().get(KeyStroke.getKeyStroke(key, modifiers));
        assertNotNull(action);
        assertNotNull(input.getActionMap().get(action));
        input.getActionMap().get(action).actionPerformed(
                new ActionEvent(input, ActionEvent.ACTION_PERFORMED, action.toString()));
    }

    private static void assertCounter(NotesEditorPanel panel, int count) {
        NumberFormat numbers = NumberFormat.getIntegerInstance();
        assertEquals(numbers.format(count) + " / " + numbers.format(NotesUtils.MAX_CHARACTERS) + " characters",
                find(panel, JLabel.class).getText());
    }

    private static AbstractButton button(Component parent, String command) {
        if (parent instanceof AbstractButton button && command.equals(button.getActionCommand())) {
            return button;
        }
        if (parent instanceof Container container) {
            for (Component child : container.getComponents()) {
                AbstractButton found = button(child, command);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static <T extends Component> T find(Component component, Class<T> type) {
        if (type.isInstance(component)) {
            return type.cast(component);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                T found = find(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
