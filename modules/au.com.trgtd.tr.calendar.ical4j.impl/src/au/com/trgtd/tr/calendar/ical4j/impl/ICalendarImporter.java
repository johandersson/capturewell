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

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.CalendarParserFactory;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.ComponentList;
import net.fortuna.ical4j.model.DateTime;
import net.fortuna.ical4j.model.ParameterFactoryRegistry;
import net.fortuna.ical4j.model.ParameterList;
import net.fortuna.ical4j.model.Period;
import net.fortuna.ical4j.model.PeriodList;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.PropertyFactory;
import net.fortuna.ical4j.model.PropertyFactoryRegistry;
import net.fortuna.ical4j.model.TimeZoneRegistryFactory;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.parameter.XParameter;
import net.fortuna.ical4j.model.property.DateProperty;
import net.fortuna.ical4j.model.property.Status;
import net.fortuna.ical4j.model.property.XProperty;
import net.fortuna.ical4j.util.TimeZones;
import tr.model.Data;
import tr.model.action.Action;
import tr.model.action.ActionStateScheduled;
import tr.model.action.Recurrence;
import tr.model.project.Project;

final class ICalendarImporter {

    private static final String UID_MARKER_PREFIX = "[ThinkingRock iCalendar UID: ";
    private static final String GOOGLE_MARKER_PREFIX = "[ThinkingRock Google Calendar: ";
    private static final int DEFAULT_TIMED_DURATION_MINUTES = 15;
    private static final int RECURRENCE_PAST_YEARS = 1;
    private static final int RECURRENCE_FUTURE_YEARS = 5;
    private static final int MAX_OCCURRENCES_PER_EVENT = 5000;
    private static final int MAX_ACTION_DURATION_MINUTES = 127 * 60 + 59;

    private ICalendarImporter() {
    }

