/*
 * Copyright (C) 2026 ThinkingRock contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package au.com.trgtd.tr.calendar.ical4j.impl;

import com.eclipsesource.json.Json;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.component.VEvent;
import org.junit.Test;
import static org.junit.Assert.*;
import tr.model.Data;
import tr.model.DataLookup;
import tr.model.action.Action;
import tr.model.action.ActionStateScheduled;

public class GoogleCalendarClientTest {
    @Test
    public void importsPagedEventsAndOnlyNextRecurringInstance() throws Exception {
        List<String> urls = new ArrayList<>();
        var calendar = GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 11, 5), url -> {
            urls.add(url);
            if (urls.size() == 1) {
                return Json.parse("""
                    {"nextPageToken":"next+page","items":[
                      {"id":"one","iCalUID":"one@example.test","summary":"One-off",
                       "start":{"dateTime":"2026-11-06T09:00:00+01:00"},
                       "end":{"dateTime":"2026-11-06T10:00:00+01:00"}},
                      {"id":"series","iCalUID":"series@example.test","summary":"Series",
                       "start":{"dateTime":"2026-11-07T10:00:00Z"},
                       "end":{"dateTime":"2026-11-07T10:30:00Z"},
                       "recurrence":["RRULE:FREQ=WEEKLY;COUNT=2"]},
                      {"id":"series_1","recurringEventId":"series","iCalUID":"series@example.test",
                       "originalStartTime":{"dateTime":"2026-11-07T10:00:00Z"},
                       "start":{"dateTime":"2026-11-07T11:00:00Z"},
                       "end":{"dateTime":"2026-11-07T11:30:00Z"},"summary":"Moved"}
                    ]}
                    """).asObject();
            }
            return Json.parse("""
                {"items":[
                  {"id":"series_2","recurringEventId":"series","iCalUID":"series@example.test",
                   "originalStartTime":{"dateTime":"2026-11-14T10:00:00Z"},
                   "start":{"dateTime":"2026-11-14T10:00:00Z"},
                   "end":{"dateTime":"2026-11-14T10:30:00Z"},"summary":"Later"},
                  {"id":"all-day","iCalUID":"all-day@example.test","summary":"Holiday",
                   "start":{"date":"2026-11-08"},"end":{"date":"2026-11-09"}},
                  {"id":"deleted","status":"cancelled"}
                ]}
                """).asObject();
        });
        assertEquals(2, urls.size());
        assertTrue(urls.get(0).contains("singleEvents=false"));
        assertTrue(urls.get(1).contains("pageToken=next%2Bpage"));
        assertFalse(urls.get(0).contains("timeMin="));
        assertFalse(urls.get(0).contains("timeMax="));
        Data data = new Data();
        Date now = Date.from(Instant.parse("2026-11-05T12:00:00Z"));
        var first = ICalendarImporter.importSeriesCalendar(data, calendar, now, false);
        assertEquals(3, first.imported());
        assertEquals(3, ICalendarImporter.importSeriesCalendar(data, calendar, now, false).duplicates());
        List<Action> actions = data.getRootActions().getChildren(Action.class);
        Action moved = actions.stream().filter(a -> a.getDescription().equals("Moved")).findFirst().orElseThrow();
        assertEquals(Date.from(Instant.parse("2026-11-07T11:00:00Z")),
                ((ActionStateScheduled) moved.getState()).getDate());
        assertTrue(actions.stream().noneMatch(a -> a.getDescription().equals("Later")));
    }

    @Test
    public void rejectsRepeatedPageTokens() throws Exception {
        try {
            GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 11, 5),
                    url -> Json.parse("{\"items\":[],\"nextPageToken\":\"same\"}").asObject());
            fail("Expected an error for repeated page tokens");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("page token"));
        }
    }

    @Test
    public void acceptsAnEmptyCalendarWithoutAnItemsField() throws Exception {
        var calendar = GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 11, 5),
                url -> Json.parse("{\"kind\":\"calendar#events\"}").asObject());
        assertTrue(calendar.getComponents().isEmpty());
    }

    @Test
    public void convertsDateTimesWithAZoneInsteadOfAnOffset() throws Exception {
        var calendar = GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 11, 5),
                url -> Json.parse("""
                    {"items":[{"id":"local","summary":"Local time",
                    "start":{"dateTime":"2026-11-06T10:00:00","timeZone":"Europe/Stockholm"},
                    "end":{"dateTime":"2026-11-06T11:00:00","timeZone":"Europe/Stockholm"}}]}
                    """).asObject());
        Data data = new Data();
        ICalendarImporter.importCalendar(data, calendar,
                Date.from(Instant.parse("2026-11-05T12:00:00Z")), false);
        ActionStateScheduled state = (ActionStateScheduled)
                data.getRootActions().getChildren(Action.class).get(0).getState();
        assertEquals(Date.from(Instant.parse("2026-11-06T09:00:00Z")), state.getDate());
    }

    @Test
    public void rejectsEventsWithoutDatesInsteadOfPartialImport() throws Exception {
        try {
            GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 11, 5),
                    url -> Json.parse("{\"items\":[{\"id\":\"bad\"}]}").asObject());
            fail("Expected an error for missing date");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("date"));
        }
    }

    @Test
    public void listsAllCalendarPagesAndUsesDisplayNames() throws Exception {
        List<String> urls = new ArrayList<>();
        var calendars = GoogleCalendarClient.calendars(url -> {
            urls.add(url);
            return Json.parse(urls.size() == 1
                    ? "{\"nextPageToken\":\"next+page\",\"items\":[{\"id\":\"one\",\"summary\":\"Home\",\"primary\":true}]}"
                    : "{\"items\":[{\"id\":\"two\",\"summary\":\"Original\",\"summaryOverride\":\"Work\"}]}").asObject();
        });
        assertEquals(List.of(new GoogleCalendarClient.CalendarInfo("one", "Home", true),
                new GoogleCalendarClient.CalendarInfo("two", "Work", false)), calendars);
        assertTrue(urls.get(0).contains("minAccessRole=reader"));
        assertTrue(urls.get(0).contains("showHidden=true"));
        assertTrue(urls.get(1).contains("pageToken=next%2Bpage"));
    }

    @Test
    public void importsSelectedCalendarsAndAvoidsDuplicateEventsAcrossThem() throws Exception {
        List<String> urls = new ArrayList<>();
        var calendar = GoogleCalendarClient.fetch(List.of(
                new GoogleCalendarClient.CalendarInfo("a+b@example.test", "One", true),
                new GoogleCalendarClient.CalendarInfo("shared/id", "Two", false)),
                LocalDate.of(2026, 11, 5), url -> {
                    urls.add(url);
                    return Json.parse("""
                        {"items":[{"id":"one","iCalUID":"same@example.test","summary":"Shared event",
                        "start":{"dateTime":"2026-11-06T09:00:00Z"},
                        "end":{"dateTime":"2026-11-06T10:00:00Z"}}]}
                        """).asObject();
                });
        assertEquals(2, urls.size());
        assertTrue(urls.get(0).contains("/calendars/a%2Bb%40example.test/events?"));
        assertTrue(urls.get(1).contains("/calendars/shared%2Fid/events?"));
        for (Object item : calendar.getComponents(Component.VEVENT)) {
            VEvent event = (VEvent) item;
            assertNotNull(event.getProperty(GoogleCalendarClient.SOURCE_CALENDAR_PROPERTY));
        }
        Data data = new Data();
        var imported = ICalendarImporter.importCalendar(data, calendar,
                Date.from(Instant.parse("2026-11-05T12:00:00Z")), false);
        assertEquals(1, imported.imported());
        assertEquals(1, imported.duplicates());
    }

    @Test
    public void rejectsRepeatedCalendarListPages() throws Exception {
        try {
            GoogleCalendarClient.calendars(
                    url -> Json.parse("{\"items\":[],\"nextPageToken\":\"same\"}").asObject());
            fail("Expected an error for repeated page tokens");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("page token"));
        }
    }

    @Test
    public void importsGoogleRulesAndExceptionsAsNativeRecurrenceAcrossDst() throws Exception {
        var calendar = GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 3, 1),
                url -> Json.parse("""
                    {"items":[
                    {"id":"master","iCalUID":"native@test","summary":"Series",
                     "start":{"dateTime":"2026-03-27T10:00:00+01:00","timeZone":"Europe/Stockholm"},
                     "end":{"dateTime":"2026-03-27T11:00:00+01:00","timeZone":"Europe/Stockholm"},
                     "recurrence":["RRULE:FREQ=DAILY;COUNT=4"]},
                    {"id":"cancelled","recurringEventId":"master","status":"cancelled",
                     "originalStartTime":{"dateTime":"2026-03-28T10:00:00+01:00"}},
                    {"id":"moved","recurringEventId":"master","summary":"Moved",
                     "originalStartTime":{"dateTime":"2026-03-29T10:00:00+02:00"},
                     "start":{"dateTime":"2026-03-29T12:00:00+02:00"},
                     "end":{"dateTime":"2026-03-29T13:00:00+02:00"}}]}
                    """).asObject());
        Data original = DataLookup.instance().lookup(Data.class);
        Data data = new Data();
        DataLookup.instance().setData(data);
        try {
            Date now = Date.from(Instant.parse("2026-03-01T00:00:00Z"));
            assertEquals(1, ICalendarImporter.importSeriesCalendar(data, calendar, now, false).imported());
            assertEquals(1, ICalendarImporter.importSeriesCalendar(data, calendar, now, false).duplicates());
            Action first = data.getRootActions().getChildren(Action.class).get(0);
            assertNotNull(first.getRecurrence());
            first.setDone(true);
            Action next = data.getRootActions().getChildren(Action.class).get(1);
            assertNotNull(next.getRecurrence());
            assertEquals("Moved", next.getDescription());
            assertEquals(Date.from(Instant.parse("2026-03-29T10:00:00Z")),
                    ((ActionStateScheduled) next.getState()).getDate());
            next.setDone(true);
            Action last = data.getRootActions().getChildren(Action.class).get(2);
            assertEquals(Date.from(Instant.parse("2026-03-30T08:00:00Z")),
                    ((ActionStateScheduled) last.getState()).getDate());
        } finally {
            DataLookup.instance().setData(original);
        }
    }

    @Test
    public void keepsFutureExceptionsButFiltersOneOffEventsOutsideImportWindow() throws Exception {
        var calendar = GoogleCalendarClient.fetch("primary", LocalDate.of(2026, 3, 1),
                url -> Json.parse("""
                    {"items":[
                    {"id":"master","iCalUID":"future@test","summary":"Series",
                     "start":{"dateTime":"2026-03-27T10:00:00Z"},
                     "end":{"dateTime":"2026-03-27T11:00:00Z"},
                     "recurrence":["RRULE:FREQ=YEARLY;COUNT=3"]},
                    {"id":"cancelled","recurringEventId":"master","status":"cancelled",
                     "originalStartTime":{"dateTime":"2027-03-27T10:00:00Z"}},
                    {"id":"outside","summary":"Outside window",
                     "start":{"dateTime":"2028-03-27T10:00:00Z"},
                     "end":{"dateTime":"2028-03-27T11:00:00Z"}}]}
                    """).asObject());
        Data original = DataLookup.instance().lookup(Data.class);
        Data data = new Data();
        DataLookup.instance().setData(data);
        try {
            assertEquals(1, ICalendarImporter.importSeriesCalendar(data, calendar,
                    Date.from(Instant.parse("2026-03-01T00:00:00Z")), false).imported());
            data.getRootActions().getChildren(Action.class).get(0).setDone(true);
            assertEquals(2, data.getRootActions().getChildren(Action.class).size());
            Action next = data.getRootActions().getChildren(Action.class).get(1);
            assertEquals(Date.from(Instant.parse("2028-03-27T10:00:00Z")),
                    ((ActionStateScheduled) next.getState()).getDate());
        } finally {
            DataLookup.instance().setData(original);
        }
    }
}
