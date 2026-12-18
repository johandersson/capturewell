/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.reference;

import au.com.trgtd.tr.view.notes.NotesEditorPanel;
import au.com.trgtd.tr.view.notes.NotesUtils;
import au.com.trgtd.tr.view.reference.dialog.ReferenceDialogPanel;
import au.com.trgtd.tr.view.reference.screen.ReferencePanel;
import java.awt.Component;
import java.awt.Container;
import java.text.NumberFormat;
import javax.swing.AbstractButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.information.Information;
import static org.junit.Assert.*;

public class ReferenceNotesEditingTest {
    @Test
    public void newReferenceNotesStartInEditModeForEachItem() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ReferenceDialogPanel dialog = new ReferenceDialogPanel();
            dialog.setNotesForCreate("");
            NotesEditorPanel notes = find(dialog, NotesEditorPanel.class);
            assertTrue(notes.isEditable());
            JEditorPane input = find(notes, JEditorPane.class);
            input.setText("New reference notes");
            assertEquals("New reference notes", dialog.getNotes());

            notes.setHTMLMode();
            dialog.setNotesForCreate("");
            assertTrue(notes.isEditable());
            assertEquals("", dialog.getNotes());
        });
    }

    @Test
    public void mainReferencePaneEditsAndFormatsNotesInlineWithTheSharedLimit() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            ReferencePanel panel = null;
            try {
                Data data = new Data();
                Information first = new Information(data.getNextID());
                first.setNotes("Reference material");
                Information second = new Information(data.getNextID());
                second.setNotes("Other reference notes");
                data.getInformationManager().add(first);
                data.getInformationManager().add(second);
                DataLookup.instance().setData(data);
                panel = new ReferencePanel();
                panel.initModel(first);
                NotesEditorPanel notes = find(panel, NotesEditorPanel.class);
                assertFalse(notes.isEditable());
                notes.setTextMode();
                JEditorPane input = find(notes, JEditorPane.class);
                assertTrue(input.isEditable());
                assertEquals(first.getNotes(), input.getText());
                data.setChanged(false);
                input.setCaretPosition(input.getDocument().getLength());
                input.replaceSelection("\nRead this");
                assertEquals("Reference material\nRead this", first.getNotes());
                assertTrue(data.hasChanged());
                input.selectAll();
                button(notes, "b").doClick(0);
                assertEquals("[b]Reference material\nRead this[/b]", first.getNotes());
                assertTrue(button(notes, "i").isEnabled());
                assertTrue(button(notes, "u").isEnabled());
                assertTrue(find(notes, JLabel.class).getText().startsWith(
                        NumberFormat.getIntegerInstance().format(first.getNotes().length()) + " / "));
                notes.setHTMLMode();
                assertFalse(find(notes, JEditorPane.class).isEditable());
                notes.setTextMode();
                input.selectAll();
                input.replaceSelection("x".repeat(NotesUtils.MAX_CHARACTERS));
                input.replaceSelection("too much");
                assertEquals(NotesUtils.MAX_CHARACTERS, first.getNotes().length());
                assertTrue(find(notes, JLabel.class).getText().contains("(edit rejected)"));
                panel.initModel(second);
                assertFalse(notes.isEditable());
                notes.setTextMode();
                assertEquals("Other reference notes", input.getText());
                assertEquals("Other reference notes", second.getNotes());
                assertEquals(NotesUtils.MAX_CHARACTERS, first.getNotes().length());
                panel.initModel(null);
                notes.setTextMode();
                assertEquals("", input.getText());
                assertFalse(input.isEnabled());
            } finally {
                if (panel != null) {
                    panel.initModel(null);
                }
                DataLookup.instance().setData(original);
            }
        });
        SwingUtilities.invokeAndWait(() -> {});
    }

    @Test
    public void referenceDialogKeepsTheSameFormattingAndLimitControlsWithoutSavingDrafts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            try {
                Data data = new Data();
                Information reference = new Information(data.getNextID());
                reference.setNotes("Original notes");
                data.getInformationManager().add(reference);
                DataLookup.instance().setData(data);
                ReferenceDialogPanel dialog = new ReferenceDialogPanel();
                dialog.setNotes(reference.getNotes());
                data.setChanged(false);
                NotesEditorPanel notes = find(dialog, NotesEditorPanel.class);
                assertFalse(notes.isEditable());
                notes.setTextMode();
                JEditorPane input = find(notes, JEditorPane.class);
                input.selectAll();
                button(notes, "u").doClick(0);
                assertEquals("[u]Original notes[/u]", dialog.getNotes());
                input.selectAll();
                input.replaceSelection("x".repeat(NotesUtils.MAX_CHARACTERS + 1));
                assertEquals("[u]Original notes[/u]", dialog.getNotes());
                assertTrue(find(notes, JLabel.class).getText().contains("(edit rejected)"));
                assertEquals("Original notes", reference.getNotes());
                assertFalse("Dialog drafts must remain local until confirmed", data.hasChanged());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static AbstractButton button(Component component, String command) {
        if (component instanceof AbstractButton button && command.equals(button.getActionCommand())) {
            return button;
        }
        if (component instanceof Container container) {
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
