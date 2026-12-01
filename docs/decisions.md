# Decisions

Significant accepted choices for the workout log and the reasons behind them.
The design is in [DESIGN.md](DESIGN.md); proposals that are not yet accepted
stay in its open questions.

## D-001 — Native Kotlin with Jetpack Compose and Room

Accepted: 2026-12-01

**Choice:** Build an Android-only app in Kotlin with Compose for UI and Room for
storage.

**Why:** Alex ruled out React Native and was open to Flutter or native. Flutter
only pays for itself if iOS is a real possibility, and it isn't. Native gives
the smallest APK and the most direct access to notifications, foreground
services, and backup.

**Tradeoff:** An iOS version would be a rewrite.

## D-002 — Sets are logged one at a time

Accepted: 2026-12-01

**Choice:** Each set is its own record. A set carries only its numbers: no
warm-up flag, no RPE.

**Why:** Sets within a movement often differ, and per-set data is what makes
records and progression accurate. The alternatives were one "3 × 5 @ 225" line
per movement or a single entry per movement; both lose detail. Extra per-set
fields were declined to keep entry fast.

**Tradeoff:** More taps than a single summary line. If the StrengthLog export
carries warm-up flags or RPE, the import drops them.

## D-003 — Three movement kinds, no bodyweight kind

Accepted: 2026-12-01

**Choice:** Movements are weight × reps, distance (with optional time), or
time. A weight × reps set with no weight is a bodyweight set.

**Why:** Alex needs distance and timed holds, and sees "no added weight" as
bodyweight without needing a category for it. Weighted distance (loaded
carries) was offered and not selected.

**Tradeoff:** A loaded carry can record its distance or its weight, not both.

## D-004 — Canonical storage units with one global display setting

Accepted: 2026-12-01

**Choice:** Store grams, meters, and seconds. One lb/kg setting and one mi/km
setting control display and entry.

**Why:** A fixed unit was the alternative. A setting is cheap now and means
other people installing through Obtainium are not stuck with Alex's units.

**Tradeoff:** Every display and input path goes through conversion.

## D-005 — Bundle free-exercise-db, allow custom movements

Accepted: 2026-12-01

**Choice:** Ship the free-exercise-db exercise names in the APK and let the user
add custom movements.

**Why:** Alex wanted an existing list and said the source and its license terms
don't matter to him. I picked free-exercise-db because it is public domain
(Unlicense) and a single JSON file. wger's larger list is CC-BY-SA, which is
workable but adds obligations for no clear gain. Custom movements are needed
anyway so imported StrengthLog names that don't match have somewhere to go.

**Tradeoff:** The dataset doesn't say how an exercise is measured, so movement
kinds are inferred and will sometimes need correcting.

## D-006 — Records: heaviest weight and most reps at a weight

Accepted: 2026-12-01

**Choice:** A weight × reps set is a PR when it is the heaviest weight ever for
the movement or the most reps ever at that exact weight.

**Why:** No formulas, easy to trust, and it catches progress on days the weight
doesn't go up. Heaviest-only misses rep progress; estimated 1RM is a guess that
degrades at high reps.

**Tradeoff:** A never-before-used light weight counts as a rep record.

Superseded by: D-018

## D-007 — Active workout persists, with an ongoing notification

Accepted: 2026-12-01

**Choice:** Sets save as they are logged. A notification shows the running
workout. The workout stays open until stopped, and the end time is editable.

**Why:** Losing a session to an app kill is the worst failure a log can have.
Auto-stopping after idle was the alternative; Alex preferred explicit control.

**Tradeoff:** Requires a foreground service and the notification permission. A
forgotten Stop leaves a workout running until it is noticed.

## D-008 — Edit and delete anything; no backfilled workouts

Accepted: 2026-12-01

**Choice:** Sets, movements, and workouts can be edited or deleted during the
workout or later from history. There is no flow for creating a past workout.