    static ImportResult importFile(Data data, File file, boolean importHistoricalEvents)
            throws IOException, ParserException {
        if (file == null || !file.isFile() || !file.canRead()) {
            throw new IOException("The selected file cannot be read.");
        }
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            return importCalendar(data, input, new Date(), importHistoricalEvents);
        }
    }

    static ImportResult importCalendar(Data data, InputStream input, Date now)
            throws IOException, ParserException {
        return importCalendar(data, input, now, true);
    }

    static ImportResult importCalendar(Data data, InputStream input, Date now,
            boolean importHistoricalEvents) throws IOException, ParserException {
        return importSeriesCalendar(data, readCalendar(input), now, importHistoricalEvents);
    }

    static net.fortuna.ical4j.model.Calendar readCalendar(InputStream input)
            throws IOException, ParserException {
        PropertyFactoryRegistry properties = new PropertyFactoryRegistry();
        // RFC 9074 alarm metadata is not supported by the bundled iCal4j.
        properties.register("ACKNOWLEDGED", new PropertyFactory() {
            @Override
            public Property createProperty(String name) {
                return new XProperty(name);
            }

            @Override
            public Property createProperty(String name, ParameterList parameters, String value) {
                return new XProperty(name, parameters, value);
            }
        });
        ParameterFactoryRegistry parameters = new ParameterFactoryRegistry();
        parameters.register("ACKNOWLEDGED", XParameter::new);
        parameters.register("FILENAME", XParameter::new);
        return new CalendarBuilder(
                CalendarParserFactory.getInstance().createParser(),
                properties, parameters,
                TimeZoneRegistryFactory.getInstance().createRegistry()).build(input);
    }

    static ImportResult importSeriesCalendar(Data data,
            net.fortuna.ical4j.model.Calendar calendar, Date now, boolean importHistoricalEvents) {
        Map<String, Boolean> existing = existingImportKeys(data);
        ComponentList ordinary = new ComponentList();
        Set<String> seriesUids = new HashSet<>();
        for (Object item : calendar.getComponents(Component.VEVENT)) {
            VEvent event = (VEvent) item;
            if (event.getRecurrenceId() == null && isRecurring(event) && event.getUid() != null) {
                seriesUids.add(sanitize(event.getUid().getValue()));
            }
        }
        int imported = 0, duplicates = 0, skipped = 0;
        for (Object item : calendar.getComponents()) {
            Component component = (Component) item;
            if (!(component instanceof VEvent event)
                    || (event.getUid() == null
                    ? !isRecurring(event) || event.getRecurrenceId() != null
                    : !seriesUids.contains(sanitize(event.getUid().getValue())))) {
                ordinary.add(component);
                continue;
            }
            if (event.getRecurrenceId() != null) {
                continue;
            }
            if (!isRecurring(event) || isCancelled(event) || event.getStartDate() == null) {
                skipped++;
                continue;
            }
            String uid = event.getUid() == null
                    ? fallbackUid(event, event.getStartDate().getDate())
                    : sanitize(event.getUid().getValue());
            if (existing.keySet().stream().anyMatch(key -> key.startsWith(uid + "|"))) {
                duplicates++;
                continue;
            }
            ComponentList components = new ComponentList();
            for (Object candidate : calendar.getComponents()) {
                Component c = (Component) candidate;
                if (Component.VTIMEZONE.equals(c.getName())
                        || c == event || (event.getUid() != null && c instanceof VEvent v
                        && v.getUid() != null && uid.equals(sanitize(v.getUid().getValue())))) {
                    components.add(c);
                }
            }
            String raw = new net.fortuna.ical4j.model.Calendar(calendar.getProperties(), components).toString();
            ImportedCalendarOccurrencesProvider.validateOverrides(components);
            Date rawStart = event.getStartDate().getDate();
            Calendar range = Calendar.getInstance();
            range.setTime(now);
            clearTime(range);
            net.fortuna.ical4j.model.Calendar series =
                    new net.fortuna.ical4j.model.Calendar(calendar.getProperties(), components);
            List<tr.model.action.ImportedCalendarOccurrences.Occurrence> occurrences = List.of();
            for (int window = 0; window < 20 && occurrences.isEmpty(); window++) {
                Date from = range.getTime();
                range.add(Calendar.YEAR, RECURRENCE_FUTURE_YEARS);
                occurrences = ImportedCalendarOccurrencesProvider.expand(series, from, range.getTime());
            }
            if (occurrences.isEmpty()) {
                skipped++;
                continue;
            }
            var next = occurrences.get(0);
            Date start = next.start();
            int minutes = (int) Math.min(MAX_ACTION_DURATION_MINUTES,
                    next.allDay() ? 0 : Math.max(DEFAULT_TIMED_DURATION_MINUTES,
                            (next.end().getTime() - start.getTime()) / 60000));
            EventAction initial = createEventAction(event, rawStart, start, minutes, 0);
            Action action = createAction(data, initial);
            action.setDescription(next.description());
            action.setNotes(initial.notes().replace(UID_MARKER_PREFIX + initial.key() + "]",
                    UID_MARKER_PREFIX + uid + "|series]"));
            ((ActionStateScheduled) action.getState()).setImportedCalendarSeries(raw);
            if (data.getRootActions().add(action)) {
                Recurrence recurrence = new Recurrence(data.getNextID(), action);
                recurrence.setBasis(Recurrence.Basis.DONE_DATE);
                recurrence.setImportedCalendarSeries(raw);
                action.setRecurrence(recurrence);
                imported++;
                existing.put(uid + "|series", false);
            } else {
                skipped++;
            }
        }
        ImportResult rest = importCalendar(data,
                new net.fortuna.ical4j.model.Calendar(calendar.getProperties(), ordinary),
                now, importHistoricalEvents);
        return new ImportResult(imported + rest.imported(), duplicates + rest.duplicates(),
                skipped + rest.skipped());
    }

    static GoogleImportResult importGoogleCalendar(Data data,
            net.fortuna.ical4j.model.Calendar calendar, Set<String> selectedCalendarIds,
            Date now) {
        Set<GoogleOrigin> present = googleOrigins(calendar);
        tagExistingGoogleActions(data, present);
        ImportResult imported = importSeriesCalendar(data, calendar, now, false);
        int removed = removeMissingGoogleActions(data, selectedCalendarIds, present);
        if (removed > 0) {
            ImportResult repaired = importSeriesCalendar(data, calendar, now, false);
            imported = new ImportResult(
                    imported.imported() + repaired.imported(),
                    Math.max(0, imported.duplicates() - repaired.imported()),
                    imported.skipped());
        }
        return new GoogleImportResult(imported, removed);
    }

    static ImportResult importCalendar(Data data, net.fortuna.ical4j.model.Calendar calendar,
            Date now, boolean importHistoricalEvents) {
        Map<String, Boolean> importedActions = existingImportKeys(data);
        Set<String> completedKeys = new HashSet<>();
        importedActions.forEach((key, done) -> {
            if (done) {
                completedKeys.add(key);
            }
        });
        List<EventAction> actions = parse(calendar, now, completedKeys);
        Set<String> importedKeys = new HashSet<>(importedActions.keySet());
        Set<String> legacyUids = new HashSet<>();
        for (String key : importedKeys) {
            int separator = key.lastIndexOf('|');
            if (separator > 0 && key.substring(separator + 1).matches("-?[0-9]+")) {
                legacyUids.add(key.substring(0, separator));
            }
        }
        int imported = 0;
        int duplicates = 0;
        int skipped = 0;
        Calendar today = Calendar.getInstance();
        today.setTime(now);
        clearTime(today);

        for (EventAction eventAction : actions) {
            if (eventAction.skipped()
                    || (!importHistoricalEvents && eventAction.start().before(today.getTime()))) {
                skipped++;
            } else if ((eventAction.single() && legacyUids.contains(eventAction.uid()))
                    || (!eventAction.single() && importedActions.containsKey(eventAction.legacyKey()))
                    || (!eventAction.single() && hasOtherUnfinishedOccurrence(eventAction, importedActions))
                    || !importedKeys.add(eventAction.key())) {
                duplicates++;
            } else {
                Action action = createAction(data, eventAction);
                if (data.getRootActions().add(action)) {
                    imported++;
                } else {
                    skipped++;
                }
            }
        }
        return new ImportResult(imported, duplicates, skipped);
    }

    private static boolean hasOtherUnfinishedOccurrence(
            EventAction eventAction, Map<String, Boolean> importedActions) {
        String prefix = eventAction.uid() + "|";
        for (Map.Entry<String, Boolean> entry : importedActions.entrySet()) {
            if (entry.getValue() || !entry.getKey().startsWith(prefix)) {
                continue;
            }
            String suffix = entry.getKey().substring(prefix.length());
            int segment = suffix.indexOf('|');
            String occurrence = segment < 0 ? suffix : suffix.substring(0, segment);
            if (occurrence.matches("-?[0-9]+")
                    && !entry.getKey().startsWith(eventAction.occurrenceKey() + "|")
                    && !entry.getKey().equals(eventAction.occurrenceKey())) {
                return true;
            }
        }
        return false;
    }

    private static List<EventAction> parse(
            net.fortuna.ical4j.model.Calendar calendar, Date now, Set<String> completedKeys) {
        List<EventAction> actions = new ArrayList<>();
        ComponentList components = calendar.getComponents(Component.VEVENT);
        Set<String> overriddenOccurrences = overriddenOccurrences(components);
        Set<String> recurringUids = new HashSet<>();
        for (Object component : components) {
            VEvent event = (VEvent) component;
            if ((isRecurring(event) || event.getRecurrenceId() != null) && event.getUid() != null) {
                recurringUids.add(sanitize(event.getUid().getValue()));
            }
        }
        for (Object component : components) {
            VEvent event = (VEvent) component;
            if (isCancelled(event) || event.getStartDate() == null) {
                actions.add(EventAction.skip());
                continue;
            }
            addEventActions(actions, event, now, overriddenOccurrences);
        }
        Calendar today = Calendar.getInstance();
        today.setTime(now);
        clearTime(today);
        Map<String, EventAction> next = new HashMap<>();
        for (EventAction action : actions) {
            if (!action.skipped() && recurringUids.contains(action.uid())
                    && !action.start().before(today.getTime())
                    && !completedKeys.contains(action.key())
                    && !completedKeys.contains(action.legacyKey())) {
                EventAction current = next.get(action.uid());
                if (current == null || action.start().before(current.start())) {
                    next.put(action.uid(), action);
                }
            }
        }
        List<EventAction> selected = new ArrayList<>();
        for (EventAction action : actions) {
            if (action.skipped() || !recurringUids.contains(action.uid())) {
                selected.add(action);
            } else {
                EventAction first = next.get(action.uid());
                if (first != null && action.occurrenceKey().equals(first.occurrenceKey())) {
                    selected.add(action);
                }
            }
        }
        return selected;
    }

    private static void addEventActions(
            List<EventAction> actions,
            VEvent event,
            Date now,
            Set<String> overriddenOccurrences) {
        boolean allDay = !(event.getStartDate().getDate() instanceof DateTime);
        List<Period> periods = getPeriods(event, now);
        int count = 0;
        for (Period period : periods) {
            if (event.getRecurrenceId() == null
                    && overriddenOccurrences.contains(occurrenceKey(event, period.getStart()))) {
                continue;
            }
            if (++count > MAX_OCCURRENCES_PER_EVENT) {
                actions.add(EventAction.skip());
                break;
            }
            if (allDay) {
                addAllDayActions(actions, event, period);
            } else {
                addTimedAction(actions, event, period);
            }
        }
    }

    private static List<Period> getPeriods(VEvent event, Date now) {
        List<Period> periods = new ArrayList<>();
        if (isRecurring(event)) {
            Calendar start = Calendar.getInstance();
            start.setTime(now);
            start.add(Calendar.YEAR, -RECURRENCE_PAST_YEARS);
            Calendar end = Calendar.getInstance();
            end.setTime(now);
            end.add(Calendar.YEAR, RECURRENCE_FUTURE_YEARS);
            PeriodList consumed = event.getConsumedTime(
                    new DateTime(start.getTime()), new DateTime(end.getTime()), true);
            for (Object item : consumed) {
                periods.add((Period) item);
            }
        } else {
            Date start = event.getStartDate().getDate();
            Date end = getEnd(event, start);
            periods.add(new Period(new DateTime(start), new DateTime(end)));
        }
        return periods;
    }

    private static Date getEnd(VEvent event, Date start) {
        DateProperty end = event.getEndDate(true);
        if (end != null && end.getDate() != null) {
            return end.getDate();
        }
        return new Date(start.getTime());
    }

    private static void addAllDayActions(
            List<EventAction> actions, VEvent event, Period period) {
        Calendar day = Calendar.getInstance(TimeZones.getDateTimeZone());
        day.setTime(period.getStart());
        clearTime(day);
        Calendar end = Calendar.getInstance(TimeZones.getDateTimeZone());
        end.setTime(period.getEnd());
        clearTime(end);
        if (!end.after(day)) {
            end.add(Calendar.DAY_OF_MONTH, 1);
        }
        int segment = 0;
        while (day.before(end)) {
            Calendar localDay = Calendar.getInstance();
            localDay.clear();
            localDay.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
            Date date = localDay.getTime();
            actions.add(createEventAction(event, period.getStart(), date, 0, segment++));
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private static void addTimedAction(
            List<EventAction> actions, VEvent event, Period period) {
        long durationMillis = period.getEnd().getTime() - period.getStart().getTime();
        long durationMinutes = Math.max(
                DEFAULT_TIMED_DURATION_MINUTES, durationMillis / 60000L);
        Date start = period.getStart();
        int segment = 0;
        while (durationMinutes > 0) {
            int actionDuration = (int) Math.min(
                    durationMinutes, MAX_ACTION_DURATION_MINUTES);
            actions.add(createEventAction(event, period.getStart(), start, actionDuration, segment++));
            durationMinutes -= actionDuration;
            start = new Date(start.getTime() + actionDuration * 60000L);
        }
    }

    private static EventAction createEventAction(
            VEvent event, Date occurrenceStart, Date start, int durationMinutes, int segment) {
        String uid = event.getUid() == null
                ? fallbackUid(event, start)
                : sanitize(event.getUid().getValue());
        Date identityDate = event.getRecurrenceId() == null
                ? occurrenceStart
                : event.getRecurrenceId().getDate();
        String occurrenceKey = uid + "|" + identityDate.getTime();
        boolean single = !isRecurring(event) && event.getRecurrenceId() == null;
        String key = single ? uid + "|single|" + segment
                : occurrenceKey + (segment == 0 ? "" : "|" + segment);
        Date legacyStart = start;
        if (!(event.getStartDate().getDate() instanceof DateTime)) {
            Calendar legacyDay = Calendar.getInstance();
            legacyDay.setTime(occurrenceStart);
            clearTime(legacyDay);
            legacyDay.add(Calendar.DAY_OF_MONTH, segment);
            legacyStart = legacyDay.getTime();
        }
        String legacyKey = uid + "|" + (event.getRecurrenceId() == null
                ? legacyStart.getTime() : event.getRecurrenceId().getDate().getTime());
        if (event.getRecurrenceId() != null && segment > 0) {
            legacyKey = key;
        }
        String description = event.getSummary() == null
                ? "Imported calendar event"
                : event.getSummary().getValue().trim();
        if (description.isEmpty()) {
            description = "Imported calendar event";
        }

        StringBuilder notes = new StringBuilder();
        if (event.getDescription() != null) {
            appendNote(notes, event.getDescription().getValue());
        }
        if (event.getLocation() != null && !event.getLocation().getValue().trim().isEmpty()) {
            appendNote(notes, "Location: " + event.getLocation().getValue().trim());
        }
        appendNote(notes, UID_MARKER_PREFIX + key + "]");
        GoogleOrigin origin = googleOrigin(event);
        if (origin != null) {
            appendNote(notes, googleMarker(origin));
        }
        return new EventAction(
                key,
                legacyKey,
                uid,
                occurrenceKey,
                single,
                description,
                notes.toString(),
                new Date(start.getTime()),
                durationMinutes,
                false);
    }

    private static String fallbackUid(VEvent event, Date start) {
        String summary = event.getSummary() == null ? "" : event.getSummary().getValue();
        String seed = summary + "|" + start.getTime() + "|" + event.toString();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(seed.getBytes(StandardCharsets.UTF_8));
            return UUID.nameUUIDFromBytes(digest).toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static void appendNote(StringBuilder notes, String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        if (notes.length() > 0) {
            notes.append("\n\n");
        }
        notes.append(value.trim());
    }

    private static boolean isRecurring(VEvent event) {
        return event.getProperty(Property.RRULE) != null
                || event.getProperty(Property.RDATE) != null;
    }

    private static boolean isCancelled(VEvent event) {
        return event.getStatus() != null
                && Status.VEVENT_CANCELLED.getValue().equalsIgnoreCase(event.getStatus().getValue());
    }

    private static Set<String> overriddenOccurrences(ComponentList components) {
        Set<String> occurrences = new HashSet<>();
        for (Object component : components) {
            VEvent event = (VEvent) component;
            if (event.getRecurrenceId() != null) {
                occurrences.add(occurrenceKey(event, event.getRecurrenceId().getDate()));
            }
        }
        return occurrences;
    }

    private static String occurrenceKey(VEvent event, Date date) {
        String uid = event.getUid() == null
                ? fallbackUid(event, date)
                : sanitize(event.getUid().getValue());
        return uid + "|" + date.getTime();
    }

    private static Map<String, Boolean> existingImportKeys(Data data) {
        Map<String, Boolean> keys = new HashMap<>();
        collectImportKeys(data.getRootAll(), keys);
        collectImportKeys(data.getRootFutures(), keys);
        return keys;
    }

    private static Set<GoogleOrigin> googleOrigins(net.fortuna.ical4j.model.Calendar calendar) {
        Set<GoogleOrigin> origins = new HashSet<>();
        for (Object item : calendar.getComponents(Component.VEVENT)) {
            GoogleOrigin origin = googleOrigin((VEvent) item);
            if (origin != null) {
                origins.add(origin);
            }
        }
        return origins;
    }

    private static GoogleOrigin googleOrigin(VEvent event) {
        Property calendar = event.getProperty(GoogleCalendarClient.SOURCE_CALENDAR_PROPERTY);
        if (calendar == null || event.getUid() == null) {
            return null;
        }
        String calendarId = sanitize(calendar.getValue());
        String uid = sanitize(event.getUid().getValue());
        return calendarId.isEmpty() || uid.isEmpty() ? null : new GoogleOrigin(calendarId, uid);
    }

    private static void tagExistingGoogleActions(Data data, Set<GoogleOrigin> present) {
        if (present.isEmpty()) {
            return;
        }
        List<Action> actions = new ArrayList<>();
        collectActions(data.getRootAll(), actions);
        collectActions(data.getRootFutures(), actions);
        for (Action action : actions) {
            if (action.isDone() || !googleMarkers(action.getNotes()).isEmpty()) {
                continue;
            }
            Set<String> keys = importKeys(action.getNotes());
            Set<GoogleOrigin> matches = new HashSet<>();
            for (GoogleOrigin origin : present) {
                if (keys.stream().anyMatch(key -> key.startsWith(origin.uid() + "|"))) {
                    matches.add(origin);
                }
            }
            if (matches.size() == 1) {
                String notes = action.getNotes();
                action.setNotes((notes == null || notes.isBlank() ? "" : notes.trim() + "\n\n")
                        + googleMarker(matches.iterator().next()));
            }
        }
    }

    private static int removeMissingGoogleActions(Data data, Set<String> selectedCalendarIds,
            Set<GoogleOrigin> present) {
        List<Action> actions = new ArrayList<>();
        collectActions(data.getRootAll(), actions);
        collectActions(data.getRootFutures(), actions);
        int removed = 0;
        for (Action action : actions) {
            if (action.isDone()) {
                continue;
            }
            Set<GoogleOrigin> selectedOrigins = new HashSet<>(googleMarkers(action.getNotes()));
            selectedOrigins.removeIf(origin -> !selectedCalendarIds.contains(origin.calendarId()));
            if (!selectedOrigins.isEmpty() && selectedOrigins.stream().noneMatch(present::contains)) {
                action.removeFromParent();
                removed++;
            }
        }
        return removed;
    }

    private static void collectActions(Project project, List<Action> actions) {
        actions.addAll(project.getChildren(Action.class));
        for (Project child : project.getChildren(Project.class)) {
            collectActions(child, actions);
        }
    }

    private static Set<String> importKeys(String notes) {
        Set<String> keys = new HashSet<>();
        collectMarkers(notes, UID_MARKER_PREFIX, keys);
        return keys;
    }

    private static Set<GoogleOrigin> googleMarkers(String notes) {
        Set<String> encoded = new HashSet<>();
        collectMarkers(notes, GOOGLE_MARKER_PREFIX, encoded);
        Set<GoogleOrigin> origins = new HashSet<>();
        Base64.Decoder decoder = Base64.getUrlDecoder();
        for (String marker : encoded) {
            int separator = marker.indexOf('.');
            if (separator <= 0 || separator == marker.length() - 1) {
                continue;
            }
            try {
                origins.add(new GoogleOrigin(
                        new String(decoder.decode(marker.substring(0, separator)), StandardCharsets.UTF_8),
                        new String(decoder.decode(marker.substring(separator + 1)), StandardCharsets.UTF_8)));
            } catch (IllegalArgumentException ex) {
                // Ignore malformed ownership metadata without risking unrelated actions.
            }
        }
        return origins;
    }

    private static void collectMarkers(String notes, String prefix, Set<String> values) {
        int offset = 0;
        while (notes != null) {
            int start = notes.indexOf(prefix, offset);
            if (start < 0) {
                break;
            }
            int valueStart = start + prefix.length();
            int end = notes.indexOf(']', valueStart);
            if (end < 0) {
                break;
            }
            values.add(notes.substring(valueStart, end));
            offset = end + 1;
        }
    }

    private static String googleMarker(GoogleOrigin origin) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return GOOGLE_MARKER_PREFIX
                + encoder.encodeToString(origin.calendarId().getBytes(StandardCharsets.UTF_8))
                + "."
                + encoder.encodeToString(origin.uid().getBytes(StandardCharsets.UTF_8))
                + "]";
    }

    private static void collectImportKeys(Project project, Map<String, Boolean> keys) {
        for (Action action : project.getChildren(Action.class)) {
            String notes = action.getNotes();
            int offset = 0;
            while (notes != null) {
                int start = notes.indexOf(UID_MARKER_PREFIX, offset);
                if (start < 0) {
                    break;
                }
                int valueStart = start + UID_MARKER_PREFIX.length();
                int end = notes.indexOf(']', valueStart);
                if (end < 0) {
                    break;
                }
                keys.merge(notes.substring(valueStart, end), action.isDone(), (a, b) -> a && b);
                offset = end + 1;
            }
        }
        for (Project child : project.getChildren(Project.class)) {
            collectImportKeys(child, keys);
        }
    }

    private static Action createAction(Data data, EventAction eventAction) {
        Action action = new Action(data);
        action.setDescription(eventAction.description());
        action.setNotes(eventAction.notes());
        ActionStateScheduled state = new ActionStateScheduled();
        state.setDate(eventAction.start());
        state.setDurationHours(eventAction.durationMinutes() / 60);
        state.setDurationMins(eventAction.durationMinutes() % 60);
        action.setState(state);
        return action;
    }

    private static String sanitize(String value) {
        return value == null ? "" : value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static void clearTime(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    record ImportResult(int imported, int duplicates, int skipped) {
    }

    record GoogleImportResult(ImportResult imported, int removed) {
    }

    private record GoogleOrigin(String calendarId, String uid) {
    }

    private record EventAction(
            String key,
            String legacyKey,
            String uid,
            String occurrenceKey,
            boolean single,
            String description,
            String notes,
            Date start,
            int durationMinutes,
            boolean skipped) {

        static EventAction skip() {
            return new EventAction("", "", "", "", false, "", "", new Date(0), 0, true);
        }
    }
}
