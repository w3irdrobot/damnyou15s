# Design brief: Damn You, 15s

For the designer working with Alex in Doop. The product and technical context is
in [DESIGN.md](DESIGN.md); the choices already made are in
[decisions.md](decisions.md). Treat those as settled and design within them. If
a screen seems to need something they rule out, raise it with Alex instead of
designing around it.

## What this is

The app is called "Damn You, 15s", after Joey's line in Friends when he's
stuck lifting the 15 lb dumbbells. The name is a joke; the app itself should
stay plain. A personal Android app for logging lifting sessions as they happen. Alex is
replacing StrengthLog because it is cluttered with things he doesn't use. He
describes his needs as "pretty basic" and wants the UI "simple and clean".

He does not plan workouts. He starts one, picks a movement, lifts, logs the set,
and picks the next movement. The phone is in one hand, between sets, in a gym.
The design should make logging a set take as few taps as possible, with large
targets and numbers that are readable at arm's length.

## Constraints

- Android phone, portrait. Built with Jetpack Compose and Material 3, so lean
  on components and patterns Material 3 already has. Custom controls are fine
  where they make set entry faster.
- Dark mode only. One theme.
- No onboarding, accounts, social features, exercise images, or instructions.
- Text and color choices should hold up to WCAG AA contrast on the dark theme.

## Screens and states

The navigation structure is yours to propose. The app needs to reach four
places quickly: the workout (start or resume), history, movements, and body
weight, plus settings somewhere less prominent.

**Home / start.** With no active workout: a clear Start action. With one
running: an obvious way back into it.

**Active workout.** The main screen of the app.
- Elapsed time and a Stop action that is hard to hit by accident.
- The movements added so far, in order, each with its logged sets.
- Add movement.
- Per movement: what was done last session, shown where it helps choose today's
  numbers; set entry; an optional note.
- Set entry has three shapes depending on the movement: weight and reps (weight
  may be left empty for bodyweight), distance with optional time, or time only.
  Repeating the previous set should be nearly free. Distance and time may
  both be left blank: the set is then just "done" (walking lunges down the
  floor and back, distance unknown) and needs a way to display that.
- A PR marker on a set the moment it is logged. This is the one place the app
  gets to celebrate; it should be noticeable without being obnoxious.
- Rest timer: starts when a set is logged, shows the countdown, offers +30 s,
  −30 s, and skip. It needs to be visible without covering set entry.
- Editing and deleting a logged set, and removing a movement.
- A workout-level note.
- Empty state: a workout just started, with nothing in it.

**Movement picker.** Search over roughly 800 names with recently and frequently
used movements first. A way to create a custom movement (name and kind) when
search finds nothing.

**Stop / summary.** What was done and which PRs were hit.

**History.** Past workouts, newest first: date, duration, and enough of a
summary to recognize the session. Empty state.

**Workout detail.** A past workout's movements, sets, notes, and PR markers,
with edit and delete for sets, movements, the workout, and its start and end
times.

**Movements.** The list, searchable, leading to a movement's page.

**Movement detail.** A line chart of the top set per session over time, the
current records, and the past sessions with their sets. Variants for the
distance and time kinds. Empty state for a movement never logged.

**Body weight.** A line chart and the dated entries; add, edit, delete. Empty
state.

**Settings.** Weight unit (lb/kg), distance unit (mi/km), default rest
duration, import from StrengthLog, export to JSON, restore from JSON.

**StrengthLog import.** Pick a file, then a preview: counts of workouts, sets,
and body weight entries found, and the movement names that didn't match the
built-in list and will be created as custom movements. Confirm, progress, done,
and a failure state for a file it can't read.

**Workout notification.** The ongoing notification's content: elapsed time, and
the rest countdown when one is running. Android controls most of its look; the
design decision is what it says.

## Deliverables

- Design tokens for the dark theme: color, type, spacing, shape.
- The small component set the screens are built from.
- A frame for each screen above, including the listed states.
- Frames marked ready for dev by Alex are the handoff. Note anything in a frame
  that departs from stock Material 3 behavior so it can be planned for.

## Open with Alex

- How loud the PR moment should be.
- Whether the rest timer earns a full-screen presence or stays a compact bar.
