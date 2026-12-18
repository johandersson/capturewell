/*
 * ThinkingRock, a project management tool for Personal Computers.
 * Copyright (C) 2026 Johan Andersson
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
package au.com.trgtd.tr.datastore.xstream;

import au.com.trgtd.tr.datastore.DataStore;
import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.io.xml.StaxDriver;
import java.nio.file.Files;
import java.nio.file.Path;
import au.com.trgtd.tr.prefs.data.DataPrefs;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import tr.model.Data;
import tr.model.action.Action;
import tr.model.action.ActionStateScheduled;
import tr.model.context.Context;
import tr.model.thought.ProcessingDraft;
import tr.model.thought.Thought;
import static org.junit.Assert.*;

public class XStreamDataStoreTest {

    @Test
    public void unfinishedProcessingDraftSurvivesTrxRoundTrip() throws Exception {
        Data data = new Data();
        Thought thought = new Thought(data.getNextID());
        thought.setDescription("Inbox item");
        data.getThoughtManager().add(thought);
        ProcessingDraft draft = new ProcessingDraft();
        draft.action = new Action(data);
        draft.action.setState(new ActionStateScheduled());
        draft.recurrenceProject = new tr.model.project.Project(data);
        draft.recurrenceProject.add(draft.action);
        draft.action.setRecurrence(new tr.model.action.Recurrence(data.getNextID(), draft.action));
        draft.actionable = true;
        draft.notActionableChoice = "someday";
        draft.description = "Next action";
        draft.success = "Outcome";
        draft.notes = "Draft notes";
        draft.context = data.getContextManager().get(1);
        draft.project = data.getRootProjects();
        draft.status = "DO_ASAP";
        thought.setProcessingDraft(draft);
        Path file = Files.createTempFile("processing-draft", ".trx");
        try {
            XStreamWrapper.instance().store(data, file.toFile());
            Data restored = readStoredData(file);
            Thought loaded = restored.getThoughtManager().get(0);
            assertFalse(loaded.isProcessed());
            assertEquals("Next action", loaded.getProcessingDraft().description);
            assertEquals("Outcome", loaded.getProcessingDraft().success);
            assertEquals("Draft notes", loaded.getProcessingDraft().notes);
            assertSame(restored.getContextManager().get(1), loaded.getProcessingDraft().context);
            assertSame(restored.getRootProjects(), loaded.getProcessingDraft().project);
            assertNotNull(loaded.getProcessingDraft().action.getRecurrence());
            assertSame(loaded.getProcessingDraft().action,
                    loaded.getProcessingDraft().recurrenceProject.getChildren(Action.class).get(0));
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void formattedNotesStayCompactAndSurviveTrxRoundTrip() throws Exception {
        Data data = new Data();
        Action action = new Action(data);
        data.getRootActions().add(action);
        Path file = Files.createTempFile("formatted-notes", ".trx");
        try {
            XStreamWrapper.instance().store(data, file.toFile());
            long baseline = Files.size(file);
            String notes = "[b]" + "x".repeat(49_993) + "[/b]";
            action.setNotes(notes);
            XStreamWrapper.instance().store(data, file.toFile());
            assertTrue("Formatting must not introduce an RTF blob or substantial storage overhead",
                    Files.size(file) - baseline <= notes.length() + 1024);
            Data restored = readStoredData(file);
            assertEquals(notes, restored.getRootActions().getChildren(Action.class).get(0).getNotes());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void importedCalendarSeriesSurvivesDataFileRoundTrip() throws Exception {
        Data data = new Data();
        Action action = new Action(data);
        ActionStateScheduled scheduled = new ActionStateScheduled();
        scheduled.setDate(new java.util.Date(1793869200000L));
        String series = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nRRULE:FREQ=WEEKLY\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n";
        scheduled.setImportedCalendarSeries(series);
        action.setState(scheduled);
        data.getRootActions().add(action);
        tr.model.action.Recurrence recurrence = new tr.model.action.Recurrence(data.getNextID(), action);
        recurrence.setBasis(tr.model.action.Recurrence.Basis.DONE_DATE);
        recurrence.setImportedCalendarSeries(series);
        action.setRecurrence(recurrence);
        Path file = Files.createTempFile("calendar-series", ".trx");
        try {
            XStreamWrapper.instance().store(data, file.toFile());
            Data restored = readStoredData(file);
            ActionStateScheduled loaded = (ActionStateScheduled)
                    restored.getRootActions().getChildren(Action.class).get(0).getState();
            assertEquals(series, loaded.getImportedCalendarSeries());
            assertNotNull(loaded.getRecurrence());
            assertEquals(series, loaded.getRecurrence().getImportedCalendarSeries());
            assertEquals(tr.model.action.Recurrence.Basis.DONE_DATE, loaded.getRecurrence().getBasis());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static Data readStoredData(Path file) throws java.io.IOException {
        XStream serializer = new XStream(new StaxDriver());
        serializer.allowTypesByWildcard(new String[]{"tr.model.**"});
        serializer.alias("data", Data.class);
        serializer.alias("action", Action.class);
        serializer.alias("actionStateScheduled", ActionStateScheduled.class);
        serializer.alias("actionStateASAP", tr.model.action.ActionStateASAP.class);
        serializer.alias("actionStateDelegated", tr.model.action.ActionStateDelegated.class);
        serializer.alias("actionStateInactive", tr.model.action.ActionStateInactive.class);
        serializer.alias("topic", tr.model.topic.Topic.class);
        serializer.alias("context", tr.model.context.Context.class);
        serializer.alias("project", tr.model.project.Project.class);
        serializer.alias("projects", tr.model.project.ProjectProjects.class);
        serializer.alias("actions", tr.model.project.ProjectSingleActions.class);
        serializer.alias("info", tr.model.information.Information.class);
        serializer.alias("future", tr.model.future.Future.class);
        serializer.alias("thought", tr.model.thought.Thought.class);
        serializer.alias("list", tr.model.util.Manager.class);
        serializer.alias("criterion", tr.model.criteria.Criterion.class);
        serializer.alias("value", tr.model.criteria.Value.class);
        return (Data) serializer.fromXML(Files.readString(file));
    }

    @Test
    public void serializedExistingDataGetsMissingContextsAndTheySurviveRoundTrip() {
        DataStore store = XStreamDataStore.instance();
        Data original = store.getData();
        try {
            XStream serializer = new XStream(new StaxDriver());
            serializer.allowTypesByWildcard(new String[]{"tr.model.**"});
            Data legacy = new Data();
            for (Context context : legacy.getContextManager().list()) {
                if (context != Context.getDefault()) {
                    legacy.getContextManager().remove(context);
                }
            }
            Context calls = new Context(legacy.getNextID());
            calls.setName("@cALLs");
            calls.setDescription("Preserve my context");
            legacy.getContextManager().add(calls);
            Action call = new Action(legacy);
            call.setContext(calls);
            call.setDescription("Call supplier +46 70 123 45 67");
            legacy.getRootActions().add(call);
            store.setData((Data) serializer.fromXML(serializer.toXML(legacy)));
            Data migrated = store.getData();
            assertEquals(11, migrated.getContextManager().size());
            assertTrue(migrated.hasChanged());
            Context preserved = migrated.getContextManager().list().stream()
                    .filter(context -> context.hasName("Calls")).findFirst().orElseThrow();
            assertEquals("@cALLs", preserved.getName());
            assertEquals("Preserve my context", preserved.getDescription());
            assertSame(preserved, migrated.getRootActions().getChildren(Action.class).getFirst().getContext());

            store.setData((Data) serializer.fromXML(serializer.toXML(migrated)));
            assertEquals(11, store.getData().getContextManager().size());
            assertFalse("Persisted defaults must not be added again", store.getData().hasChanged());
        } finally {
            store.setData(original);
        }
    }

    @Test
    public void loadWithBlankPathDoesNotTryToReadCurrentDirectory() throws Exception {
        String originalPath = XStreamPrefs.getPath();
        try {
            XStreamPrefs.setPath(null);
            XStreamDataStore.instance().load();
        } finally {
            XStreamPrefs.setPath(originalPath);
        }
    }

    @Test
    public void failedWriteKeepsChangesAndRetryPersistsThem() throws Exception {
        DataStore store = XStreamDataStore.instance();
        Data originalData = store.getData();
        String originalPath = XStreamPrefs.getPath();
        String originalRecoveryPath = DataPrefs.getRecoveryPath();
        Path directory = Files.createTempDirectory("save-failure");
        Path parent = directory.resolve("missing");
        Path file = parent.resolve("data.trx");
        try {
            DataPrefs.setRecoveryPath("");
            store.setPath(file.toString());
            store.setData(new Data());
            store.setChanged(true);
            assertThrows(Exception.class, store::store);
            assertTrue("A failed write must remain dirty", store.hasChanged());

            Files.createDirectory(parent);
            store.store();
            assertFalse(store.hasChanged());
            assertTrue(Files.size(file) > 0);
            assertEquals("data", DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(file.toFile()).getDocumentElement().getTagName());
        } finally {
            store.setData(originalData);
            XStreamPrefs.setPath(originalPath);
            DataPrefs.setRecoveryPath(originalRecoveryPath);
            Files.deleteIfExists(file);
            Files.deleteIfExists(parent);
            Files.deleteIfExists(directory);
        }
    }
}
