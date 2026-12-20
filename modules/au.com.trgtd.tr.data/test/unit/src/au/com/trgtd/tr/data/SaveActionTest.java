/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.data;

import java.awt.EventQueue;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;
import org.openide.util.actions.SystemAction;
import tr.model.Data;
import tr.model.DataLookup;

public class SaveActionTest {
    private final Data original = DataLookup.instance().lookup(Data.class);

    @After
    public void restoreData() throws Exception {
        DataLookup.instance().setData(original);
        flushEvents();
    }

    @Test
    public void saveActionTracksCurrentDataAndItsChangedState() throws Exception {
        DataLookup.instance().setData(null);
        SaveAction action = SystemAction.get(SaveAction.class);
        flushEvents();
        assertFalse(action.isEnabled());

        Data first = new Data();
        first.setChanged(false);
        DataLookup.instance().setData(first);
        flushEvents();
        assertFalse(action.isEnabled());
        first.setChanged(true);
        flushEvents();
        assertTrue(action.isEnabled());
        first.setChanged(false);
        flushEvents();
        assertFalse(action.isEnabled());

        Data second = new Data();
        second.setChanged(true);
        DataLookup.instance().setData(second);
        flushEvents();
        assertTrue(action.isEnabled());
        first.setChanged(true);
        second.setChanged(false);
        flushEvents();
        assertFalse(action.isEnabled());
        DataLookup.instance().setData(null);
        flushEvents();
        assertFalse(action.isEnabled());
    }

    @Test
    public void saveActionDoesNotMissChangesWhileStartingToObserveData() throws Exception {
        DataLookup.instance().setData(null);
        SaveAction action = SystemAction.get(SaveAction.class);
        flushEvents();
        Data data = new Data() {
            @Override
            public void addObserver(au.com.trgtd.tr.util.Observer observer) {
                if (observer instanceof SaveAction) {
                    setChanged(false);
                }
                super.addObserver(observer);
            }
        };
        DataLookup.instance().setData(data);
        flushEvents();
        assertFalse(action.isEnabled());
    }

    private static void flushEvents() throws Exception {
        EventQueue.invokeAndWait(() -> {});
        EventQueue.invokeAndWait(() -> {});
    }
}