**Why:** Alex first left editing out. Without it a typo becomes a permanent
false record, so he agreed to editing but not to a backfill screen.

**Tradeoff:** A session he forgot to track cannot be added afterward.

## D-009 — Rest timer auto-starts from one default duration

Accepted: 2026-12-01

**Choice:** Logging a set starts a countdown from a single default in settings,
with +30 s, −30 s, and skip. It vibrates at zero.

**Why:** Per-movement durations add state and UI Alex didn't want; a manual
timer adds a tap to every set.

**Tradeoff:** Squats and curls get the same default rest.

## D-010 — First version extras: notes and the rest timer

Accepted: 2026-12-01

**Choice:** Free-text notes on workouts and on movements within a workout, and
the rest timer. Repeating a past workout is out.

**Why:** Alex builds workouts as he goes, so templates and repeats don't match
how he trains.

**Tradeoff:** Every movement is picked fresh each session; the recents-first
picker is what keeps that quick.

## D-011 — Body weight is a dated log with a chart

Accepted: 2026-12-01

**Choice:** Body weight entries with add, edit, delete, and a line chart. Other
body measurements and Health Connect are out.

**Why:** Weight is the only measurement Alex tracks.

**Tradeoff:** Other measurements in the StrengthLog export are not imported.

## D-012 — StrengthLog import through a file picker with a preview

Accepted: 2026-12-01

**Choice:** An in-app import that previews what it found and which movement
names didn't match before writing anything, and that is safe to re-run.

**Why:** A blind one-shot import hides mismatches until someone goes digging.

**Tradeoff:** More UI than a one-shot import.

## D-013 — Backup: system backup plus a JSON export

Accepted: 2026-12-01

**Choice:** Opt in to Android's backup and device-transfer mechanism, and
provide a manual export to and restore from a single JSON file.

**Why:** Alex asked for system backup integration, since GrapheneOS backs up
Aegis that way, and said a JSON export is fine if that isn't possible. Opting in
is a manifest setting, so the app does both; the export also covers moving
phones.

**Tradeoff:** System backup of this app on GrapheneOS is unverified until Alex
tries a restore.

## D-014 — Movement picker is search plus recents

Accepted: 2026-12-01

**Choice:** A search box with recently and frequently used movements first. No
muscle-group or equipment filters, no favorites.

**Why:** Most picks are movements Alex has done before; recents make those one
tap without anything to curate.

**Tradeoff:** Browsing by muscle group isn't possible.

## D-015 — Signed releases from GitHub Actions on tag, MIT license

Accepted: 2026-12-01

**Choice:** A public GitHub repo under MIT. Pushing a version tag builds a
signed APK in CI and attaches it to a GitHub Release for Obtainium. Alex owns
the keystore and sets it as a repository secret.

**Why:** Alex wants others to install through Obtainium and wants a very
permissive license. Starting with debug builds would force an uninstall, and a
data wipe, when the signing key changed.

**Tradeoff:** The signing key lives in GitHub secrets.

## D-016 — UI is designed in Doop by a separate agent before it is built

Accepted: 2026-12-01

**Choice:** A standalone designer agent, started through Paseo with Doop access,
works with Alex directly from a written brief. Approved frames come back to the
planning agent for slicing.

**Why:** Alex wants the design settled before development and wants to talk to
the designer himself. A subagent of the planning session can't hold its own
conversation with him.

**Tradeoff:** UI slices can't be finalized until frames are approved.

## D-017 — Verification is automated on the server, then a manual smoke test

Accepted: 2026-12-01

**Choice:** Unit and JVM UI tests run on the build server. Alex sideloads the
APK to check what only a phone shows. Wireless adb to his phone was declined.

**Why:** It keeps a debugging channel off his daily driver.

**Tradeoff:** Notifications, vibration, the screen-off timer, and system backup
stay unverified until he tests them.

## D-018 — A PR must beat every earlier set on weight or reps

Accepted: 2026-12-01

Supersedes: D-006

