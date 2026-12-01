---
id: "012"
status: planned
depends_on: ["001"]
blockers: ["Alex generates the release keystore and sets the signing secrets on the repo"]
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

Depends on 001. Decisions D-015, D-019. The keystore never touches the build
server or an agent: Alex generates it and sets the secrets. The workflow reads
four repository secrets: `RELEASE_KEYSTORE_BASE64` (the PKCS12 keystore,
base64-encoded), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and
`RELEASE_KEY_PASSWORD`. In a PKCS12 keystore the key password is the same as
the keystore password. Alex also gives the PM the certificate's SHA-256
fingerprint, which is public, so the release check can confirm the expected
certificate. Pushing tags and creating releases are outward-facing; ask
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
- [ ] `apksigner verify` passes on the released APK and reports the expected
      certificate.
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
