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

1. [001 — Start a workout, log sets, stop, and see it in history](001-log-a-workout.md) — in progress.
2. [002 — Pick movements from the bundled list, and add custom ones](002-movement-picker.md) — planned; depends on 001.
3. [003 — Log distance and timed movements, and choose units](003-distance-time-units.md) — planned; depends on 002.
4. [004 — The active workout survives an app kill and shows a notification](004-survive-and-notify.md) — planned; depends on 001.
5. [005 — Rest timer](005-rest-timer.md) — planned; depends on 003, 004.
6. [006 — Edit and delete sets, movements, and workouts; add notes](006-edit-delete-notes.md) — planned; depends on 003.
7. [007 — PR markers](007-records.md) — planned; depends on 003, 006.
8. [008 — See a movement's progression](008-movement-progress.md) — planned; depends on 002, 007.
9. [009 — Track body weight](009-body-weight.md) — planned; depends on 001.
10. [010 — Export, restore, and system backup](010-export-restore-backup.md) — planned; depends on 006, 009.
11. [011 — Import from StrengthLog](011-strengthlog-import.md) — planned; depends on 002, 003, 009.
12. [012 — Signed releases on GitHub for Obtainium](012-signed-release.md) — planned; depends on 001; blocked on Alex setting up the signing secrets (D-028).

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
- In progress: 001, on branch `slice/001-log-a-workout` in the Paseo worktree
  `/home/w3irdrobot/projects/.paseo-worktrees/1bs0ysse/001-log-a-workout`
  (workspace `wks_b0a5490cc966907b`), from `master` at 38b90c9. A Sonnet
  slice manager runs the team; its evidence is in that worktree's `.pm/`.
  Do not archive the workspace before the branch is merged.
- Waiting on Alex: the keystore in Bitwarden Secrets Manager plus
  `BW_ACCESS_TOKEN` and the two secret-ID variables on the repo (012, D-028),
  and approval for the first push (needed to verify CI).
- Slice work happens in worktrees under `.worktrees/` in this checkout, merged
  to `master` one slice at a time. PM briefs, evidence, and reports are in the
  git-ignored `.pm/` directory. Do not remove either while a slice is open.
- Implementer and reviewer pool: Claude Opus, Codex Sol, and Maple's
  inkling-2-small, kimi-k3-1-pro, GLM, and DeepSeek.
- Checks only Alex's phone can do are collected below as slices land.

## For Alex to check on the phone

None yet.
