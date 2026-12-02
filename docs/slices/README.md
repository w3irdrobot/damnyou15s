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
3. [003 — Log distance and timed movements, and choose units](003-distance-time-units.md) — planned; depends on 002.
4. [004 — The active workout survives an app kill and shows a notification](004-survive-and-notify.md) — in progress; depends on 001.
5. [005 — Rest timer](005-rest-timer.md) — planned; depends on 003, 004.
6. [006 — Edit and delete sets, movements, and workouts; add notes](006-edit-delete-notes.md) — planned; depends on 003.
7. [007 — PR markers](007-records.md) — planned; depends on 003, 006.
8. [008 — See a movement's progression](008-movement-progress.md) — planned; depends on 002, 007.
9. [009 — Track body weight](009-body-weight.md) — in progress; depends on 001.
10. [010 — Export, restore, and system backup](010-export-restore-backup.md) — planned; depends on 006, 009.
11. [011 — Import from StrengthLog](011-strengthlog-import.md) — planned; depends on 002, 003, 009.
12. [012 — Signed releases on GitHub for Obtainium](012-signed-release.md) — planned; depends on 001.

After 001, three tracks can run side by side: 002 → 003 → 006 → 007 → 008,
004 (then 005 once 003 lands), and 009. Slice 001 creates the whole schema
(D-027), so later slices should need no migrations; any that do, and slices
that add bottom-nav tabs (008, 009), touch the same files and merge one at a
time. At most two heavy builds run at once on the build server, and an emulator
run counts as one.

## Current state

Updated 2026-12-01.

- Repo: initialized on `master` by the PM; `origin` is
  `https://github.com/w3irdrobot/damnyou15s.git` (private, empty). Nothing has
  been pushed; every push waits for Alex.
- Done: 002, merged at `b1c230c` (worktrees `002-movement-picker` and
  `002-final-review` can be archived; evidence in `.pm/evidence/002/`).
- Done: 001, merged at `8552d8a`. Its Paseo worktrees (`001-log-a-workout`,
  `001-final-review`) can be archived; evidence is copied to `.pm/evidence/001/`.
- In progress, from `master` at `f2b34ce`, each with a Sonnet slice manager and
  evidence in its worktree's `.pm/evidence/<id>/`:
  - 009 on `slice/009-body-weight` in
    `/home/w3irdrobot/projects/.paseo-worktrees/1bs0ysse/009-body-weight`
    (workspace `wks_70cb5383f2d56cfe`), from `cc04ded`.
  - 004 on `slice/004-survive-and-notify` in
    `/home/w3irdrobot/projects/.paseo-worktrees/1bs0ysse/004-survive-and-notify`
    (workspace `wks_3f8306c291cca454`).
  Both share the one emulator through
  `/home/w3irdrobot/.cache/damnyou15s/emulator.lock`. Do not archive either
  workspace before its branch is merged.
- 004 is in a fix pass after its final review; it rebases onto `master` at
  merge. Its final review worktree is `004-final-review`.
- Next: 003 when 004 merges (critical path), then 012. Two teams at a time.
  The 012 worktree exists already
  (`/home/w3irdrobot/projects/.paseo-worktrees/1bs0ysse/012-signed-release`,
  workspace `wks_6464e7fd3372a01b`) but has no team yet.
- Waiting on Alex: approval for the first push (needed to verify CI). The
  signing setup for 012 is in place (D-028); the first tag push and release
  still need his OK.
- Slice work happens in worktrees under `.worktrees/` in this checkout, merged
  to `master` one slice at a time. PM briefs, evidence, and reports are in the
  git-ignored `.pm/` directory. Do not remove either while a slice is open.
- Implementer and reviewer pool: Claude Opus, Codex Sol, and Maple's
  inkling-2-small, GLM, and DeepSeek. Kimi was removed on 2026-12-01 because it
  is no longer available. Gemini Neon joins once Alex re-authenticates the Antigravity
  provider on this node (it reported "Authentication required" on 2026-12-01).
- Final reviewer: any trusted model the slice team did not use. Claude Fable 5.2
  has done it so far. Alex, 2026-12-02: Fable does not have to be the final
  reviewer, but final review is the only job it may have; never implementer or
  team reviewer.
- Checks only Alex's phone can do are collected below as slices land.

## For Alex to check on the phone

Unverified until Alex tries them on his GrapheneOS phone.

From 001:

- [ ] Install the debug APK and log a real workout: does entry feel fast?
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
- [ ] The notification shows on the lock screen with the movement and set
      count. Fine, or should it be hidden there?

From 002:

- [ ] The picker with your real recents: does the movement you want sit on
      top? Typing on the real keyboard.
