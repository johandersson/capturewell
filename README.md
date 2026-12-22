[![License](https://img.shields.io/github/license/johandersson/capturewell)](LICENSE)
[![Build](https://img.shields.io/github/actions/workflow/status/johandersson/capturewell/build.yml?branch=main)](https://github.com/johandersson/capturewell/actions?query=branch%3Amain)

# Capturewell 1.0 for GTD

Capturewell is a desktop application for managing tasks and projects using the
Getting Things Done methodology.

**“Getting Things Done”, “GTD”, "GTD Weekly Review", and "Mind Like Water", are trademarks of David Allen Company. Capturewell is independent and is not affiliated with or endorsed by David Allen Company.**

> **This is a fork.** It is a modified version of
> [ThinkingRock](https://github.com/thinkingrock-gtd/tr-pc), originally
> developed by Avente Pty Ltd (Australia, <https://trgtd.com.au>) and
> maintained as open source by the ThinkingRock contributors. This fork is
> maintained by Johan Andersson and is not affiliated with or endorsed by
> Avente Pty Ltd or the upstream project.

The original program was created by Jeremy Moore at Avente Pty Ltd (C). We also
thank Urs Joss, Radek Cap, degrown, selfemp and all ThinkingRock contributors.

The ocean photograph is [Blue ocean surface](https://commons.wikimedia.org/wiki/File:Blue_ocean_surface_(Unsplash).jpg)
by Lionello DelPiccolo, dedicated to the public domain under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). It has been
brightened, cropped and resized for the application artwork.

## What's new in this fork

Main changes in 2026:

- Import calendar events from iCalendar (ICS) files, with the option to skip
  historical events
- Import events from a connected Google Calendar
- Archive historical calendar events
- Edit notes inline with formatting, bullets and checklists
- Plan and capture work from the dashboard
- Self-contained Windows and Linux packages that need no installed Java
- Runs on Java 27 and NetBeans Platform 31
- Much faster startup and faster review tabs and calendar
- Fixes for Review Actions tabs that showed the wrong actions or lost columns
- Weekly Review Wizard!
- Checklists in notes (that can be used in weekly review and reference notes).

See [CHANGELOG.md](CHANGELOG.md) for all important changes.

The dashboard lists goals with links to their directly connected projects.
Its planning section lists due actions first, then all unfinished projects with
due dates, ordered by date.
In the project editor, link or create goals under **Goals**. Only unfinished
goals at a level configured to allow projects can be linked; configure levels
under **Setup > Goal Levels**.

Use **Tools > Weekly Review** for a guided review. The review requires an
empty inbox and a current action in every unfinished project tree. Its calendar
steps cover the previous two weeks, this week and the following two weeks;
checklist notes can be opened and edited directly from the review. Process
inbox items in the guide, browse calendar events by week and day, and edit
actions, projects, goals and Someday/Maybe items without leaving the review.
The clear-your-mind step lists your Areas of Focus in their chosen colors to
help inspire new actions.
Someday/Maybe items can be deleted or sent back to the inbox for processing;
the review resumes at that step once the inbox is clear.

On first launch, Capturewell creates `Capturewell.trx` in your home directory
with starter contexts. If that file already exists, Capturewell opens it
instead of replacing it. Existing configured data files remain unchanged.

## Notes

Notes editors provide **B**, **I**, and **U** buttons for bold, italic, and
underline. Select text and click a button, or use Ctrl+B/I/U (Command+B/I/U on
macOS). Edit mode shows compact `[b]bold[/b]`, `[i]italic[/i]`, and
`[u]underlined[/u]` markers. Most notes open in preview mode; use the Edit/View
toggle or double-click the preview to edit them inline. Inbox item dialogs,
Inbox processing, and the Add Reference Items dialog start in edit mode.
The bullet button adds or removes bullets on selected lines; Enter continues
a bulleted list and Enter on an empty bullet ends it.
The checklist button adds or removes checkboxes on selected lines. In edit or
preview mode, click a checkbox to save its done state; Enter continues the
list with an unchecked item, and Enter on an empty item ends it. Checkbox states are stored
as plain-text `☐ ` and `☑ ` line prefixes for compatibility with existing notes.
Read-only note views show disabled checkboxes.
The checklist dropdown marks all items done or not done in the current note.
While editing, Ctrl+Z undoes changes and Ctrl+Y redoes them (Command+Z and
Command+Shift+Z also work on macOS).
Web and file links continue to work. This is lightweight formatting, not full
RTF import/export: notes remain ordinary text in the existing TRX format, with
no embedded images, objects, or font tables.

Every notes editor shows a live character count against a **50,000-character**
limit, including formatting markers. Oversized edits are rejected as a whole,
not truncated. Existing or imported longer notes remain intact and can be
shortened or edited without growing. Previews and dashboard link scans examine
at most 50,000 characters, with an explicit notice when a preview is shortened.
This bounds interactive rendering; it is not a size limit on the entire TRX
file. Normal recovery backups are unchanged.

General Find searches notes as well as item descriptions, including across
formatting markers. Notes-only results have a pale-yellow highlight, a Notes
label and a pencil badge. Opening a result takes you to the action, project,
reference, Inbox item, Someday/Maybe item or goal that owns the note.
Searching runs in the background, scans note text without copying/normalizing
whole notes, and publishes completed results in a single batch. Submitting a
new search cancels the previous one; changed notes are read directly rather
than served from a stale text cache.

## Google Calendar

Use **File > Google Calendar > Connect Account** to sign in and grant read-only
access to your calendar list and events. Then use **File > Google Calendar >
Import Events** to choose one or more calendars, including shared calendars
where you can read events. Hidden calendars are included in the choices.
Existing connections must be connected again to grant the additional permissions.
Once connected, subsequent imports reuse the saved authorization without opening
Google's consent page. Connect Account also reuses a valid connection; disconnect
first if you want to switch accounts.
The import covers today through one year ahead. It adds scheduled actions but does
not update or delete existing actions when Google events change. Disconnect
removes the saved local connection; revoke access in your Google Account if
you also want to remove Google's authorization.

Both iCalendar files and Google Calendar import recurring series as
recurring actions, with one unfinished scheduled action per series. Completing it
creates the next occurrence automatically, following the original calendar dates
(not the completion date), exceptions and time zones. Future occurrences also
appear in the calendar and dashboard without creating extra scheduled-list entries.
Google imports retain the series definition, so its recurrence can continue beyond
the initial one-year import window. Imported rules are managed in the source
calendar, not the native repeat-rule wizard; Modify Recurrence lets you remove
recurrence locally. Reimport does not update existing series.
Previously imported actions are not converted or deleted automatically.
Duplicate detection uses the import marker in each action's notes; keep that
marker for later imports.

### OAuth client for release builds

A release needs a Google Cloud desktop OAuth client with the Calendar API
enabled and the `calendar.calendarlist.readonly` and `calendar.events.readonly`
scopes configured. Supply its
downloaded JSON outside the repository when packaging:

```shell
ant -Dgoogle.calendar.client.file=/path/to/client.json build-zip
```

The client configuration is included in the release, so users do not need a
separate download. Desktop clients cannot keep their client secret
confidential; never commit the JSON or user access tokens to the repository.
Google may require verification before the app can be used publicly. While an
external app is in testing, add test users in Google Cloud; their refresh
tokens may expire after seven days.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the development workflow, validation
commands, and issue and pull request guidance.

## Build requirements

- JDK 21 or newer with `JAVA_HOME` and `PATH` configured (JDK 27 is tested)
- Apache Ant 1.10.14 or newer
- Optional: [just](https://github.com/casey/just)

The build reuses a matching NetBeans Platform already registered with the IDE,
or downloads and verifies the pinned platform when no matching installation is
available.
It also restores the JavaHelp runtime omitted from the Apache binary distribution,
so Contextual Help and F1 work without installing additional libraries.
Gradle is provided by the included wrapper.
Ant and Gradle use the JDK running the build and target Java 21 bytecode.
JDK 25 or newer does not require a separate JDK 21 installation. For UI tests,
use a full desktop JDK and a graphical display, not a headless-only JDK.
The expanded About screen shows the Ant build number (a UTC timestamp) and Git
revision, including whether the working tree had uncommitted changes. Builds
without Git metadata show it as unavailable. Suite builds store this information
in the application cluster so updating it does not force dependent modules to
rebuild.

### Report templates

Reports use JasperReports 7.1.1 (LGPL 3, compatible with this application's GPL 3
license). The bundled PDF exporter uses OpenPDF 1.3.43 under LGPL 2.1 or MPL 2.0, and the
spreadsheet exporter uses Apache POI under Apache License 2.0. Upstream license
and notice files remain inside the bundled dependency JARs.

The checked-in JRXML templates and compiled `.jasper` files use the JasperReports
7 format; templates created by older JasperReports versions must be converted
before use. When editing a template, also recompile its `.jasper` file with
JasperReports 7.1.1 and JDK 21, using
`net.sf.jasperreports.compiler.java=net.sf.jasperreports.engine.design.JRJdk13Compiler`
in the JasperReports context and the report dependencies on the compiler
classpath. No Eclipse compiler is bundled. All A4/Letter variants and subreports
must be updated together. The report-template tests load and fill every compiled
template and exercise PDF and spreadsheet export.

## Build distributions

### Standard package

```shell
ant build-zip
```

Output: `dist/trgtd.zip`

This package requires Java on the target computer. After extracting it, start:

- Windows x64: `trgtd\bin\trgtd.cmd`
- Linux/macOS: `trgtd/bin/trgtd`

On Windows, `trgtd.cmd` locates Java from `JAVA_HOME` or `PATH` and passes it to
the native launcher.

### Self-contained Windows package

```shell
ant build-windows-self-contained
```

Output: `dist/trgtd-windows-x64.zip`

This is the recommended Windows distribution. It includes a stripped Java 27
runtime, so users do **not** need to install Java. Distribute the complete ZIP,
extract it, and start:

```text
trgtd\bin\trgtd.cmd
```

The build downloads a pinned Eclipse Temurin Windows JDK, verifies its SHA-256
checksum, and uses its native `jlink.exe` through PowerShell to include only
the required Java modules. Run this target from Windows or WSL with PowerShell
available.

### Self-contained Linux package

```shell
ant build-linux-self-contained
```

Outputs: `dist/trgtd-linux-x64.tar.gz` and the ready-to-run `dist/trgtd/`.

The build also extracts the archive into `dist/`, updating the local application
on every rebuild without a separate manual extraction. Start it with
`dist/trgtd/bin/trgtd`.

This is the recommended Linux distribution. Like the Windows package it
includes a stripped Java 27 runtime, so users do **not** need to install Java.
Extract it with `tar xzf trgtd-linux-x64.tar.gz` and start:

```text
trgtd/bin/trgtd
```

The build downloads a pinned Eclipse Temurin Linux JDK, verifies its SHA-256
checksum, and runs its `jlink` with the same module list as the Windows
package. Run this target on Linux (including WSL) with `tar` and `unzip`
available.

Equivalent `just` commands are `just build-zip`,
`just build-windows-self-contained` and `just build-linux-self-contained`.

## Tests

Run headless tests:

```shell
./gradlew -p gradle check
```

On Windows:

```powershell
gradlew.bat -p gradle check
```

Run all tests, including UI tests that require a graphical display:

```shell
./gradlew -p gradle check -Dtest.profile=allTests
```

Optional shortcuts are `just verify-headless`, `just verify-ci`, and
`just verify`.

## Reproducibility

Downloaded NetBeans, JavaHelp, and Windows JDK archives are checksum-verified
and cached in `netbeans-plat/downloads`. A registered NetBeans installation is
copied into the local platform cache without modifying the installation.
Versions and checksums are pinned in
`nbproject/platform.properties`. Gradle dependency locks and verification
metadata are also checked into the repository.

## Authors and copyright

- **Original program:** Copyright (C) 2006 Avente Pty Ltd. Jeremy Moore of
  Avente Pty Ltd published the source code as open source.
- **Upstream open-source contributors:** Urs Joss, Radek Čáp, degrown and
  selfemp, through [thinkingrock-gtd/tr-pc](https://github.com/thinkingrock-gtd/tr-pc).
  See the Git history for their individual contributions.
- **Fork modifications:** Copyright (C) 2026 Johan Andersson. The changes are
  listed in [CHANGELOG.md](CHANGELOG.md). Source files changed in this fork
  have a `Modifications Copyright (C) 2026 Johan Andersson` line in their
  headers, and files created in this fork have a
  `Copyright (C) 2026 Johan Andersson` line. All original copyright notices
  are kept.

The About dialog (*Help > About*) shows the same attribution.

## License

Capturewell and the ThinkingRock code it builds on are free software:
you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3
of the License, or (at your option) any later version. See [LICENSE](LICENSE).

This program is distributed in the hope that it will be useful, but **WITHOUT
ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or
FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
details.

For bundled third-party software, see the
[license information](docs/third-party-licenses.html).
A brief summary is available in Help under **Third-party licenses**.

The JavaHelp runtime is distributed under GPL v2 with the Classpath Exception.
Its license is included as `META-INF/LICENSE.javahelp` in the packaged NetBeans
JavaHelp module.

Google Calendar integration uses the JDK's HTTP APIs, not a separate Google
Calendar SDK JAR. It reuses `minimal-json-0.9.4.jar` for JSON parsing, licensed
under the [MIT license](modules/minimal-json/release/modules/ext/LICENSE.minimal-json)
([upstream license](https://github.com/ralfstx/minimal-json/blob/0.9.4/LICENSE)).
MIT is compatible with this application's GPL v3-or-later license; its copyright
and permission notice is shipped beside the JAR. Calendar conversion reuses
`ical4j-1.0.5.jar` under its
[BSD 3-Clause license](modules/ical4j/release/modules/ext/LICENSE), also
GPL-compatible. Account tokens use the existing NetBeans Keyring APIs.
