# Implementation slices

Slices for [the design](../DESIGN.md), written against the 42 frames Alex
approved on the [Doop canvas](https://doop.design/c/TxQxAqXa8c) on 2026-12-01
([UI handoff](../specs/ui-handoff.md)). The sequence is proposed; Alex has not
reviewed these briefs. Planning does not authorize implementation.

Each slice ends in something Alex can install and use, with tests. Frontmatter
in each brief is canonical for status, dependencies, and blockers.

1. [001 — Start a workout, log sets, stop, and see it in history](001-log-a-workout.md) — planned.
2. [002 — Pick movements from the bundled list, and add custom ones](002-movement-picker.md) — planned; depends on 001.
3. [003 — Log distance and timed movements, and choose units](003-distance-time-units.md) — planned; depends on 002.
4. [004 — The active workout survives an app kill and shows a notification](004-survive-and-notify.md) — planned; depends on 001.
5. [005 — Rest timer](005-rest-timer.md) — planned; depends on 003, 004.
6. [006 — Edit and delete sets, movements, and workouts; add notes](006-edit-delete-notes.md) — planned; depends on 003.
7. [007 — PR markers](007-records.md) — planned; depends on 003, 006.
8. [008 — See a movement's progression and what was done last time](008-movement-progress.md) — planned; depends on 002, 007.
9. [009 — Track body weight](009-body-weight.md) — planned; depends on 001.
10. [010 — Export, restore, and system backup](010-export-restore-backup.md) — planned; depends on 006, 009.
11. [011 — Import from StrengthLog](011-strengthlog-import.md) — planned; depends on 002, 003, 009.
12. [012 — Signed releases on GitHub for Obtainium](012-signed-release.md) — planned; depends on 001; blocked on Alex creating the repo and signing secrets.

After 001, three tracks can run side by side: 002 → 003 → 006 → 007 → 008,
004 (then 005 once 003 lands), and 009. Slices that add Room migrations or
bottom-nav tabs touch the same files, so merge them one at a time.
