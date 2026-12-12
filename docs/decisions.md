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

Refined by: D-023 (distance is stored in millimeters)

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

Refined by: D-019 (the repo stays private until the app is ready), D-028 (the
signing key lives in Bitwarden Secrets Manager, not GitHub secrets)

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
unit. A blank distance field therefore shows its unit beside the dash ("— mi",
"— ft") where frame `kphmOL4KHn` draws the dash alone, so there is something
to tap (slice 003, PM call). A movement cannot mix a mile run and a 40 ft carry in one history.

## D-024 — The notification shows its clocks in the text, as drawn

Accepted: 2026-12-01

**Choice:** The ongoing notification's title and text are exactly what frame
`toAWRHGvVU` shows: "Workout 42:18" over "Bench Press, 3 sets"; during rest,
"Rest 1:42" over "Workout 42:18 · Bench Press, 3 sets" with −30 s, +30 s, and
Skip; "Rest over"; and "Workout 0:07" over "No movements yet". The foreground
service rewrites the text once a second while the screen is on and refreshes it
when the screen comes back on. The header line is Android's own.

**Why:** Slice 004 planned to use the notification chronometer, which Android
only draws in the header, so neither the titles nor two clocks at once could
match the approved frame. Alex chose the frame.

**Tradeoff:** A per-second update loop in the service instead of the system
chronometer.

## D-025 — Number, duration, and date formats

Accepted: 2026-12-01

