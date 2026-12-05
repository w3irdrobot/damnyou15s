---
id: "014"
status: in_progress
depends_on: ["001"]
blockers: []
---

# 014 — The new launcher icon and logo

## Outcome

The app shows Alex's approved "Stamped 15" icon on the home screen, including
as a themed icon on Android 13+, and the README shows the logo.

## Scope

Adaptive launcher icon (foreground, background, monochrome), legacy icons for
API 26–25 fallbacks where needed, the notification small icon if it should
match, and the README logo. No other UI change.

## Dependencies and decisions

Depends on 001. Decision D-032. Source SVGs are in
[../brand/](../brand/README.md); convert them faithfully to Android vector
drawables (`mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`
with `<monochrome>`), keeping exact colors and paths. Remove the old generic
icon resources.

## Implementation plan

1. Convert the three icon SVGs to vector drawables; wire the adaptive icon and
   the round icon.
1. Check whether the notification's small icon (slice 004's white dumbbell)
   should become a one-color silhouette of the new mark; if so, derive it from
   the monochrome layer.
1. Add `logo.svg` to the README.

## Acceptance criteria

- [ ] On the API 35 emulator the launcher shows the new icon, in the default
      shape and with themed icons on; screenshots of both.
- [ ] On the API 26 emulator the icon shows correctly.
- [ ] The vector drawables render the same shapes and colors as the SVGs
      (side-by-side screenshot against the canvas frame).
- [ ] The old icon resources are gone; `check` is clean; one concern per
      commit.

## Validation plan

`nix develop -c ./gradlew check`; launcher screenshots on API 35 and API 26.

## Results

Not started.
