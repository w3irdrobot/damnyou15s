# Implementation slices

Slices for [the design](../DESIGN.md), written against the 42 frames Alex
approved on the [Doop canvas](https://doop.design/c/TxQxAqXa8c) on 2026-12-01
([UI handoff](../specs/ui-handoff.md)). Alex approved the plan on 2026-12-01
with the changes in D-024 to D-027 and asked for the slices to be built in
dependency order without a go-ahead per slice.

Each slice ends in something Alex can install and use, with tests. Frontmatter
in each brief is canonical for status, dependencies, and blockers.

Each slice builds only its own scope. Most frames show the finished app, so a
frame often contains parts that a later slice adds (a PR row, the rest bar, a
note). Those parts are left out, and the screenshot comparison judges only what
the slice is responsible for (D-027).

1. [001 — Start a workout, log sets, stop, and see it in history](001-log-a-workout.md) — done.
2. [002 — Pick movements from the bundled list, and add custom ones](002-movement-picker.md) — done; depends on 001.
3. [003 — Log distance and timed movements, and choose units](003-distance-time-units.md) — done; depends on 002.
4. [004 — The active workout survives an app kill and shows a notification](004-survive-and-notify.md) — done; depends on 001.
5. [005 — Rest timer](005-rest-timer.md) — done; depends on 003, 004.
6. [006 — Edit and delete sets, movements, and workouts; add notes](006-edit-delete-notes.md) — done; depends on 003.
7. [007 — PR markers](007-records.md) — done; depends on 003, 006.
8. [008 — See a movement's progression](008-movement-progress.md) — done; depends on 002, 007.
9. [009 — Track body weight](009-body-weight.md) — done; depends on 001.
10. [010 — Export, restore, and system backup](010-export-restore-backup.md) — done; depends on 006, 009.
11. [011 — Import from StrengthLog](011-strengthlog-import.md) — done; depends on 002, 003, 009.
12. [012 — Signed releases on GitHub for Obtainium](012-signed-release.md) — done (v0.1.0 released); depends on 001.
13. [013 — Faster screen changes and swipe to delete everywhere](013-first-install-polish.md) — done; depends on 006, 009 (Alex's v0.1.0 feedback, D-031).
14. [014 — The new launcher icon and logo](014-launcher-icon.md) — done; depends on 001 (D-032).
15. [015 — Fixes from using v0.2.0](015-v0.2-feedback.md) — done; depends on 013 (Alex's v0.2.0 feedback, D-034).
16. [016 — Rename custom movements, and a countdown for timed sets](016-rename-and-hold-timer.md) — done, released in v0.6.0; depends on 005, 008 (D-036).

After 001, three tracks can run side by side: 002 → 003 → 006 → 007 → 008,
004 (then 005 once 003 lands), and 009. Slice 001 creates the whole schema
(D-027), so later slices should need no migrations; any that do, and slices
that add bottom-nav tabs (008, 009), touch the same files and merge one at a
time. At most two heavy builds run at once on the build server, and an emulator
run counts as one.

## Current state

Alex lifted the hold on 2026-12-03 (~21:00 UTC). Running: 006 round 3 (the
last) from `1a786bc`, and 012 from `72763c0`. `/tmp` was cleared to half by
Alex; teams now keep one long-lived dev shell and remove their own
`/tmp/nix-shell.*` directories.

Alex restarted the agent process at about 17:10 UTC on 2026-12-03; work
resumed from disk: a fresh Fable session finishes 009's final re-check at
`f3098e5`, and a fresh 006 manager redoes the round 2 review at `1a786bc`.
Teams must never leave the emulator running outside a locked session (a
leaked emulator caused the "emulator drops off adb" flakes).

- Repo: `master` in `/home/w3irdrobot/projects/workoutapp`; `origin` is
  `https://github.com/w3irdrobot/damnyou15s.git` (private). Alex approved on
  2026-12-02 pushing `master` after each merged slice; tags and releases still
  need his OK. First push 2026-12-02 at `b455960`.
- Done: 001 (`8552d8a`), 002 (`b1c230c`), 004 (`0be4081`), 003 (`9198318`),
  009 (`4e1d668`), 012 (`98257cc`; v0.1.0 released 2026-12-04), 005 (`fd3815e`), 014 (new icon), 006 (`b3393ca`), 011 (`6d90e91`), 013 (`da87b28`), 007 (`0c31b69`), 015 (`de37128`), 008 (`c62868d`), 010 (`b1c354e`). v0.4.0 released 2026-12-09 from `be06196` (versionCode 400, release certificate and checksum verified by the PM; finishes the original plan). v0.3.0 released 2026-12-08 from `484035b` (versionCode 300, release certificate and checksum verified by the PM). v0.2.0 released 2026-12-07 from `a8caf58` (versionCode 200, signed with the release certificate, checksum verified by the PM). Their worktrees
  were archived on 2026-12-02 with Alex's OK (he approved archiving future
  slices' worktrees once merged and their evidence saved); evidence is in the
  git-ignored `.pm/evidence/<id>/` in this checkout.
- In progress, each in its own Paseo worktree under
  `/home/w3irdrobot/projects/.paseo-worktrees/1bs0ysse/` with a Sonnet slice
  manager and evidence in the worktree's `.pm/evidence/<id>/`:
  - 009 on `slice/009-body-weight` (`009-body-weight`, workspace
    `wks_70cb5383f2d56cfe`), from `cc04ded`; told to rebase onto `0be4081`
    for the test tooling fix.
  - 006 on `slice/006-edit-delete-notes` (`006-edit-delete-notes`,
    workspace `wks_ada123375a5f86ae`), from `a7eeabc`.
  Whichever of 003 and 009 merges second converts the other's screens to the
  unit setting. At about 14:59 UTC on 2026-12-02 Paseo dropped every sub-agent
  (both teams' managers, implementers, and reviewers); the work on disk
  survived, and fresh managers resumed both slices from their evidence: 009
  had passed its team review in round 3 and needs its report, 003 was in its
  last implementation round. Do not archive a workspace before its branch is merged.
- 011 passed its team review at `af9e8a9` (worktree `011-strengthlog-import`,
  workspace `wks_b9d9f723b150c910`); it rebases onto 006 (conflict expected in
  `AppNavHost.kt`'s tab callbacks) before its final review. The import frame
  `v0qWkeHiT6` labels Walking "Time"; D-021 maps those rows to distance with a
  time, and the build follows D-021.
- Every slice in the plan is done and released in v0.4.0. A test-only fix (`be06196`, view-model test teardown) stopped the "Dispatchers.Main is used concurrently" flakes before the tag.
  Two teams at a time; each team runs one heavy job at a time.
- Teams share the one emulator through
  `/home/w3irdrobot/.cache/damnyou15s/emulator.lock` (`flock -o` plus a stop
  trap). Device test counts come from the result XML; a run with 0 tests fails
  (`checkConnectedTestsRan`).
- Waiting on Alex: nothing right now. The first tag push and release (012)
  will need his OK.
- PM briefs, evidence, and reports are in the git-ignored `.pm/` directory.
- Implementer and reviewer pool: Claude Opus, Codex Sol, and Maple's
  inkling-2-small, GLM, and DeepSeek. Maple's Ergo joined on 2026-12-02 as an implementer
  only, never a reviewer. Kimi was removed on 2026-12-01 because it
  is no longer available. Gemini Neon joins once Alex re-authenticates the
  Antigravity provider on this node (it reported "Authentication required" on
  2026-12-01).
- Final reviewer: any trusted model the slice team did not use. Claude Fable 5.2
  has done it so far. Alex, 2026-12-02: Fable does not have to be the final
  reviewer, but final review is the only job it may have; never implementer or
  team reviewer.
- Checks only Alex's phone can do are collected below as slices land.

## For Alex to check on the phone

Unverified until Alex tries them on his GrapheneOS phone.

Install v0.1.0 from the GitHub Release through Obtainium (repo
`w3irdrobot/damnyou15s`; it is private, so Obtainium needs a GitHub token
until the repo is public). Confirm the certificate SHA-256 is
`DD:08:2C:F8:…:1D:59:95:62`.

- [ ] The new "Stamped 15" icon on your home screen, and with themed icons
      on.

From 001:

- [ ] Log a real workout: does entry feel fast?
- [ ] The number keypad: does it offer `.` or `,`, and does Next move from
      Weight to Reps?
- [ ] Back and the gesture navigation from a focused number field.
- [ ] Barlow renders, and nothing sits under the gesture bar at the bottom.
- [ ] Every tap on a number field selects the whole value (D-026). Fine, or
      annoying?
- [ ] A second tap on Log within a second is ignored, so a double tap stores
      one set. Does it ever swallow a set you meant to log?
- [ ] An invalid number shows a short line under the field. Readable enough?

From 004:

- [ ] Start a workout: the notification permission prompt and its one-line
      rationale; then the ongoing notification ("Workout 0:07" / "No movements
      yet", then "Workout 42:18" / "Bench Press, 3 sets").
- [ ] The notification with the screen off and back on, and after leaving the
      app in the background for a long time (battery restrictions).
- [ ] Reboot with a workout open: the notification comes back.

From 002:

- [ ] The picker with your real recents: does the movement you want sit on
      top? Typing on the real keyboard.

From 003:

- [ ] Switch to kg in Settings, back out right away, resume a workout, and
      open a weight movement: the entry field and the rows both show kg. Same
      for mi/km.
- [ ] Log a run in miles and a sled push in feet (tap the unit in the distance
      field); a timed plank typed 1, 4, 5; a set with nothing filled in.

From 005:

- [ ] A rest after a set: the bar counts down, −30/+30/Skip work, also from
      the notification and the lock screen.
- [ ] Screen off in a pocket: one noticeable vibration at zero and the
      notification reads "Rest over", also after a long idle and when the app
      had been closed by the system (watch for a late buzz).
- [ ] Battery restrictions over a full session; exact-alarm access granted.

From 006:

- [ ] Edit a set, swipe one away and Undo, remove a movement and Undo, edit a
      workout's times, delete a workout. Double taps never log anything extra.

From 011:

- [ ] Import your StrengthLog workouts export: the preview should read 47
      workouts, 1,339 sets, and 11 body weight entries before you confirm.
      Then the measurements export.

From 013:

- [ ] Screens change instantly between tabs and quickly elsewhere; swipe a
      workout in History and a Body entry, then Undo.

From 007:

- [ ] Log a set that beats your history: the PR tag pops and the phone gives a
      short buzz; the stop summary lists it and History shows the count.

From 009:

- [ ] Log your weight on the Body tab, edit one, delete one and Undo it;
      switch to kg and back.

From 008:

- [ ] Open the Movements tab after importing your history: the first open is
      quick enough, search finds a movement, and a long-history movement's
      chart and session list scroll smoothly.

From 010:

- [ ] Export a backup from Settings, then restore it: the counts in "Replace
      everything?" match your log, and everything is still there afterward.
- [ ] Run a Seedvault backup, then restore it (or move to a new phone): your
      log and settings come back.