**Choice:** Numbers are formatted the way the frames show them, trailing zeros
included: a whole weight reads "225 lb" and a fractional one "184.6 lb", while
a long-scale distance always shows at least one decimal ("1.0 mi", "0.5 mi",
"1.25 mi"). Short-scale distances (ft or m, D-023) are not drawn and show whole
numbers ("40 ft"). Durations round to the nearest minute ("1 hr 3 min" for
1:02:44). A time range names AM or PM once when both ends share it ("5:32 to
6:35 PM"). A last-done date reads "Today", then the weekday within the past
week, then "Nov 26", with the year added when it is not the current one.

**Why:** The frames disagree with each other in places (the same 1:02:44
workout reads "1 hr 2 min" in one frame and "1 hr 3 min" in three), and slice
003 asked for "1 mi" where the frames show "1.0 mi". Alex: keep the trailing
zeros, because the frame shows them. The rest were the PM's proposals, which
Alex did not object to.

**Tradeoff:** None worth noting; these only need to be consistent.

## D-026 — Calls on what the approved frames leave open

Accepted: 2026-12-01

**Choice:**

- Tapping a collapsed movement card in the active workout reopens that movement
  so another set can be logged to it (slice 001).
- A movement page's session list carries no PR tags, as drawn in `ZZ6JoBCM8U`.
  The Heaviest (or longest) record line is the page's only record marker.
- The StrengthLog import gives a custom distance movement the short scale when
  its rows came from the `distanceFT` column.
- Removing a movement offers Undo in a snackbar, like deleting a set, instead
  of a confirmation.
- A body weight entry keeps a timestamp: a new entry takes the current time and
  an edit keeps the original time of day. Delete shows only when editing.
- The restore confirmation's copy names body weight along with workouts,
  movements, and settings, since the dialog already counts body weight entries.
- Custom movement names are stored as typed, not title-cased.
- Screens the frames do not draw (the notification permission rationale, the
  duplicate-name message, the end-before-start error, export and bad-file
  messages, the measurements-file done screen, a distance movement's page with
  data) are built from the existing components and noted in each slice's
  results.

Added during slice 001 (PM calls, listed for Alex):

- A movement added with no sets stays in the finished workout as "0 sets", and
  a workout finished with nothing logged is kept in History.
- Every tap on a number field selects its whole value, even when the field
  already has focus, so a tap cannot place the cursor inside a value.
- Copy that promises a later slice's feature is left out until that slice.
- An invalid number field shows a short line of text under it in the danger
  color. The danger and focus colors are too close to tell apart on their own,
  and the frames do not draw an error state. Alex agreed to fix it without
  changing the palette.

Added during slice 002 (PM calls):

- Custom movement names keep the user's letter case but are trimmed of leading
  and trailing spaces.
- The picker offers "Create" only when nothing matches, as drawn in
  `ZrezHVGpEt`.
- Kinds come from the dataset's category, with holds overridden to time; the
  two "Isometric Neck Exercise" entries are holds. Cardio machines and rope
  jumping stay distance, which can be logged with time alone.
- A movement added to the workout before any set is logged ranks in recents by
  when it was added.
- The create sheet's line "You can change this until the first set is logged."
  waits for slice 008, which adds changing a kind.

Added during slice 004 (Alex, 2026-12-02): the workout notification shows its
full text on the lock screen.

Added during slice 009 (PM calls):

- Deleting a body weight entry offers Undo in a snackbar, like deleting a set.
- A body weight entry cannot be dated in the future.
- The entry sheet's Delete button uses the color the frame draws.
Added during slice 006 (PM calls):

- Undo after removing a movement that was added again keeps both notes, the
  removed one first.
- An Undo offer that disappears on Back or a second delete is accepted; nothing
  the user did not delete is ever deleted.
Added during slice 011 (PM calls):

- The import never changes an existing movement's kind. When an imported name
  matches a movement of a different kind, those rows go to a custom movement
  named "<Name> (timed)", "(distance)", or "(weight)" of the right kind, reused
  on later imports and listed in the preview. Alex: Flutter Kicks stays
  weight × reps (StrengthLog logged it timed).
- Imported body weight entries keep their source timestamps; the
  no-future-date rule applies to manual entry only.

Added during slice 007:

- Alex, 2026-12-07: a bodyweight set (no added weight) counts as 0 added
  weight and competes with weighted sets under D-018, so bodyweight × 5 is not
  a PR after 25 lb × 8, but bodyweight × 9 would be.
- PM call: a movement's PR markers stay hidden until the first session that
  has a number for it, which acts like the first session (D-018). An all-"Done"
  first session (D-020), common in imported history, doesn't make the next
  numbered set a record.

- Double taps are handled by one app-wide rule rather than per-widget guards:
  after a tap that changes what is on screen, taps are ignored for about
  400 ms everywhere, so a second tap cannot land on whatever appeared under
  the finger (the final review found extra sets logged through Undo and menu
  items). Log also keeps its own one-second rule from slice 001.
- The Stop dialog is not dismissed by a tap outside it.
- Amended 2026-12-08 (Alex): two very fast Back presses are not guarded; the
  key-based guard never ran on Android 16+ and the case is too obscure to hold
  releases for.
- API 35 gates device tests; API 26 runs targeted checks. Two fast system Backs
  from the picker exit the app on API 26 (no data lost).

- A new body weight entry is stamped when it is saved, and no entry can be
  saved with a time after now. Whole body weights read without a decimal
  ("200 lb"), as D-025 says for weights.

Added during slice 008 (PM calls):

- A movement's kind can't change while a pending Undo could bring its sets
  back; its kind selector stays hidden until the offer ends. A restore is
  always exact, never partial. The distance scale never blocks a restore.
- A Logged row's date is the latest finished workout in which the movement has
  at least one set. A movement only added to a workout still ranks in picker
  recents (slice 002), but doesn't move its Logged date.
- A movement with both bodyweight and weighted sets charts added weight, and
  its header reads "0 lb" when the latest session was bodyweight only (D-018,
  the slice 007 addendum).
- The "nothing to chart" note keeps the frame's copy ("without a distance or
  time"), even for a distance movement logged with time only.

**Why:** A frame sweep before slice 001 found these gaps and
contradictions; leaving them to each builder would get them decided several
different ways. Proposed by the PM, and Alex did not object.

**Tradeoff:** Undrawn screens were not reviewed visually by Alex.

## D-027 — How the build starts

Accepted: 2026-12-01

**Choice:** Slice 001 creates the whole data model from the design as Room
schema version 1, including the distance scale, notes, and the BodyWeight
table, so later slices do not each add a migration. Migrations, each with a
migration test, start with the first schema change after that. Gradle's
built-in dependency verification records a SHA-256, and a PGP signature where
the publisher signs, for every downloaded artifact. The approved frames are
snapshotted into `docs/specs/frames/` as the canvas's own 2x PNG renders; exact
values still come from the live canvas. Each slice
builds only its own scope; frame elements that belong to later slices are left
out, and screenshot comparison judges only what is in scope. The "Last time"
line moves from slice 008 to slice 003.

**Why:** No user data exists before the first release, so early migrations
only make the parallel tracks collide on schema versions. Verification covers
every library jar, not just the Gradle distribution. The snapshot gives
builders without Doop access, and screenshot comparisons, a fixed reference.
"Last time" appears in about twelve active-workout frames and needs only past
sets, so it belongs early. Alex agreed to the schema and "Last time" changes on
2026-12-01. He asked whether dependency verification is built in (it is) and
whether a local frame export already existed (it did not); the PM added both
on that basis. Alex then confirmed dependency verification.

**Tradeoff:** Tables exist before the screens that use them.

## D-028 — CI secrets come from Bitwarden Secrets Manager

Accepted: 2026-12-01

Refines: D-015

**Choice:** The release keystore and its password live in Bitwarden Secrets
Manager, in a project of their own. A machine account with read-only access to
that project has an access token, and that token is the only signing-related
value stored in GitHub, as the Actions secret `BW_ACCESS_TOKEN`. The release
workflow fetches the two secrets with `bitwarden/sm-action`, pinned by commit
SHA. The secrets' IDs are GitHub Actions variables, not secrets. The key alias
is `damnyou15s`, written in the workflow, and the key password is the keystore
password, as PKCS12 requires.

**Why:** Alex's preference: he manages secrets in Bitwarden. The keystore stays
out of GitHub's storage, and Bitwarden gives one place to audit and rotate.

**Tradeoff:** GitHub still holds a token that can read the keystore, and the
runner still sees the decrypted key while signing, so the trust in GitHub is
narrower but not gone. Bitwarden's docs state no maximum length for a secret
value, so Alex confirms the base64 keystore round-trips intact before the
first release.

Amended 2026-12-04 (Alex): the workflow fetches the two secrets with the `bws`
CLI from the flake's pinned nixpkgs (2.1.0, hash-verified through
`flake.lock`), not `bitwarden/sm-action`. Slice 012's review found that the
action, though pinned by commit, downloads its binary at run time with no hash
check and runs it with `BW_ACCESS_TOKEN`. Token, machine account, and secret-ID
variables are unchanged.

