---
id: "001"
status: planned
depends_on: []
blockers: []
os: linux
workload: heavy
---

# 001 — An upgrade keeps every row, and backups carry set type and superset group

## Outcome

The app's database and backup file can hold a set's type and a movement's
superset group. Installing this build over a version 1 database keeps every
row exactly as it was, and a backup exported by an earlier build still
restores. No screen changes yet.

## Scope

The data half of [the design](../design.md): its "Data" and "Backup file"
sections, and the "Boundaries and trust" promise that upgrading loses nothing.

Included:

- `SetType` (`NORMAL`, `DROP`) and `SetEntry.type`, not null, default
  `NORMAL`.
- `WorkoutMovement.supersetGroup`, a nullable integer.
- Room schema version 2 with a migration from version 1.
- Backup format version 2: written by export, and versions 1 and 2 read by
  restore.
- [docs/specs/backup-format.md](../../../specs/backup-format.md) updated to
  describe version 2 and what restoring a version 1 file does.

Left to later tickets: every screen, the drop button and switch (002), and
all superset behavior (003). After this ticket nothing in the app writes
`DROP` or a group number; only a restored file can bring them in, and the
screens ignore them.

The StrengthLog importer is unchanged. Its rows take the defaults.

## Dependencies and decisions

No earlier ticket. Decisions: D-037 (this feature), D-027 (every schema change
after version 1 needs a migration and a migration test, and the exported
schema JSON is checked in), D-013 (the JSON export).

## Implementation plan

Likely files, under
`app/src/main/kotlin/io/github/w3irdrobot/damnyou15s/`:

- `data/SetEntry.kt`: `SetType` and the `type` column. Room stores an enum by
  name, as it already does for `MovementKind`. Declare the column default
  (`@ColumnInfo(defaultValue = "NORMAL")`) so a fresh install and a migrated
  database have the same schema.
- `data/WorkoutMovement.kt`: `supersetGroup: Int? = null`.
- `data/AppDatabase.kt`: version 2, and a migration from 1 registered in
  `open`. The migration is two `ALTER TABLE ... ADD COLUMN` statements and
  touches no existing value. A written `Migration` keeps the SQL in view; a
  Room auto-migration is fine too if the test below passes.
- `app/schemas/io.github.w3irdrobot.damnyou15s.data.AppDatabase/2.json`:
  written by the build (`room { schemaDirectory(...) }` in
  `app/build.gradle.kts`). Check it in. Leave `1.json` as it is.
- `data/backup/BackupFile.kt`, `BackupCodec.kt`, `BackupRepository.kt`, and
  `BackupDao.kt` if it maps rows: `BackupSet.type`,
  `BackupWorkoutMovement.supersetGroup`, `BACKUP_VERSION = 2`, and a read path
  for version 1. The codec already reads `version` before decoding the rest,
  which is where the two shapes split.

Steps:

1. Before changing anything, capture a version 1 backup from the real
   exporter for use as a test fixture: run the existing export code over a
   small database that has at least one row in every table, and save the
   output under `app/src/test/resources/backup/` (proposed). Do not write the
   fixture by hand.
2. Add the columns, bump the version, write the migration, build, and check
   in `2.json`.
3. Write the migration test (proposed:
   `app/src/test/kotlin/.../data/MigrationTest.kt`, Robolectric, a real
   database file like the other Room tests). Build the version 1 database from
   the create statements inside the checked-in `1.json`, so the test starts
   from the real version 1 schema. `androidx.room:room-testing` is not a
   dependency today; adding it means regenerating
   `gradle/verification-metadata.xml` as AGENTS.md describes, so building the
   database from `1.json` directly is the lighter path.
4. Update `ExportedSchemaTest` for version 2 and the two new columns.
5. Move the backup to version 2 and add the version 1 read path, with tests
   in `BackupRepositoryTest`.
6. Update `docs/specs/backup-format.md`.

## Acceptance criteria

- [ ] `app/schemas/io.github.w3irdrobot.damnyou15s.data.AppDatabase/2.json`
      is checked in and matches what the build writes (a rebuild leaves
      `git status` clean). `1.json` has no diff.
- [ ] `ExportedSchemaTest` asserts schema version 2, `SetEntry.type`, and
      `WorkoutMovement.supersetGroup`.
- [ ] A migration test creates a version 1 database from the create
      statements in the checked-in `1.json`, inserts at least one row into
      each of the five tables (including a set with every value column
      filled, a set with all four value columns null, a workout with no end
      time, and a movement entry with a note), opens it through `AppDatabase`
      with the migration, and finds every row equal to what was inserted,
      column for column, with every set's type `NORMAL` and every
      `supersetGroup` null.
- [ ] That open passes Room's own schema check, so the migrated schema is
      the version 2 schema.
- [ ] No destructive fallback exists: `grep -rn "fallbackToDestructive"
      app/src/main` prints nothing.
- [ ] Export writes `"version": 2`, with `type` on every set and
      `supersetGroup` on every workout movement.
- [ ] An export followed by a restore keeps a `DROP` set and a non-null
      `supersetGroup` row for row.
- [ ] The captured version 1 fixture restores: its row counts match, every
      set is `NORMAL`, and every `supersetGroup` is null.
- [ ] These files are refused with a message and leave the database and
      settings untouched: version 3; a version 2 file missing `type` on a
      set; a version 2 file missing `supersetGroup` on a workout movement; a
      version 2 file with `"type": "WARMUP"`; a version 1 file that carries a
      `type` field.
- [ ] A version 2 file with `DROP` on a timed movement's set and
      `supersetGroup: -7` on a movement that shares it with nothing restores
      as written.
- [ ] `StrengthLogRepositoryTest` passes without changes to its
      expectations, and imported sets are `NORMAL` with no group.
- [ ] `docs/specs/backup-format.md` describes version 2: the two fields,
      that both versions are read, and what a version 1 file's rows become.
- [ ] `nix develop -c ./gradlew check` passes. Readable to a maintainer, one
      concern per commit.

## Validation plan

`nix develop -c ./gradlew check` runs ktlint, Android lint, and the unit and
Robolectric tests, which cover every criterion here. No emulator run is
needed: nothing on screen changes, and the Room tests use a real database
file.

The upgrade on Alex's own phone, with his real log, can't be checked by a
worker. It stays unverified until he installs the build; the design tells him
to export a backup first.

## Results

Not started.
