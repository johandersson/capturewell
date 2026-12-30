/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.calendar.ical4j.impl;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicHTML;
import org.openide.awt.StatusLineElementProvider;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

public class GoogleCalendarActionsTest {
    @Test
    public void syncProgressIsAnUnintrusiveGreenStatusElement() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Component component = new GoogleCalendarProgress().getStatusLineElement();
            assertFalse(component.isVisible());

            GoogleCalendarProgress.start();

            assertTrue(component.isVisible());
            JProgressBar bar = find(component, JProgressBar.class);
            assertNotNull(bar);
            assertTrue(bar.isIndeterminate());
            assertEquals(GoogleCalendarProgress.GREEN, bar.getForeground());

            GoogleCalendarProgress.finish();
            assertFalse(component.isVisible());
        });
    }

    @Test
    public void syncProgressIsRegisteredInTheStatusLine() {
        assertTrue(ServiceLoader.load(StatusLineElementProvider.class).stream()
                .anyMatch(provider -> provider.type() == GoogleCalendarProgress.class));
    }

    @Test
    public void selectsMultipleCalendarsOrCancels() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        var calendars = List.of(
                new GoogleCalendarClient.CalendarInfo("primary", "Same", true),
                new GoogleCalendarClient.CalendarInfo("shared", "Same", false));
        AtomicReference<List<JCheckBox>> boxes = new AtomicReference<>();
        var selected = choose(calendars, true, boxes);
        assertEquals(calendars, selected);
        assertTrue(boxes.get().get(0).getText().contains("primary"));
        assertTrue(boxes.get().get(1).getText().contains("shared"));
        assertNull(choose(calendars, false, new AtomicReference<>()));
    }

    @Test
    public void calendarNamesAreDisplayedAsPlainText() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        String name = "<html><b>Shared calendar</b></html>";
        var calendars = List.of(
                new GoogleCalendarClient.CalendarInfo("primary", "Personal", true),
                new GoogleCalendarClient.CalendarInfo("shared", name, false));
        AtomicReference<List<JCheckBox>> boxes = new AtomicReference<>();
        assertEquals(calendars, choose(calendars, true, boxes));
        JCheckBox shared = boxes.get().get(1);
        assertEquals(name, shared.getText());
        assertNull("Calendar names must not create Swing HTML renderers",
                shared.getClientProperty(BasicHTML.propertyKey));
    }

    private static List<GoogleCalendarClient.CalendarInfo> choose(
            List<GoogleCalendarClient.CalendarInfo> calendars, boolean accept,
            AtomicReference<List<JCheckBox>> found) throws Exception {
        FutureTask<List<GoogleCalendarClient.CalendarInfo>> task = new FutureTask<>(
                () -> GoogleCalendarActions.selectCalendars(calendars, null));
        SwingUtilities.invokeLater(() -> {
            Timer timer = new Timer(100, null);
            timer.addActionListener(event -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof JDialog dialog && dialog.isShowing()
                            && GoogleCalendarActions.text("GoogleCalendar.choose").equals(dialog.getTitle())) {
                        List<JCheckBox> boxes = new ArrayList<>();
                        collect(dialog, boxes);
                        found.set(boxes);
                        if (accept && boxes.size() == 2) {
                            boxes.get(1).setSelected(true);
                        }
                        JOptionPane pane = findPane(dialog);
                        pane.setValue(accept ? JOptionPane.OK_OPTION : JOptionPane.CANCEL_OPTION);
                        timer.stop();
                    }
                }
            });
            timer.start();
            task.run();
            timer.stop();
        });
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void collect(Container parent, List<JCheckBox> boxes) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JCheckBox box) {
                boxes.add(box);
            }
            if (child instanceof Container container) {
                collect(container, boxes);
            }
        }
    }

    private static JOptionPane findPane(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JOptionPane pane) {
                return pane;
            }
            if (child instanceof Container container) {
                JOptionPane pane = findPane(container);
                if (pane != null) {
                    return pane;
                }
            }
        }
        return null;
    }

    private static <T> T find(Component component, Class<T> type) {
        if (type.isInstance(component)) {
            return type.cast(component);
        }
        if (component instanceof Container parent) {
            for (Component child : parent.getComponents()) {
                T found = find(child, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
