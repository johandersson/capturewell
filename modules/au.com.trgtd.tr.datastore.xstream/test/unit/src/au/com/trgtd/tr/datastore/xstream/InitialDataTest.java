/*
 * Copyright (C) 2026 Johan Andersson
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.datastore.xstream;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import tr.model.Data;
import tr.model.DataLookup;
import static org.junit.Assert.*;

public class InitialDataTest {

    @Rule
    public final TemporaryFolder home = new TemporaryFolder();

    private final XStreamDataStore store = new XStreamDataStore();
    private final Data originalData = DataLookup.instance().lookup(Data.class);
    private final String originalPath = XStreamPrefs.getPath();
    private final String originalHome = System.getProperty("user.home");
    private final String originalWorkingDirectory = System.getProperty("user.dir");
    private final String originalOverride = System.getProperty("tr.datafile");

    @Before
    public void setUp() {
        XStreamPrefs.setPath(null);
        System.setProperty("user.home", home.getRoot().getAbsolutePath());
        System.clearProperty("tr.datafile");
    }

    @After
    public void restoreState() {
        store.setData(originalData);
        XStreamPrefs.setPath(originalPath);
        System.setProperty("user.home", originalHome);
        System.setProperty("user.dir", originalWorkingDirectory);
        if (originalOverride == null) {
            System.clearProperty("tr.datafile");
        } else {
            System.setProperty("tr.datafile", originalOverride);
        }
    }

    @Test
    public void firstRunCreatesAndReloadsStarterData() throws Exception {
        Path file = home.getRoot().toPath().resolve("Capturewell.trx");
        store.loadOrCreateInitialData();
        assertEquals(file.toString(), store.getPath());
        assertTrue(Files.size(file) > 0);
        assertFalse(store.hasChanged());
        store.loadOrCreateInitialData();
        assertTrue(store.isLoaded());
        assertEquals(11, store.getData().getContextManager().size());
        assertTrue(store.getData().getContextManager().list().stream()
                .anyMatch(context -> context.hasName("Calls")));
    }

    @Test
    public void existingDefaultFileIsOpenedWithoutReplacingIt() throws Exception {
        Path file = home.getRoot().toPath().resolve("Capturewell.trx");
        Data data = new Data();
        data.getContextManager().get(1).setDescription("Keep this");
        XStreamWrapper.instance().store(data, file.toFile());
        byte[] before = Files.readAllBytes(file);
        store.loadOrCreateInitialData();
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals("Keep this", store.getData().getContextManager().get(1).getDescription());
    }

    @Test
    public void configuredMissingFileIsNotReplaced() throws Exception {
        Path missing = home.getRoot().toPath().resolve("missing.trx");
        store.setPath(missing.toString());
        store.loadOrCreateInitialData();
        assertEquals(missing.toString(), store.getPath());
        assertFalse(store.isLoaded());
        assertFalse(Files.exists(missing));
        assertFalse(Files.exists(home.getRoot().toPath().resolve("Capturewell.trx")));
    }

    @Test
    public void creationFailureLeavesNoConfiguredPathOrLoadedData() {
        Path missingHome = home.getRoot().toPath().resolve("missing");
        System.setProperty("user.home", missingHome.toString());
        store.setData(null);
        assertThrows(Exception.class, store::loadOrCreateInitialData);
        assertEquals("", store.getPath());
        assertFalse(store.isLoaded());
    }

    @Test
    public void explicitDataFileOverrideDoesNotCreateDefault() throws Exception {
        System.setProperty("tr.datafile", home.getRoot().toPath().resolve("missing.trx").toString());
        store.loadOrCreateInitialData();
        assertFalse(store.isLoaded());
        assertFalse(Files.exists(home.getRoot().toPath().resolve("Capturewell.trx")));
    }

    @Test
    public void initialPathRemainsAbsoluteWhenLaunchedFromHome() throws Exception {
        System.setProperty("user.dir", home.getRoot().getAbsolutePath());
        store.loadOrCreateInitialData();
        assertEquals(home.getRoot().toPath().resolve("Capturewell.trx").toString(), store.getPath());
    }
}
