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
package au.com.trgtd.tr.calendar.ical4j.impl;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
import tr.model.action.ActionStateScheduled;
import tr.model.project.Project;

public class ICalendarImporterTest {

    @Test
    public void importsTimedEventAsScheduledAction() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:timed@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261105T100000Z
                DTEND:20261105T113000Z
                SUMMARY:Planning session
                DESCRIPTION:Review the plan
                LOCATION:Office
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(1, result.imported());
        assertTrue(data.hasChanged());
        Action action = actions(data).get(0);
        assertEquals("Planning session", action.getDescription());
        assertTrue(action.getNotes().contains("Review the plan"));
        assertTrue(action.getNotes().contains("Location: Office"));
        ActionStateScheduled state = (ActionStateScheduled) action.getState();
        assertSame(Date.class, state.getDate().getClass());
        assertEquals(Date.from(Instant.parse("2026-11-05T10:00:00Z")), state.getDate());
        assertEquals(1, state.getDurationHours());
        assertEquals(30, state.getDurationMinutes());
    }

    @Test
    public void importsEventWithAcknowledgedAlarm() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:acknowledged@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261105T100000Z
                DTEND:20261105T113000Z
                SUMMARY:Planning session
                X-APPLE-TRAVEL-ADVISORY-BEHAVIOR;ACKNOWLEDGED=20261105T094500Z:AUTOMATIC
                ATTACH;FILENAME=agenda.pdf;FMTTYPE=application/pdf:https://example.test/agenda.pdf
                BEGIN:VALARM
                ACTION:DISPLAY
                TRIGGER:-PT15M
                DESCRIPTION:Reminder
                ACKNOWLEDGED:20261105T094500Z
                END:VALARM
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(1, result.imported());
        assertEquals(0, result.skipped());
        Action action = actions(data).get(0);
        assertEquals("Planning session", action.getDescription());
        ActionStateScheduled state = (ActionStateScheduled) action.getState();
        assertEquals(Date.from(Instant.parse("2026-11-05T10:00:00Z")), state.getDate());
        assertEquals(1, state.getDurationHours());
        assertEquals(30, state.getDurationMinutes());
    }

    @Test
    public void importsEveryDayOfMultiDayAllDayEvent() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:all-day@example.test
                DTSTAMP:20261101T120000Z
                DTSTART;VALUE=DATE:20261110
                DTEND;VALUE=DATE:20261112
                SUMMARY:Conference
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(2, result.imported());
        assertEquals(LocalDate.of(2026, 11, 10), localDate(actions(data).get(0)));
        assertEquals(LocalDate.of(2026, 11, 11), localDate(actions(data).get(1)));
        for (Action action : actions(data)) {
            ActionStateScheduled state = (ActionStateScheduled) action.getState();
            assertEquals(0, state.getDurationHours());
            assertEquals(0, state.getDurationMinutes());
        }

    }

    @Test
    public void preservesAllDayDatesWestOfUtc() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            Data data = new Data();
            importCalendar(data, """
                    BEGIN:VCALENDAR
                    VERSION:2.0
                    PRODID:-//ThinkingRock Test//EN
                    BEGIN:VEVENT
                    UID:date-west@example.test
                    DTSTAMP:20261101T120000Z
                    DTSTART;VALUE=DATE:20261110
                    DTEND;VALUE=DATE:20261111
                    SUMMARY:All day
                    END:VEVENT
                    END:VCALENDAR
                    """);
            assertEquals(LocalDate.of(2026, 11, 10), localDate(actions(data).get(0)));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void importsOnePersistentSeriesAndAvoidsDuplicatesEvenWhenDone() throws Exception {
        Data data = new Data();

        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:recurring@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261106T090000Z
                DTEND:20261106T093000Z
                RRULE:FREQ=DAILY;COUNT=3
                SUMMARY:Daily review
                END:VEVENT
                END:VCALENDAR
                """;
        ICalendarImporter.ImportResult result = importCalendar(data, ics);

        assertEquals(1, result.imported());
        assertEquals(1, importCalendar(data, ics).duplicates());
        assertEquals(1, actions(data).size());
        completeFirst(data);
        assertEquals(1, importCalendar(data, ics).duplicates());
        assertEquals(2, actions(data).size());
    }

    @Test
    public void doesNotAddLaterOccurrenceWhileEarlierOneIsUnfinished() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:unfinished@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261106T090000Z
                DTEND:20261106T093000Z
                RRULE:FREQ=DAILY;COUNT=4
                SUMMARY:Daily review
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        Date later = Date.from(Instant.parse("2026-11-08T12:00:00Z"));
        ICalendarImporter.ImportResult repeated = ICalendarImporter.importCalendar(
                data, new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)), later);
        assertEquals(0, repeated.imported());
        assertEquals(1, repeated.duplicates());
        assertEquals(1, actions(data).size());

        completeFirst(data);
        ICalendarImporter.ImportResult afterCompletion = ICalendarImporter.importCalendar(
                data, new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)), later);
        assertEquals(1, afterCompletion.duplicates());
        assertEquals(2, actions(data).size());
    }

    @Test
    public void schedulesNextOccurrenceRatherThanOldSeriesStart() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:old-series@example.test
                DTSTART:20261001T090000Z
                DTEND:20261001T100000Z
                RRULE:FREQ=WEEKLY
                SUMMARY:Weekly
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        assertEquals(Date.from(Instant.parse("2026-11-05T09:00:00Z")),
                ((ActionStateScheduled) actions(data).get(0).getState()).getDate());
    }

    @Test
    public void findsNextOccurrenceBeyondFiveYears() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:rare-series@example.test
                DTSTART:20200101T090000Z
                DTEND:20200101T100000Z
                RRULE:FREQ=YEARLY;INTERVAL=20;COUNT=3
                SUMMARY:Anniversary
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        assertEquals(Date.from(Instant.parse("2040-01-01T09:00:00Z")),
                ((ActionStateScheduled) actions(data).get(0).getState()).getDate());
    }

    @Test
    public void convertsTimeZoneAndDurationProperties() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:timezone@example.test
                DTSTAMP:20261101T120000Z
                DTSTART;TZID=Europe/Stockholm:20261105T100000
                DURATION:PT45M
                SUMMARY:Local appointment
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(1, result.imported());
        ActionStateScheduled state = (ActionStateScheduled) actions(data).get(0).getState();
        assertEquals(Date.from(Instant.parse("2026-11-05T09:00:00Z")), state.getDate());
        assertEquals(0, state.getDurationHours());
        assertEquals(45, state.getDurationMinutes());
    }

    @Test
    public void skipsDuplicatesOnRepeatedImport() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:duplicate@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261107T090000Z
                SUMMARY:One event
                END:VEVENT
                END:VCALENDAR
                """;

        assertEquals(1, importCalendar(data, ics).imported());
        ICalendarImporter.ImportResult second = importCalendar(data, ics);

        assertEquals(0, second.imported());
        assertEquals(1, second.duplicates());
        assertEquals(1, actions(data).size());
    }

    @Test
    public void doesNotDuplicateAnExistingEventWhenItsTimeChanges() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:moved@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261107T090000Z
                SUMMARY:One event
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        var result = importCalendar(data, ics.replace("20261107T090000Z", "20261108T090000Z"));
        assertEquals(0, result.imported());
        assertEquals(1, result.duplicates());
        assertEquals(1, actions(data).size());
    }

    @Test
    public void detectsImportedActionsMovedIntoProjects() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:project@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261107T090000Z
                SUMMARY:One event
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        Action action = actions(data).get(0);
        Project project = new Project(data);
        assertTrue(data.getRootProjects().add(project));
        assertTrue(data.getRootActions().remove(action));
        assertTrue(project.add(action));
        assertEquals(1, importCalendar(data, ics).duplicates());
        assertTrue(actions(data).isEmpty());
    }

    @Test
    public void doesNotDuplicateLegacyImportWhenItsTimeChanges() throws Exception {
        Data data = new Data();
        Action existing = new Action(data);
        existing.setNotes("[ThinkingRock iCalendar UID: legacy@example.test|1794042000000]");
        data.getRootActions().add(existing);
        var result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:legacy@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261108T090000Z
                SUMMARY:One event
                END:VEVENT
                END:VCALENDAR
                """);
        assertEquals(0, result.imported());
        assertEquals(1, result.duplicates());
    }

    @Test
    public void skipsCancelledAndInvalidEvents() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:cancelled@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261108T090000Z
                STATUS:CANCELLED
                SUMMARY:Cancelled
                END:VEVENT
                BEGIN:VEVENT
                UID:missing-start@example.test
                DTSTAMP:20261101T120000Z
                SUMMARY:Missing start
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(0, result.imported());
        assertEquals(2, result.skipped());
        assertTrue(actions(data).isEmpty());
    }

    @Test
    public void cancelledRecurrenceOverrideSuppressesOriginalOccurrence() throws Exception {
        Data data = new Data();

        ICalendarImporter.ImportResult result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:exceptions@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261106T090000Z
                DTEND:20261106T093000Z
                RRULE:FREQ=DAILY;COUNT=3
                SUMMARY:Daily review
                END:VEVENT
                BEGIN:VEVENT
                UID:exceptions@example.test
                DTSTAMP:20261101T120000Z
                RECURRENCE-ID:20261107T090000Z
                DTSTART:20261107T090000Z
                DTEND:20261107T093000Z
                STATUS:CANCELLED
                SUMMARY:Daily review
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(1, result.imported());
        assertEquals(0, result.skipped());
        assertEquals(1, actions(data).size());
    }

    @Test
    public void keepsMasterWhenOccurrencesAreMovedOrCancelled() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:next@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261106T090000Z
                DTEND:20261106T093000Z
                RRULE:FREQ=DAILY;COUNT=4
                SUMMARY:Daily review
                END:VEVENT
                BEGIN:VEVENT
                UID:next@example.test
                DTSTAMP:20261101T120000Z
                RECURRENCE-ID:20261106T090000Z
                DTSTART:20261106T090000Z
                STATUS:CANCELLED
                END:VEVENT
                BEGIN:VEVENT
                UID:next@example.test
                DTSTAMP:20261101T120000Z
                RECURRENCE-ID:20261107T090000Z
                DTSTART:20261107T110000Z
                DTEND:20261107T113000Z
                SUMMARY:Moved review
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        assertEquals("Moved review", actions(data).get(0).getDescription());
        assertEquals(1, importCalendar(data, ics).duplicates());
        completeFirst(data);
        LocalDate movedDay = Instant.parse("2026-11-07T11:00:00Z")
                .atZone(ZoneId.systemDefault()).toLocalDate();
        Date later = Date.from(movedDay.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
        var result = ICalendarImporter.importCalendar(data,
                new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)), later, false);
        assertEquals(1, result.duplicates());
        assertEquals(2, actions(data).size());
    }

    @Test
    public void keepsAllDaysOfTheNextRecurringMultiDayOccurrence() throws Exception {
        Data data = new Data();
        var result = importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:conference@example.test
                DTSTAMP:20261101T120000Z
                DTSTART;VALUE=DATE:20261106
                DTEND;VALUE=DATE:20261108
                RRULE:FREQ=WEEKLY;COUNT=2
                SUMMARY:Conference
                END:VEVENT
                END:VCALENDAR
                """);
        assertEquals(1, result.imported());
        assertEquals(LocalDate.of(2026, 11, 6), localDate(actions(data).get(0)));
    }

    @Test
    public void keepsAllDaysOfAMovedRecurringMultiDayEvent() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:moved-conference@example.test
                DTSTAMP:20261101T120000Z
                DTSTART;VALUE=DATE:20261106
                DTEND;VALUE=DATE:20261108
                RRULE:FREQ=WEEKLY;COUNT=2
                SUMMARY:Conference
                END:VEVENT
                BEGIN:VEVENT
                UID:moved-conference@example.test
                DTSTAMP:20261101T120000Z
                RECURRENCE-ID;VALUE=DATE:20261106
                DTSTART;VALUE=DATE:20261107
                DTEND;VALUE=DATE:20261109
                SUMMARY:Moved conference
                END:VEVENT
                END:VCALENDAR
                """;
        assertEquals(1, importCalendar(data, ics).imported());
        completeFirst(data);
        assertEquals(1, importCalendar(data, ics).duplicates());
        assertEquals(2, actions(data).size());
    }

    @Test
    public void skipsHistoryButKeepsTodayAndCanImportHistoryLater() throws Exception {
        Data data = new Data();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:historical-timed@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261104T230000
                SUMMARY:Yesterday
                END:VEVENT
                BEGIN:VEVENT
                UID:today@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261105T000000
                SUMMARY:Today at midnight
                END:VEVENT
                BEGIN:VEVENT
                UID:history-recurring@example.test
                DTSTAMP:20261101T120000Z
                DTSTART:20261104T090000
                DTEND:20261104T093000
                RRULE:FREQ=DAILY;COUNT=3
                SUMMARY:Daily review
                END:VEVENT
                BEGIN:VEVENT
                UID:history-all-day@example.test
                DTSTAMP:20261101T120000Z
                DTSTART;VALUE=DATE:20261104
                DTEND;VALUE=DATE:20261107
                SUMMARY:Conference
                END:VEVENT
                END:VCALENDAR
                """;
        Date now = Date.from(LocalDate.of(2026, 11, 5).atTime(12, 0)
                .atZone(ZoneId.systemDefault()).toInstant());

        ICalendarImporter.ImportResult result = ICalendarImporter.importCalendar(
                data, new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)), now, false);

        assertEquals(4, result.imported());
        assertEquals(2, result.skipped());
        assertEquals(0, result.duplicates());
        assertTrue(actions(data).stream().filter(action -> !action.getDescription().equals("Daily review"))
                .allMatch(action -> !localDate(action).isBefore(LocalDate.of(2026, 11, 5))));
        assertTrue(actions(data).stream().anyMatch(
                action -> action.getDescription().equals("Today at midnight")));

        ICalendarImporter.ImportResult withHistory = ICalendarImporter.importCalendar(
                data, new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)), now, true);

        assertEquals(2, withHistory.imported());
        assertEquals(4, withHistory.duplicates());
        assertEquals(0, withHistory.skipped());
        assertEquals(6, actions(data).size());
    }

    @Test
    public void skippingOnlyHistoricalEventsDoesNotChangeData() throws Exception {
        Data data = new Data();
        boolean changedBefore = data.hasChanged();
        String ics = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//ThinkingRock Test//EN
                BEGIN:VEVENT
                UID:old@example.test
                DTSTAMP:20200101T120000Z
                DTSTART;VALUE=DATE:20200101
                SUMMARY:Old event
                END:VEVENT
                END:VCALENDAR
                """;
        ICalendarImporter.ImportResult result = ICalendarImporter.importCalendar(
                data, new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)),
                Date.from(Instant.parse("2026-11-05T12:00:00Z")), false);

        assertEquals(0, result.imported());
        assertEquals(1, result.skipped());
        assertTrue(actions(data).isEmpty());
        assertEquals(changedBefore, data.hasChanged());
    }

    @Test
    public void removesUnfinishedGoogleEventsMissingFromSelectedCalendar() throws Exception {
        Data data = new Data();
        Date now = Date.from(Instant.parse("2026-11-05T12:00:00Z"));

        ICalendarImporter.GoogleImportResult first = importGoogle(data, googleEvent(
                "home@example.test", "google-event@example.test", "Google event"), Set.of("home@example.test"), now);
        assertEquals(1, first.imported().imported());
        assertEquals(0, first.removed());

        ICalendarImporter.GoogleImportResult second = importGoogle(
                data, emptyCalendar(), Set.of("home@example.test"), now);
        assertEquals(1, second.removed());
        assertTrue(actions(data).isEmpty());
    }

    @Test
    public void preservesCompletedGoogleEventsAndEventsFromUnselectedCalendars() throws Exception {
        Date now = Date.from(Instant.parse("2026-11-05T12:00:00Z"));
        Data completed = new Data();
        importGoogle(completed, googleEvent("home", "done@example.test", "Done"), Set.of("home"), now);
        actions(completed).get(0).setDone(true);
        assertEquals(0, importGoogle(completed, emptyCalendar(), Set.of("home"), now).removed());
        assertEquals(1, actions(completed).size());

        Data unselected = new Data();
        importGoogle(unselected, googleEvent("home", "other@example.test", "Home"), Set.of("home"), now);
        assertEquals(0, importGoogle(unselected, emptyCalendar(), Set.of("work"), now).removed());
        assertEquals(1, actions(unselected).size());
    }

    @Test
    public void neverRemovesOrdinaryICalendarImports() throws Exception {
        Data data = new Data();
        importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                BEGIN:VEVENT
                UID:ordinary@example.test
                DTSTART:20261106T090000Z
                DTEND:20261106T100000Z
                SUMMARY:Ordinary import
                END:VEVENT
                END:VCALENDAR
                """);

        assertEquals(0, importGoogle(data, emptyCalendar(), Set.of("home"),
                Date.from(Instant.parse("2026-11-05T12:00:00Z"))).removed());
        assertEquals(1, actions(data).size());
    }

    @Test
    public void adoptsExistingMatchingGoogleImportsBeforeReconciliation() throws Exception {
        Data data = new Data();
        Date now = Date.from(Instant.parse("2026-11-05T12:00:00Z"));
        importCalendar(data, """
                BEGIN:VCALENDAR
                VERSION:2.0
                BEGIN:VEVENT
                UID:existing@example.test
                DTSTART:20261106T090000Z
                DTEND:20261106T100000Z
                SUMMARY:Existing import
                END:VEVENT
                END:VCALENDAR
                """);

        ICalendarImporter.GoogleImportResult matched = importGoogle(data,
                googleEvent("home", "existing@example.test", "Existing import"), Set.of("home"), now);
        assertEquals(1, matched.imported().duplicates());
        assertEquals(0, matched.removed());
        assertEquals(1, importGoogle(data, emptyCalendar(), Set.of("home"), now).removed());
    }

    @Test
    public void keepsEventWhenItsGoogleCalendarOwnershipChanges() throws Exception {
        Data data = new Data();
        Date now = Date.from(Instant.parse("2026-11-05T12:00:00Z"));
        importGoogle(data, googleEvent("home", "moved@example.test", "Moved event"),
                Set.of("home"), now);

        ICalendarImporter.GoogleImportResult moved = importGoogle(data,
                googleEvent("work", "moved@example.test", "Moved event"),
                Set.of("home", "work"), now);

        assertEquals(1, moved.removed());
        assertEquals(1, moved.imported().imported());
        assertEquals(0, moved.imported().duplicates());
        assertEquals(1, actions(data).size());
    }

    private static ICalendarImporter.GoogleImportResult importGoogle(
            Data data, String ics, Set<String> selectedCalendarIds, Date now) throws Exception {
        return ICalendarImporter.importGoogleCalendar(data,
                ICalendarImporter.readCalendar(new ByteArrayInputStream(
                        ics.getBytes(StandardCharsets.UTF_8))),
                selectedCalendarIds, now);
    }

    private static String googleEvent(String calendarId, String uid, String summary) {
        return """
                BEGIN:VCALENDAR
                VERSION:2.0
                BEGIN:VEVENT
                UID:%s
                X-THINKINGROCK-GOOGLE-CALENDAR:%s
                DTSTART:20261106T090000Z
                DTEND:20261106T100000Z
                SUMMARY:%s
                END:VEVENT
                END:VCALENDAR
                """.formatted(uid, calendarId, summary);
    }

    private static String emptyCalendar() {
        return """
                BEGIN:VCALENDAR
                VERSION:2.0
                END:VCALENDAR
                """;
    }

    private static void completeFirst(Data data) {
        Data original = DataLookup.instance().lookup(Data.class);
        DataLookup.instance().setData(data);
        try {
            actions(data).get(0).setDone(true);
        } finally {
            DataLookup.instance().setData(original);
        }
    }

    private static ICalendarImporter.ImportResult importCalendar(Data data, String ics)
            throws Exception {
        return ICalendarImporter.importCalendar(
                data,
                new ByteArrayInputStream(ics.getBytes(StandardCharsets.UTF_8)),
                Date.from(Instant.parse("2026-11-05T12:00:00Z")));
    }

    private static List<Action> actions(Data data) {
        return data.getRootActions().getChildren(Action.class);
    }

    private static LocalDate localDate(Action action) {
        ActionStateScheduled state = (ActionStateScheduled) action.getState();
        return state.getDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
