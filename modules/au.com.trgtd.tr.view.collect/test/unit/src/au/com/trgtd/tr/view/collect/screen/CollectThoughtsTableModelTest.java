/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.view.collect.screen;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.thought.ProcessingDraft;
import tr.model.thought.Thought;

public class CollectThoughtsTableModelTest {
    @Test
    public void draftChangesDoNotRefreshTheInboxTable() {
        Data data = new Data();
        Thought thought = new Thought(data.getNextID());
        data.getThoughtManager().add(thought);
        CollectThoughtsTableModel model = new CollectThoughtsTableModel(data);
        AtomicInteger refreshes = new AtomicInteger();
        model.addTableModelListener(event -> refreshes.incrementAndGet());
        data.setChanged(false);

        thought.setProcessingDraft(new ProcessingDraft());
        assertTrue(data.hasChanged());
        assertEquals(0, refreshes.get());

        thought.setDescription("Changed");
        assertEquals(1, refreshes.get());
    }
}
