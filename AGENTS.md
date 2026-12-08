# Agent instructions

Damn You, 15s is a native Android app: Kotlin, Jetpack Compose with Material 3,
Room, and Navigation Compose, wired by hand through `AppContainer` (no Hilt).
Read [docs/DESIGN.md](docs/DESIGN.md) and [docs/decisions.md](docs/decisions.md)
before changing behavior, and the slice brief in `docs/slices/` for the work
at hand. The approved frames in `docs/specs/frames/` are the spec for layout
and copy.

## Environment

Everything runs inside the Nix dev shell from `flake.nix`. Do not install a JDK
or Android SDK some other way.

```sh
nix develop                 # interactive shell
nix develop -c <command>    # one command
```

The shell sets `JAVA_HOME`, `ANDROID_HOME` (compile SDK 37.2), and
`DY15_EMULATOR_SDK` (the emulator and the API 35 and API 26 images). Gradle's
caches go to `~/.cache/damnyou15s/gradle` unless `GRADLE_USER_HOME` is already
set, and the AVD and emulator data to `~/.cache/damnyou15s/android`, so neither
lands in the repo.

## Build and check

```sh
nix develop -c ./gradlew assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
nix develop -c ./gradlew check            # ktlint, Android lint, unit and Robolectric tests
nix develop -c ./gradlew ktlintFormat     # apply the formatter
```

Lint and Kotlin warnings fail the build. ktlint uses the `ktlint_official`
style from `.editorconfig`. Shell scripts are checked with
`shellcheck scripts/*.sh` and `shfmt -d scripts/*.sh`, both in the dev shell.

Unit tests live in `app/src/test` and run on the JVM; Room tests use Robolectric
with a real database file. Instrumented tests live in `app/src/androidTest`
and drive the real app.

## Emulator and instrumented tests

```sh
nix develop -c scripts/emulator.sh start   # write the AVD and boot it headless
nix develop -c ./gradlew connectedCheck    # instrumented tests on the running emulator
nix develop -c scripts/emulator.sh stop
```

The default AVD is API 35 and matches the frames: 1170×2532 px at 480 dpi
(390×844 dp), software rendering, gesture navigation, animations off, and no
"isn't responding" dialogs, which a slow emulator shows for its own apps.
`scripts/emulator.sh start 26` boots an API 26 AVD instead, to check the app on
its minimum supported level; it has the same screen but button navigation,
since gesture navigation arrived in API 29. `scripts/emulator.sh start 37`
boots API 37 (Android 17, what Alex's phone runs), where predictive back is
always on; the Back handling is verified there too. Only one emulator runs at
a time.
Each start rewrites the AVD's config and wipes its data. The AndroidX test
orchestrator clears app data between instrumented tests.

The connected test task passes even when it finds no device and runs nothing,
so `checkConnectedTestsRan` runs after it and fails the build unless the result
XML in `app/build/outputs/androidTest-results/connected/debug/` holds at least
one test case. It prints the count it found.

Either emulator uses console port 5556 and appears as `emulator-5556`, so it
never takes 5554 from another project's emulator. It registers with the default
adb server on port 5037, which other projects on the machine share. `stop`
kills only `emulator-5556` and leaves the adb server running; never run
`adb kill-server` here.

The emulator is a heavy job. Check `uptime` and `free -g` before starting it,
and stop it when done.

## Screenshots

With the emulator running and the app installed (`./gradlew installDebug`):

```sh
adb shell am start -n io.github.w3irdrobot.damnyou15s/.MainActivity
adb exec-out screencap -p > screen.png
```

Screenshots are 1170×2532, the 390×844 dp screen at 3x. The frame PNGs are the
same screen at 2x (780×1688), so scale one to compare them side by side.

## Dependencies

Versions are pinned in `gradle/libs.versions.toml`. Gradle verifies every
artifact against `gradle/verification-metadata.xml` (SHA-256 for all, PGP where
the publisher signs) using the keys in `gradle/verification-keyring.keys`.
After adding or upgrading a dependency, regenerate both and review the diff:

```sh
nix develop -c scripts/emulator.sh start
nix develop -c ./gradlew --write-verification-metadata pgp,sha256 --export-keys \
    check assembleDebug assembleDebugAndroidTest connectedCheck ktlintFormat
```

The metadata turns key servers off for normal builds. To fetch a new
publisher's key, remove `<key-servers enabled="false"/>` while regenerating,
then put it back.

The Gradle wrapper pins its distribution by `distributionSha256Sum`. To
upgrade, take the SHA-256 Gradle publishes for the new `-bin.zip`.

## Conventions

- Values are stored in integer canonical units: grams, millimeters, seconds
  (D-004, D-023). Screens show and take them in the lb/kg and mi/km settings
  from `UnitSettings`; a distance movement on the short scale shows ft or m.
  A unit change never rewrites a stored value.
- Numbers, durations, and dates follow the frames (D-025); the helpers are in
  `format/`.
- Room schema version 1 holds the whole data model (D-027). Any later schema
  change needs a migration and a migration test, and the exported JSON in
  `app/schemas/` is checked in.
- Colors, type, spacing, and radii come from `ui/theme/`, which mirrors the
  canvas's tokens. Orange (`Palette.accent`) is only for a screen's one main
  action.
- One concern per commit. Never commit signing keys or keystores.
