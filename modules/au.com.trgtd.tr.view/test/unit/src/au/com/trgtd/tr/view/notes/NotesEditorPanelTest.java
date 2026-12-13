/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.notes;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.text.NumberFormat;
import javax.swing.AbstractButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class NotesEditorPanelTest {
    @Test
    public void formattingButtonsWrapSelectionsAndPreviewUsesSafeFormatting() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            NotesEditorPanel panel = new NotesEditorPanel();
            panel.setText("Hello world");
            panel.setTextMode();
            JEditorPane input = find(panel, JEditorPane.class);
            input.select(0, 5);
            button(panel, "b").doClick(0);
            assertEquals("[b]Hello[/b] world", panel.getText());
            button(panel, "i").doClick(0);
            assertEquals("[b][i]Hello[/i][/b] world", panel.getText());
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
