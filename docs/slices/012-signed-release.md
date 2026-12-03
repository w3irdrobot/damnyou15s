---
id: "012"
status: in_progress
depends_on: ["001"]
blockers: []
---

# 012 — Signed releases on GitHub for Obtainium

## Outcome

Pushing a version tag produces a signed APK on a GitHub Release. Once the repo
is public, anyone can add it to Obtainium.

## Scope

The release workflow, release build configuration, versioning from the tag, and
README install instructions. Making the repo public is Alex's call and not part
of this slice.

## Dependencies and decisions

Depends on 001. Decisions D-015, D-019, D-028. CI's first run (2026-12-02, run 46910571428) failed
because the default dev shell's emulator and system images filled the GitHub
runner's disk; this slice first gives CI a lighter dev shell without them. The keystore never touches the build
server or an agent: Alex generates it and stores it (D-028). The workflow
fetches two Bitwarden Secrets Manager secrets with `bitwarden/sm-action`, pinned
by commit SHA (v3.0.1 was reported at `1238aae8fc64b212641190a9227c8a734ab1a793`;
verify against the tag before using it), authenticated by the repository secret
`BW_ACCESS_TOKEN`. The secret IDs come from the repository variables
`BWS_KEYSTORE_SECRET_ID` (the PKCS12 keystore, base64-encoded) and
`BWS_KEYSTORE_PASSWORD_SECRET_ID`. The key alias is `damnyou15s` in the
workflow, and the key password is the keystore password. Alex set
`BW_ACCESS_TOKEN` and both variables on 2026-12-01. The release certificate's
SHA-256 fingerprint, which is public, is

`DD:08:2C:F8:21:70:14:2C:D5:B2:11:69:7E:8F:01:EC:0E:D0:EC:11:78:BF:F5:C8:DC:5C:F5:35:1D:59:95:62`

and `apksigner verify --print-certs` on every released APK must report it. Whether the
base64 keystore survives storage in Bitwarden intact was not checked (Alex had
no `bws` CLI); the first tag build is that check, since a truncated keystore
fails to load or signs with the wrong certificate. Pushing tags and creating releases are outward-facing; ask
Alex before the first one.

## Implementation plan

Paths and names are proposed; nothing exists until slice 001 creates it.

1. Release build type with R8 enabled and signing read from environment
   variables, falling back to unsigned when they are absent so local builds
   still work.
1. `versionName` from the tag and a monotonically increasing `versionCode`
   derived from it.
1. `.github/workflows/release.yml` on `v*` tags: build, test, sign, and attach
   the APK and its SHA-256 to a GitHub Release. Pin third-party actions by
   commit SHA.
1. README section for Alex with the exact `keytool` command and secret names,
   and one for users on installing with Obtainium.
1. Confirm the release APK runs: R8 can break Room and serialization, so run the
   instrumented tests against the minified build.

## Acceptance criteria

- [ ] A tag push produces a GitHub Release with a signed APK and checksum.
- [ ] `apksigner verify` passes on the released APK and reports the
      certificate fingerprint above.
- [ ] The released APK installs on the emulator, and a later tag's APK installs
      over it without uninstalling.
- [ ] The instrumented tests pass against the minified release build.
- [ ] No secret appears in logs or artifacts.
- [ ] Formatter and lint are clean, a fresh reviewer finds the code
      maintainable, and the history is one concern per commit.

## Validation plan

Planned, not yet run. Local: build the release variant unsigned and run the
instrumented tests against it. The workflow itself can only be verified by a
real tag push after Alex has set the secrets and approved it. Obtainium picking
up the release is Alex's to check on his phone.

## Results

Not started.
