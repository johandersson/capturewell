/*
 * ThinkingRock, a project management tool for Personal Computers.
 * Copyright (C) 2006 Avente Pty Ltd
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package au.com.trgtd.tr.view.process;

import au.com.trgtd.tr.view.notes.NotesEditorPanel;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.text.JTextComponent;
import javax.swing.SwingUtilities;
import static org.junit.Assert.*;
import org.junit.Test;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.thought.Thought;
import tr.model.action.Action;

public class ProcessActionTest {

    @Test
    public void unfinishedProcessingIsSavedWithoutFocusLossAndRestored() throws Exception {
        Data original = DataLookup.instance().lookup(Data.class);
        Data data = new Data();
        Thought thought = new Thought(data.getNextID());
        thought.setDescription("Original");
        data.getThoughtManager().add(thought);
        ProcessPanel[] panel = new ProcessPanel[1];
        CountDownLatch saved = new CountDownLatch(1);
        au.com.trgtd.tr.util.Observer observer = (observable, change) -> {
            if (change == Thought.Change.PROCESSING_DRAFT) {
                saved.countDown();
            }
        };
        thought.addObserver(observer);
        try {
            SwingUtilities.invokeAndWait(() -> {
                DataLookup.instance().setData(data);
                panel[0] = new ProcessPanel(node -> {});
                data.setChanged(false);
                field(panel[0], "thoughtText", JTextField.class).setText("Inbox edit");
                field(panel[0], "descrField", JTextField.class).setText("Next action");
                field(panel[0], "successText", JTextComponent.class).setText("Outcome");
                find(notes(panel[0], "notesField"), JEditorPane.class).setText("Draft notes");
                field(panel[0], "contextCombo", JComboBox.class)
                        .setSelectedItem(data.getContextManager().get(1));
                field(panel[0], "newProjectCheck", JCheckBox.class).doClick();
                field(panel[0], "newProjectField", JTextField.class).setText("New project");
            });
            assertTrue("Draft should be saved while the field retains focus", saved.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(data.hasChanged());
                assertFalse(thought.isProcessed());
                assertEquals(0, data.getRootActions().size());
                assertNotNull(thought.getProcessingDraft());
                ProcessPanel reopened = new ProcessPanel(node -> {});
                assertEquals("Inbox edit", field(reopened, "thoughtText", JTextField.class).getText());
                assertEquals("Next action", field(reopened, "descrField", JTextField.class).getText());
                assertEquals("Outcome", field(reopened, "successText", JTextComponent.class).getText());
                assertEquals("Draft notes", notes(reopened, "notesField").getText());
                assertSame(data.getContextManager().get(1),
                        field(reopened, "contextCombo", JComboBox.class).getSelectedItem());
                assertTrue(field(reopened, "newProjectCheck", JCheckBox.class).isSelected());
                assertEquals("New project", field(reopened, "newProjectField", JTextField.class).getText());
            });
        } finally {
            thought.removeObserver(observer);
            SwingUtilities.invokeAndWait(() -> DataLookup.instance().setData(original));
        }
    }

    @Test
    public void switchingItemsFlushesPendingEditsAndProcessingClearsDraft() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            Data data = new Data();
            DataLookup.instance().setData(data);
            try {
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Original");
                data.getThoughtManager().add(thought);
                ProcessPanel panel = new ProcessPanel(node -> {});
                field(panel, "descrField", JTextField.class).setText("Saved immediately");
                panel.initModel();
                assertEquals("Saved immediately", field(panel, "descrField", JTextField.class).getText());
                panel.process();
                assertTrue(thought.isProcessed());
                assertNull(thought.getProcessingDraft());
                assertEquals("Saved immediately",
                        data.getRootActions().getChildren(Action.class).get(0).getDescription());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void nonActionableChoiceAndNotesSurviveReopening() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            Data data = new Data();
            DataLookup.instance().setData(data);
            try {
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Original");
                data.getThoughtManager().add(thought);
                ProcessPanel panel = new ProcessPanel(node -> {});
                field(panel, "actionableNoRadioButton", JRadioButton.class).doClick();
                field(panel, "referenceRadioButton", JRadioButton.class).doClick();
                find(notes(panel, "notesFieldNA"), JEditorPane.class).setText("Reference notes");
                panel.initModel();
                assertTrue(field(panel, "actionableNoRadioButton", JRadioButton.class).isSelected());
                assertTrue(field(panel, "referenceRadioButton", JRadioButton.class).isSelected());
                assertEquals("Reference notes", notes(panel, "notesFieldNA").getText());
                assertFalse(thought.isProcessed());
                assertEquals(0, data.getInformationManager().size());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void refreshingProcessingChoicesDoesNotOverwriteEditedNotes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            Data data = new Data();
            DataLookup.instance().setData(data);
            try {
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Original");
                thought.setNotes("Old notes");
                data.getThoughtManager().add(thought);
                ProcessPanel panel = new ProcessPanel(node -> {});
                find(notes(panel, "notesField"), JEditorPane.class).setText("New notes");
                try {
                    var method = ProcessPanel.class.getDeclaredMethod("changedCriteria");
                    method.setAccessible(true);
                    method.invoke(panel);
                } catch (ReflectiveOperationException ex) {
                    throw new AssertionError(ex);
                }
                assertEquals("New notes", notes(panel, "notesField").getText());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void addingAnActionKeepsANewDraftWithoutAddingItTwice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            Data data = new Data();
            DataLookup.instance().setData(data);
            try {
                Thought thought = new Thought(data.getNextID());
                thought.setDescription("Original");
                data.getThoughtManager().add(thought);
                ProcessPanel panel = new ProcessPanel(node -> {});
                field(panel, "descrField", JTextField.class).setText("First action");
                panel.processAdd();
                assertEquals(1, data.getRootActions().size());
                assertFalse(thought.isProcessed());
                assertNotNull(thought.getProcessingDraft());
                ProcessPanel reopened = new ProcessPanel(node -> {});
                assertEquals("", field(reopened, "descrField", JTextField.class).getText());
                assertEquals(1, data.getRootActions().size());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    @Test
    public void bothProcessingNotesEditorsStartInEditModeForEachInboxItem() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Data original = DataLookup.instance().lookup(Data.class);
            Data data = new Data();
            DataLookup.instance().setData(data);
            try {
                Thought first = new Thought(data.getNextID());
                first.setDescription("First Inbox item");
                first.setNotes("First notes");
                data.getThoughtManager().add(first);
                Thought second = new Thought(data.getNextID());
                second.setDescription("Second Inbox item");
                second.setNotes("Second notes");
                data.getThoughtManager().add(second);
                ProcessPanel panel = new ProcessPanel(node -> {});
                NotesEditorPanel actionable = notes(panel, "notesField");
                NotesEditorPanel notActionable = notes(panel, "notesFieldNA");
                assertTrue(actionable.isEditable());
                assertTrue(notActionable.isEditable());
                assertEquals("First notes", actionable.getText());
                assertEquals("First notes", notActionable.getText());
                actionable.setHTMLMode();
                notActionable.setHTMLMode();
                first.setProcessed(true);
                panel.initModel();
                assertTrue(actionable.isEditable());
                assertTrue(notActionable.isEditable());
                assertEquals("Second notes", actionable.getText());
                assertEquals("Second notes", notActionable.getText());
            } finally {
                DataLookup.instance().setData(original);
            }
        });
    }

    private static NotesEditorPanel notes(ProcessPanel panel, String name) {
        return field(panel, name, NotesEditorPanel.class);
    }

    private static <T> T field(ProcessPanel panel, String name, Class<T> type) {
        try {
            Field field = ProcessPanel.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(panel));
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static <T extends Component> T find(Component component, Class<T> type) {
        if (type.isInstance(component)) {
            return type.cast(component);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                T result = find(child, type);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    @Test
    public void testAsynchronous() {
        ProcessAction instance = new ProcessAction();
        assertEquals(false, instance.asynchronous());
    }
}
