# Changelog

This changelog covers the changes made in this fork of
[ThinkingRock](https://github.com/thinkingrock-gtd/tr-pc). It lists only
important changes and new features. Changes from the original project are not
listed here; see the [upstream repository](https://github.com/thinkingrock-gtd/tr-pc)
for its history.

All changes listed below are Copyright (C) 2026 Johan Andersson and are
licensed under the GNU General Public License v3.0 or later, like the rest of
ThinkingRock. See [LICENSE](LICENSE).

## Capturewell 1.0 (2026)

- Renamed this ThinkingRock fork from Mind Like Water to Capturewell and
  refreshed its artwork.
- Removed the old Australian website address from report footers.
- Removed the obsolete iPhone synchronization feature and its configuration.
- Reports omit unset Areas of Focus and other unset action criteria instead of
  displaying them as "None".
- Inbox item dialogs and Inbox processing start notes in edit mode; other notes
  editors still start in preview mode.
- Notes edit mode displays bold, italic, and underline formatting directly
  without exposing the underlying formatting markers.
- Upgraded JasperReports to 7.1.1 and migrated all report templates, retaining
  preview, PDF and spreadsheet export with GPL-compatible dependencies.

### New features

- Google Calendar synchronization shows an unobtrusive green progress bar in
  the status bar while work continues in the background.
- Google Calendar synchronization safely removes unfinished imported events
  that were deleted from selected Google calendars, while remaining read-only.
- Delete confirmations for actions and projects show read-only previews of
  their notes when present.
- Weekly Review lists each recurring action series only once in the actions
  step while retaining all of its calendar occurrences.
- Weekly Review uses native action tables, project trees, and item lists instead
  of link-style rows, and can process remaining Inbox items on its final step.
- Report headings have clearer accents, with overdue weekly items highlighted
  separately for easier scanning.
- **Google Calendar import.** Connect an account and manually import upcoming
  events from one or more selected calendars. Google and iCalendar imports
  create recurring actions that generate their next occurrence on completion,
  keeping one unfinished scheduled action per series and projecting future
  occurrences in the calendar and dashboard.
- Dashboard due and overdue tasks appear before scheduled and missed tasks.
- Dashboard planning also lists upcoming due dates for non-scheduled actions.
- Dashboard sections are arranged in two columns: planning and next actions on
  the left, follow-ups and reviews on the right, with attention alerts above.
- Dashboard links remain clickable when the overview gains focus, and opening
  actions or projects no longer searches unrelated project-tree branches.
- Dashboard navigation activates the destination tree and explicitly reveals
  the selected row, even when revisiting an already-selected action.
- Opening a project from the dashboard also expands its contents in the project tree.
- Single-clicking a project folder expands it; double-click still edits it.
- The About window keeps its ocean image unobscured and offers expandable
  credits and technical information, including the loaded JasperReports version.
- Clicking the About window's ocean creates a fading ripple.
- Notes editors support bulleted lists.
- Notes editors support checklists with clickable, aligned checkboxes in edit
  and preview modes, and saved completion states.
- A checklist dropdown can mark all items in a note done or not done.
- The Help menu links to the Capturewell GitHub repository.
- Help summarizes key licenses; the README links to third-party license
  information.
- Quick Add can capture action and Inbox item notes in parentheses.
- Action deletion confirmations show the affected actions and their details.
- Dashboard links use a subtle hover highlight without changing fonts, preventing
  section cards from shifting when hovering long web addresses.
- Dashboard text uses consistent compact sizing across platforms, respects custom
  font sizes, and section cards have subtle bottom/right shadows.
- Dashboard browser and file shortcuts from action descriptions and notes are
  shown only for the Read/Review context; action titles still navigate normally
  in all contexts.
- Action editors support inline notes editing with the existing link tools and
  preview toggle; calendar-dialog edits still apply only when confirmed.
- The main Reference item pane also supports inline notes editing, with the
  same formatting controls, preview and character limit as the Reference dialog.
- General search matches notes across item types, ignoring basic formatting
  markers. Notes-only results have a yellow highlight, Notes label and pencil
  badge, and open the item that contains the matching note.
- Notes searches scan text once without allocating lowercase note copies and
  publish results in batches on the UI thread. Replaced searches stop promptly
  and cannot overwrite newer results.
- Notes support compact bold, italic and underline markers with toolbar buttons
  and preview rendering, without changing the TRX schema or embedding RTF data.
  All notes editors show a live 50,000-character limit and reject oversized
  typing, pastes and formatting without truncation. Existing longer notes remain
  intact and editable without growth; previews and link scans are bounded.
- Calendar views use larger text, softly colored days, clearer today highlights,
  and rounded event cards while retaining Areas of Focus colors.
- Google Calendar names are displayed as plain text, preventing shared-calendar
  labels from loading embedded HTML resources.
- Open note file and web links with Windows default applications when running under WSL;
  report launcher failures instead of silently ignoring them.
- Fixed prematurely truncated tab titles across Windows, Linux and macOS.
- **Inbox and Areas of Focus terminology.** Renamed Thoughts to Inbox and
  Topics to Areas of Focus across menus, windows, capture, processing, imports,
  reports and help. Import Thoughts is now Import Inbox Items. Existing data
  files, import/export formats, integrations and saved settings remain compatible;
  internal identifiers and XML names are unchanged.
- **Quick Add Next Action on the dashboard.** An embedded lower-right panel
  captures one entry per line with Add or Ctrl+S. Lines without a context
  become unprocessed inbox items; lines with a context become actions.
  Put an existing context anywhere in the text (for example,
  `Buy groceries @Errands`); context names are case-insensitive and can contain
  spaces. Add `-today`, `-tomorrow` or `-YYYY-MM-DD` anywhere outside the context
  name to create a Scheduled action instead, using the default scheduled time.
  For example, `Foo @Home -today`. Invalid or conflicting dates keep the draft
  and show inline feedback. Without a date marker, capture still creates a
  Do ASAP action when a context is provided. All lines are validated before
  adding anything; invalid input identifies the line and keeps the whole draft.
  Blank lines are ignored, and inbox items retain date text for later processing.
  Dashboard refreshes
  leave unfinished drafts intact. Quick Add also requests native window focus
  when startup focus is not yet available, fixing initial capture focus on Windows.
  The input area now initially shows more lines.
- The Inbox dialog captures one item at a time; dashboard Quick Add continues
  to accept multiple lines.
- Quick Add offers to create unknown single-word contexts before saving.
- Project choosers now search current and future project names, including
  collapsed sub-projects, and adapt their initial size to project titles,
  the owner window and available screen space.
- Restored the View menu with application log and toolbar controls, without
  unrelated editor and split-window commands.
- **Dashboard Waiting For and Someday/Maybe sections.** Waiting For includes
  available Waiting For context actions and delegated actions, even without
  a follow-up date. Someday/Maybe reads its existing records directly and
  links to that screen without relying on contexts.
- **Starter GTD contexts.** New and existing data files receive missing Calls,
  Computer, Office, Home, Errands, Online, Anywhere, Agendas, Read/Review and
  Waiting For contexts. Existing names (including case and @ prefix variants)
  are preserved.
- **Dashboard Calls section.** Always shows all unfinished Calls actions, due dates
  first, with clickable phone numbers found in titles or notes. Numbers use
  standard `tel:` links and the operating system's configured calling app.
- **Calendar import (iCalendar / ICS).** *File > Import* converts ICS
  calendar events into scheduled actions. It supports time zones, durations,
  recurring events, cancellations, multi-day events and duplicate detection.
- **Choose whether to import historical events.** When an ICS file contains
  events before today, a dialog lets you import them, skip them or cancel.
- **Archive historical calendar events.** The Archive dialog has a new option
  that archives scheduled actions dated before the archive date, whether or
  not they are done. This includes actions in unfinished projects.
- **Self-contained Windows package** (`dist/trgtd-windows-x64.zip`). It
  bundles a stripped Java runtime, so Java does not need to be installed.
  The Windows launchers are branded and no longer depend on registry-based
  Java detection.
- **Self-contained Linux package** (`dist/trgtd-linux-x64.tar.gz`). It
  bundles a stripped Java runtime, so Java does not need to be installed.

### Improvements

- Updated in-app help for notes, calendar imports, search and the dashboard,
  and refreshed project links and help navigation for Capturewell.
- Dashboard action and project rows show a small rounded square in their area's
  background color, with the area of focus name on hover. No square is shown for None,
  the default white background or a transparent color.
- Dashboard Today now appears before Missed scheduled. Mouse-wheel scrolling
  over the dashboard listing is forwarded to its scrollbar without moving
  keyboard focus away from Quick Add.
- Quick Add Next Action receives keyboard focus when the dashboard activates,
  including on startup, so capture can begin immediately.
- **Next actions on the dashboard.** Shows the first 10 available Do ASAP
  actions, sorted by context and then earliest due date, with undated actions
  last within each context. *Show all* expands the list in place, like every
  other limited dashboard list; each row still opens its action.
- **Dashboard auto-refresh.** Visible dashboards update after thought capture
  and project/action changes, with rapid updates batched together and no polling.
  Returning to the dashboard refreshes it again.
- **Ctrl+S in Add/Edit Thought.** The shortcut performs the same action as the
  Add/OK button, including validation; Add keeps the capture window open.
- **Runs on Java 27 and NetBeans Platform 31.** Unused NetBeans Platform
  modules were removed.
- **Much faster startup**, especially on Windows. Previously the module jars
  were repeatedly closed and reopened during startup, and the runtime was
  scanned more than necessary.
- **Faster review tabs and calendar.** Tab switching avoids redundant
  refreshes. Hidden calendar views no longer refresh in the background, and
  scheduled events are looked up by day instead of rescanning every action.
- **Faster Actions screens and saving.** Filters are re-applied in one pass
  after an action change instead of once per filter. Returning to an Actions
  tab applies only added or removed actions instead of rebuilding the whole
  list. Manual save (Ctrl+S) writes the data file in the background so the UI
  no longer freezes on large files.
- **Contextual help (F1) works again.** The JavaHelp runtime, which the
  Apache NetBeans binaries omit, is restored.
- **Ctrl+Shift+N captures a thought** from anywhere in the application, as
  an alternative to F6.
- **No startup pop-up from the original ThinkingRock web server.** The
  automatic check for upstream versions and website messages is disabled,
  because it does not apply to this fork.
- **Reproducible, verified builds.** All downloaded build inputs (NetBeans,
  JavaHelp, JDKs and Gradle dependencies) are pinned and checksum-verified.
  The Ant build works without the NetBeans IDE.

### Bug fixes

- Save failures now show a non-modal warning, and a failed exit-save keeps
  the application open unless quitting without saving is explicitly confirmed.
- Update bundled Windows and Linux Java runtimes to Temurin 27.0.1.1+4,
  including the November 2026 security update.
- Include the extended JDK management module in self-contained packages so
  NetBeans startup diagnostics can read physical memory without an exception.
- Linux startup maximizes and validates the main window after the window system
  is ready, rather than requiring a manual resize to reveal its contents.
- Dashboard attention links now scroll the target section toward the top of
  the visible list so its entries, not just its heading, are shown.
- Standalone Linux packaging no longer invokes Windows icon-branding tools
  under WSL, so a Windows interoperability outage cannot block the Linux build.
- Someday/Maybe Add and Edit dialogs now support Ctrl+S, with the shortcut
  shown on their Add and OK buttons, matching the Thoughts dialog.
- Calls are listed separately from Next actions without a ten-call limit,
  including inactive and future-start calls. Numbers in notes are shown as
  separate clickable telephone links.
- Individual Next actions dashboard entries now open Actions / Do ASAP,
  matching the full-list link, instead of opening Projects.
- The dashboard's Do ASAP link now selects the Do ASAP tab instead of the
  first Review Actions tab.
- Normalized the Ctrl+Shift+N shortcut registration and added coverage for
  both thought-capture shortcuts.
- Gradle builds use the current JDK (21 or newer) instead of requiring a
  separate JDK 21 installation, while retaining Java 21 compatibility.
- Self-contained packaging recognizes cached modern JDKs without a `jmods`
  directory, avoiding unnecessary re-extraction of the build's own JDK.
- Review Actions tabs (Do ASAP, Done and others) showed actions that should
  have been filtered out, and their counts changed after loading. They now
  show the correct actions from the start.
- Review Actions tabs could lose their columns, checkboxes or column widths
  after a restart.
- Importing a calendar could corrupt the data file.
- ICS files using the `ACKNOWLEDGED` alarm property or the `FILENAME`
  parameter failed to import.
