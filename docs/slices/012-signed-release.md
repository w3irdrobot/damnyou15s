---
id: "012"
status: done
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
fetches two Bitwarden Secrets Manager secrets with the `bws` CLI from the
flake's pinned nixpkgs (D-028 amendment; not `bitwarden/sm-action`, whose
binary is downloaded unverified at run time), authenticated by the repository secret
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

Merged to `master` on 2026-12-04 as five signed commits, `58c04b0` ("Give CI a
dev shell without the emulator") through `98257cc` ("Opt in to
instrumentation against the minified release"). Implementer Maple
inkling-2-small, then Codex gpt-6.2-sol after Maple ran out of usage; reviewer
Claude Opus 5.5; four review rounds; independent final review by Claude Fable
5.2 (PASS). Evidence is in the PM's git-ignored `.pm/evidence/012/`.

What is in place: a `.#ci` dev shell without the emulator or system images
(fixes CI's disk failure); a `.#release` shell that adds `bws` 2.1.0 from
pinned nixpkgs (D-028 amendment); R8 release builds with versionName from the
tag and a monotonic versionCode; `release.yml` on `v*` tags that fetches the
keystore and password with `bws`, masks them, writes the keystore to the
runner's temp dir and deletes it in an always-run step, signs, fails before
publishing unless `apksigner` reports the fingerprint above, and attaches the
APK and its `.sha256` to a GitHub Release; README sections for key setup and
Obtainium.

Checked locally by the final reviewer, with a throwaway keystore and no real
secret: a wrong certificate, a failed `bws` fetch (the error shows, the value
never does), a truncated keystore, and a wrong password all stop the job before
anything is published; v1.0.1 installs over v1.0.0 keeping data; the minified
build passed the full 83-test suite through an opt-in test build (the shipped
APK, 2.3 MB, carries no test support; PM call); one release job holds
`contents: write` (PM call).

First release, with Alex's approval on 2026-12-04: signed tag `v0.1.0` on
`39d5cc1`; the release workflow (run 47348090957) passed in 23m34s, about 7 of
which is compiling `bws` (not in the public Nix cache), and published
`app-release.apk` (2,322,946 bytes) with its `.sha256`. The PM downloaded both:
the checksum matches, `apksigner verify` passes (v2 scheme, one signer) with
certificate SHA-256 `dd082cf8…1d599562`, the fingerprint above; badging reads
versionName 0.1.0, versionCode 100. The run log has no long base64 strings,
masks the secrets, deletes the keystore at the end, and shows only the two
secret IDs, which are repository variables by design (D-028). So the real
Bitwarden fetch, keystore round trip, signing, and publication are verified.

Still Alex's to check: Obtainium picking up the release, and installing it on
his phone (the first install over a debug build needs an uninstall).
