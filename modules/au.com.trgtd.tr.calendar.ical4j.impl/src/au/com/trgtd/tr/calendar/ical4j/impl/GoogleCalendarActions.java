/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.calendar.ical4j.impl;

import java.awt.Component;
import java.awt.Dimension;
import java.io.IOException;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingWorker;
import org.openide.util.NbBundle;
import org.openide.windows.WindowManager;
import tr.model.Data;
import tr.model.DataLookup;

final class GoogleCalendarActions {
    private static final Logger LOG = Logger.getLogger(GoogleCalendarActions.class.getName());
    private static final AtomicBoolean BUSY = new AtomicBoolean();

    private record AvailableCalendars(String accessToken, List<GoogleCalendarClient.CalendarInfo> calendars) {
    }

    static void connect() {
        run(new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                GoogleAuthorization.connect(GoogleAuthorization.client());
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    message("GoogleCalendar.connected");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    error(ex);
                } catch (ExecutionException ex) {
                    error(ex.getCause());
                } finally {
                    BUSY.set(false);
                }
            }
        });
    }

    static void disconnect() {
        run(new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                GoogleAuthorization.disconnect(GoogleAuthorization.client());
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    message("GoogleCalendar.disconnected");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    error(ex);
                } catch (ExecutionException ex) {
                    error(ex.getCause());
                } finally {
                    BUSY.set(false);
                }
            }
        });
    }

    static void sync() {
        Data data = DataLookup.instance().lookup(Data.class);
        if (data == null) {
            message("GoogleCalendar.noData");
            return;
        }
        SwingWorker<AvailableCalendars, Void> worker = new SwingWorker<>() {
            @Override
            protected AvailableCalendars doInBackground() throws IOException {
                GoogleAuthorization.Client client = GoogleAuthorization.client();
                String token = GoogleAuthorization.accessToken(client);
                return new AvailableCalendars(token, GoogleCalendarClient.calendars(token));
            }

            @Override
            protected void done() {
                boolean importing = false;
                try {
                    AvailableCalendars available = get();
                    if (DataLookup.instance().lookup(Data.class) != data) {
                        message("GoogleCalendar.dataChanged");
                        return;
                    }
                    if (available.calendars().isEmpty()) {
                        message("GoogleCalendar.noCalendars");
                        return;
                    }
                    List<GoogleCalendarClient.CalendarInfo> selected = selectCalendars(
                            available.calendars(), WindowManager.getDefault().getMainWindow());
                    if (selected == null) {
                        return;
                    }
                    if (DataLookup.instance().lookup(Data.class) != data) {
                        message("GoogleCalendar.dataChanged");
                        return;
                    }
                    importCalendars(data, available.accessToken(), selected);
                    importing = true;
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    error(ex);
                } catch (ExecutionException ex) {
                    error(ex.getCause());
                } finally {
                    if (!importing) {
                        BUSY.set(false);
                        GoogleCalendarProgress.finish();
                    }
                }
            }
        };
        if (run(worker)) {
            GoogleCalendarProgress.start();
        }
    }

    static List<GoogleCalendarClient.CalendarInfo> selectCalendars(
            List<GoogleCalendarClient.CalendarInfo> calendars, Component parent) {
        JPanel choices = new JPanel();
        choices.setLayout(new BoxLayout(choices, BoxLayout.Y_AXIS));
        List<JCheckBox> boxes = new ArrayList<>();
        for (var calendar : calendars) {
            String name = calendar.name();
            if (calendars.stream().filter(other -> other.name().equals(calendar.name())).count() > 1) {
                name += " (" + calendar.id() + ")";
            }
            String label = calendar.primary()
                    ? MessageFormat.format(text("GoogleCalendar.primary"), name) : name;
            JCheckBox box = new JCheckBox();
            box.putClientProperty("html.disable", Boolean.TRUE);
            box.setText(label);
            box.setSelected(calendar.primary());
            boxes.add(box);
            choices.add(box);
        }
        JScrollPane scroll = new JScrollPane(choices);
        scroll.setPreferredSize(new Dimension(400, Math.min(300, Math.max(80, calendars.size() * 28))));
        while (JOptionPane.showConfirmDialog(parent,
                scroll, text("GoogleCalendar.choose"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            List<GoogleCalendarClient.CalendarInfo> selected = new ArrayList<>();
            for (int i = 0; i < boxes.size(); i++) {
                if (boxes.get(i).isSelected()) {
                    selected.add(calendars.get(i));
                }
            }
            if (!selected.isEmpty()) {
                return selected;
            }
            message("GoogleCalendar.selectAtLeastOne");
        }
        return null;
    }

    private static void importCalendars(Data data, String token,
            List<GoogleCalendarClient.CalendarInfo> selected) {
        new SwingWorker<net.fortuna.ical4j.model.Calendar, Void>() {
            @Override
            protected net.fortuna.ical4j.model.Calendar doInBackground() throws IOException {
                return GoogleCalendarClient.fetch(token, selected, LocalDate.now());
            }

            @Override
            protected void done() {
                try {
                    net.fortuna.ical4j.model.Calendar calendar = get();
                    if (DataLookup.instance().lookup(Data.class) != data) {
                        message("GoogleCalendar.dataChanged");
                        return;
                    }
                    Set<String> selectedIds = selected.stream()
                            .map(GoogleCalendarClient.CalendarInfo::id)
                            .collect(Collectors.toSet());
                    ICalendarImporter.GoogleImportResult result =
                            ICalendarImporter.importGoogleCalendar(
                                    data, calendar, selectedIds, new Date());
                    JOptionPane.showMessageDialog(WindowManager.getDefault().getMainWindow(),
                            MessageFormat.format(text("GoogleCalendar.result"),
                                    result.imported().imported(), result.removed(),
                                    result.imported().duplicates(), result.imported().skipped()),
                            text("GoogleCalendar.title"), JOptionPane.INFORMATION_MESSAGE);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    error(ex);
                } catch (ExecutionException ex) {
                    error(ex.getCause());
                } finally {
                    BUSY.set(false);
                    GoogleCalendarProgress.finish();
                }
            }
        }.execute();
    }

    private static boolean run(SwingWorker<?, ?> worker) {
        if (!BUSY.compareAndSet(false, true)) {
            message("GoogleCalendar.busy");
            return false;
        }
        worker.execute();
        return true;
    }

    private static void message(String key) {
        JOptionPane.showMessageDialog(WindowManager.getDefault().getMainWindow(),
                text(key), text("GoogleCalendar.title"), JOptionPane.INFORMATION_MESSAGE);
    }

    private static void error(Throwable ex) {
        LOG.log(Level.WARNING, "Google Calendar operation failed: {0}", ex.getMessage());
        JOptionPane.showMessageDialog(WindowManager.getDefault().getMainWindow(),
                MessageFormat.format(text("GoogleCalendar.error"), ex.getMessage()),
                text("GoogleCalendar.title"), JOptionPane.ERROR_MESSAGE);
    }

    static String text(String key) {
        return NbBundle.getMessage(GoogleCalendarActions.class, key);
    }

    private GoogleCalendarActions() {
    }
}