**Choice:** A weight × reps set is a PR only when no earlier set of that
movement matched or beat it on both weight and reps. PR markers are hidden
during a movement's first-ever session.

**Why:** Under D-006, the first time Alex loaded 135 on a lift he normally
works at 225, 135 × 5 would be a record. This rule keeps every real record,
heaviest weight and more reps at a weight included, and drops those. Without
the first-session rule every set of a new movement would be marked.

**Tradeoff:** The rule is a little harder to explain than "most reps at this
weight".

## D-019 — Named "Damn You, 15s", in a private repo until it is ready

Accepted: 2026-12-01

**Choice:** The app is called "Damn You, 15s", after Joey's line in Friends.
The package ID is `io.github.w3irdrobot.damnyou15s`. The repo is
`w3irdrobot/damnyou15s`, created by Alex and kept private until
the app is in good shape, then made public under MIT (D-015).

**Why:** Alex's pick.

**Tradeoff:** Obtainium installs for other people wait until the repo is
public.

## D-020 — Distance and timed sets can be logged without a number

Accepted: 2026-12-01

**Choice:** A distance or timed set may be logged with its distance and time
left blank. It shows as done, counts as a set, and is left out of records and
the progression chart. The StrengthLog import keeps such sets instead of
skipping them.

**Why:** Alex logs things like walking lunges "floor, down and back" where the
distance is unknown and irrelevant. I had planned to skip the 16 imported sets
with zero distance or time as empty; he pointed out they are real sets.

**Tradeoff:** Movements logged this way have no progression to chart.

## D-021 — StrengthLog import mapping

Accepted: 2026-12-01

**Choice:** The mapping in the design's import section: supersets, rounds, and
EMOM sets are regrouped by exercise within a workout; warm-up sets import as
ordinary sets; the workout title goes into the workout note; bodyweight sets
take the added weight when above zero; the weight unit is asked at import time;
readiness ratings and calories are dropped. Only `bodyweight` rows are taken
from the measurements file.

**Why:** The export has one row per set and no IDs
([spec](specs/strengthlog-export.md)), and this app has no supersets, warm-up
flag, or workout names to map them onto (D-002).

**Tradeoff:** The order in which superset exercises were alternated is lost.

## D-022 — The approved UI design

Accepted: 2026-12-01

**Choice:** The 42 frames Alex approved on the Doop canvas are the UI, indexed
in [specs/ui-handoff.md](specs/ui-handoff.md). The choices he made along the
way: his Kestrel palette; a subtle PR marker and a compact rest bar; the active
workout as a focused screen with no tab bar; four tabs with Settings behind a
gear; type-in number fields with no steppers; swipe left to delete a set with
Undo; a picker that opens on recents with the keyboard closed; and only the
single heaviest (or longest) record on a movement's page.

**Why:** Alex worked through the screens with the designer. He rejected the
first black-and-yellow direction as generic and preferred the quieter option
wherever one was offered.

**Tradeoff:** Bundled fonts and several custom components instead of stock
Material 3. Rep records are marked on sets but not listed anywhere.

## D-023 — Distance movements can use a short unit

Accepted: 2026-12-01

**Choice:** Each distance movement is either long (mi or km) or short (ft or
m), following the global distance setting. Tapping the unit in the distance
field switches it; the movement remembers the choice and shows all its sets,
its record, and its chart in that unit. Distance is stored in integer
millimeters, refining D-004's meters, because 40 ft is 12.192 m and whole
meters would redisplay it as 39 ft.

**Why:** Alex wants smaller distances available, for things like sled pushes,
though he does little distance work. The mechanism is the planning agent's:
a per-movement scale keeps a movement's history in one unit and needs no new
screen. Per-set units and a separate "short distance" movement kind were the
alternatives; the first makes a movement's history mixed, the second adds a
fourth kind.

**Tradeoff:** The approved frames show mi only and do not draw the tappable
unit. A movement cannot mix a mile run and a 40 ft carry in one history.