## D-029 — The workout service is a `specialUse` foreground service

Accepted: 2026-12-02

**Choice:** The foreground service that owns the workout notification declares
the `specialUse` type with `FOREGROUND_SERVICE_SPECIAL_USE` and a subtype
property describing ongoing tracking of an active workout.

**Why:** Slice 004 compared the types Android 14 and later require. `health`
needs a body-sensor or high-sampling-rate permission the app does not use;
`dataSync` is time-capped on Android 15 and cannot start after
`BOOT_COMPLETED`; `shortService` lasts about three minutes. `specialUse` has no
runtime prerequisites, and a real reboot on the API 35 emulator restarted the
service with the workout open.

**Tradeoff:** Publishing on Google Play would need a special-use declaration in
the Play Console. The app ships as an APK, so that does not apply today.

## D-030 — The picker offers Create whenever no name matches exactly

Accepted: 2026-12-02

**Choice:** Below the search results, the movement picker shows a quiet
`Create "<typed name>"` row whenever no movement has exactly the typed name
(case and inner spacing ignored), not only when nothing matches at all. The
no-match state in `ZrezHVGpEt` is unchanged.

**Why:** The bundled list has no plain "Bench Press", "Back Squat", or "Dips";
"bench press" matches 21 variants, so the custom movement Alex would name that
way could not be created, and the StrengthLog import would later create it
anyway, splitting his bench history. Alex chose the row on 2026-12-02.

**Tradeoff:** A row the approved search frame (`36YyvqoEu9`) does not draw.

## D-031 — Feedback from the first install

Accepted: 2026-12-04

**Choice:** From Alex's first use of v0.1.0:

- Screen changes are immediate or nearly so. Navigation Compose's default
  crossfade (about 700 ms) is replaced: switching tabs has no animation, and
  pushing or popping a screen uses a fade of at most 150 ms.
- Workouts in the History list and entries on the Body tab can be swiped left
  to delete, with an Undo snackbar, the same way sets are. Deleting a workout
  from its detail menu keeps its confirmation (D-022).

**Why:** Alex found the transitions slow and wanted swipe to delete wherever a
list of his records appears.

**Tradeoff:** A swipe deletes a whole workout with only Undo as a safety net;
the snackbar offer is the protection, as it is for sets.

## D-032 — A designer agent makes the logo and launcher icon

Accepted: 2026-12-04

**Choice:** A designer agent (Claude Opus 5.5 in Paseo) works with Alex
directly on a new "Logo" page of the Doop canvas: three directions, then
iteration until Alex approves one. It delivers SVGs for an Android adaptive
icon (foreground inside the 66 dp safe zone, background, monochrome for themed
icons) and the full logo. The PM builds them into the app.

