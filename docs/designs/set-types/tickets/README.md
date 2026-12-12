# Drop sets and supersets tickets

The ticket plan for [drop sets and supersets](../design.md). Each file's
frontmatter is canonical over this list. Hamster starts every available ticket
once the user approves the plan.

Expected size: about 2500 changed lines for the whole feature, tests included.

1. [001 — An upgrade keeps every row, and backups carry set type and superset group](001-schema-and-backup-v2.md) — planned.
2. [002 — Log a drop set and see it wherever sets are listed](002-drop-sets.md) — planned; depends on 001.
3. [003 — Link movements into a superset that switches cards and rests once a round](003-supersets.md) — planned; depends on 002.

The tickets run one after another. 002 and 003 both change the active workout
screen, its view model, the workout DAO, and the history detail screen, so
they can't be built side by side.

Every ticket needs Linux: the Nix dev shell in `flake.nix` is `x86_64-linux`
only, and the emulator needs KVM. [AGENTS.md](../../../../AGENTS.md) has the
build, test, and emulator commands.