**Why:** Alex finds the current icon generic and wants something fun but not
over the top that stands out on the home screen. He chose the designer route,
as with the UI (D-016).

**Tradeoff:** None worth noting.

## D-033 — The rest timer fires from an exact alarm

Accepted: 2026-12-05

**Choice:** The workout service stores the rest's absolute end time and arms
one exact allow-while-idle `RTC_WAKEUP` alarm per workout, replaced on every
change and cancelled before the stored rest is cleared. The alarm goes to a
broadcast receiver that acts only if the stored rest still matches it. While
the screen is on, the service's one-second ticker is a second path to the same
expiry. Permissions: `USE_EXACT_ALARM` on API 33+, `SCHEDULE_EXACT_ALARM` up
to API 32, an inexact alarm if neither is granted. When the app is cold-started
by an alarm, it reposts its notification from the stored state.

**Why:** Slice 005 needed a vibration at zero with the screen off (D-009).
A coroutine timer stops when the CPU sleeps, inexact alarms can be late,
`setAlarmClock` shows alarm UI, and WorkManager or a Handler is not exact.
Reviews found stale alarms across process death, so the receiver verifies
before acting.

**Tradeoff:** `USE_EXACT_ALARM` is restricted for Play apps; this app is
sideloaded. Firing with the screen off is unverified until Alex's phone.

## D-034 — Feedback from v0.2.0

Accepted: 2026-12-07

**Choice:** From Alex's use of v0.2.0:

- Swiping a row left (sets, History workouts, Body entries) reveals a Delete
  button; tapping it deletes. A swipe alone deletes nothing. The Undo snackbar
  stays after the tap. This replaces "swipe left to delete" in D-022 and D-031.
- Every Undo snackbar disappears after a few seconds measured by the clock,
  whether or not its screen is showing, and its offer ends with it.
- Moving between screens must not repaint or shift content before the change
  (seen on Start workout, Back to workout, and Settings), and one Back press
  from the active workout returns to the previous screen.

**Why:** Alex found the snackbar lingered about ten seconds and only counted
down on History, a swipe deleted too easily, screens jittered while the bottom
bar and header came and went, and Back took two presses from the workout.

**Tradeoff:** Deleting takes a swipe and a tap instead of a swipe.

## D-035 — Feedback from v0.4.0

Accepted: 2026-12-09

**Choice:** From Alex's use of v0.4.0:

- The Default rest sheet accepts bare seconds from 60 to 99 when no hours or
  minutes are entered (`60` saves as `1:00`, `90` as `1:30`). Set duration
  fields keep the 59-second cap.
- When a rest timer reaches zero, the service also posts a dismissible local
  notification on a separate `IMPORTANCE_HIGH` channel (`rest_over`, "Rest
  timer") with sound and channel vibration off so Android shows a heads-up
  banner while `RestVibrator` keeps delivering the single alarm-usage buzz. It
  clears automatically when tapped, when the next set starts a new rest, when
  rest is skipped, or when the workout ends. No network permission or ntfy.
- `MainActivity` sets `FLAG_KEEP_SCREEN_ON` so the screen stays awake while the
  app is visible and unlocked, letting Android sleep it normally once
  backgrounded or locked.

**Why:** Typing `60` for a one-minute default rest is natural, the low-importance
ongoing notification only vibrated without popping up a visible alert, and the
screen should not dim out mid-workout while the app is open.

**Tradeoff:** Two notifications exist briefly between rest-over and the next
set (the ongoing tracker in the silent section and the dismissible heads-up
alert).

## D-036 — Rename custom movements; a countdown timer for timed sets

Accepted: 2026-12-10

**Choice:** Two additions Alex asked for after v0.4.0:

- A movement Alex created can be renamed from its movement page: the top
  bar's menu has Rename, which opens a sheet laid out like the create sheet.
  The new name is normalized and checked against every other movement the
  way creating one is; changing only its own case is allowed. Built-in
  movements keep their names and have no menu.
- A timed set has a countdown, like the Clock app's timer (frames
  `Co5BqqvqPe`, `AC9VW3BUo4`, `KjG623pjb9`, `jWtAwaU-kM`). A tonal Start
  beside the Time field counts down from the field's value and is disabled
  while the field is blank or invalid. Starting it ends any running rest.
  While it counts, the card shows the time left of the target over a draining
  bar, with Pause (Resume once paused) and Done; Done before zero stops it
  and puts the time actually held in the Time field (shown time left and
  time held always add up to the target). At zero the phone plays its alarm
  sound on the alarm stream, looped, with a repeating vibration, until
  Silence, logging the set, swiping the alert away, or a minute passes. The
  workout notification shows "Plank 1:12" with Pause and Done while it
  counts, "Plank 1:12 paused" with Resume and Done while paused, and at zero
  a high-importance alert (`hold_over`, "Timed set timer") reads "Plank ·
  time's up" over "1:45 held. Tap to log set 3." with Silence.
- The countdown is owned like the rest timer (D-033): the service is its only
  writer, it is stored in the rest timer's DataStore file under its own keys,
  and an exact alarm wakes the service at zero with the screen off. A hold
  stored as ringing that no running service is ringing for (the service
  died mid-ring) is cleared rather than shown.

**Why:** Alex wanted to fix the names of movements he made (typos, better
names) and to time planks and hangs without a second app. He asked for a
noise as well as a buzz at zero, "kinda like the timer in the clock app", and
approved the frames on 2026-12-10. Built-in names stay fixed so the
StrengthLog import keeps matching them. Done names what the button does
without a second "Stop" beside the workout's Stop.

**Tradeoff:** The alarm sound plays even with the ringer on silent, as the
Clock app's does. Sound and the screen-off alarm are unverified until Alex's
phone.

## D-037 — Drop sets and supersets

Accepted: 2026-12-12

**Choice:** Two additions Alex asked for, changing D-002 (a set carries only
its numbers) and D-021 (no supersets):

- A set has a type, normal or drop. A drop is its own numbered set of a
  weight × reps movement, logged with **Log as drop** under Log set or tagged
  afterward with a **Drop set** switch in the edit sheet. It counts in set
  totals and competes for records like any set (D-018 unchanged). The rest
  timer starts after it as after any set. Set lines write ` → ` before a drop:
  `225 × 8 → 185 × 6 → 135 × 9`.
- Movements in a workout can be linked into a superset. **Add superset
  movement** in a card's menu opens the picker and puts the pick right under
  that card, linked; a third movement works the same way. **Remove from
  superset** unlinks one. Logging a set on any member but the last starts no
  rest, ends a running one, and opens the next member; logging the last
  member starts the rest and opens the first. The active workout and the
  history detail screen show a "Superset" label and a rail joining the cards.
- A superset is two or more neighboring movements sharing a group number,
  worked out each time it is needed. Nothing is stored beyond the number.
- This is Room schema version 2, the first migration, and backup format
  version 2. Version 1 databases upgrade in place and version 1 backups still
  restore.
- Frames `7jXyhY1BgM`, `e3WsR8juFS`, `uieEspyywJ`, `raip-pYyKg`, and
  `NkuXj2X1uZ`.

**Why:** 218 of the 1,339 rows in Alex's StrengthLog export are superset
rows, and logging one here meant tapping between two unrelated cards with the
rest timer going off mid-round. Drops read in history as ordinary sets with
full rest. He was offered warm-up and to-failure flags too and picked these
two. He chose tagged ordinary sets over one set holding several weights, the
second button over a toggle, counting drops like any set, and adding from the
card's menu over linking cards after the fact, and he approved the frames on
2026-12-12.

**Tradeoff:** "3 sets" can mean one working set and two drops. The rest bar
runs for a few seconds between drops, since the app can't know another is
coming. Superset markers on history already imported from StrengthLog stay
lost: the export doesn't say which rows go together. The upgrade on Alex's
real database is unverified until his phone runs it; an export beforehand is
the fallback.

**Built:** Choices made while building it, 2026-12-12:

- Logging a set on a superset member that is not last also silences a
  ringing timed-set countdown, as logging the set does elsewhere (D-036).
- The gap under the "Superset" label is 9dp, not 4dp, because the frames put
  the first card about 21.5dp below the rail's top. The frames win over the
  design table.
- The picker creates a custom movement and then adds it in two writes. An
  interruption between them can leave an unused movement in the catalog but
  never wrong workout data.
- A superset is drawn as one list item, so forming or breaking one resets
  swipe state on its cards.
- The upgrade was checked on the API 35 emulator: a build of master seeded
  through the UI, then this build installed over it with `adb install -r`,
  kept every row, and a version 1 backup restored unchanged.
