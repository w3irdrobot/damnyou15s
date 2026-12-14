![Damn You, 15s](docs/brand/logo.svg)

# Damn You, 15s

A small Android app for logging lifting sessions as they happen: start a
workout, add movements, punch in sets, stop, and look back at it in History.
It is offline, dark only, and has no account.

The design is in [docs/DESIGN.md](docs/DESIGN.md) and the build plan in
[docs/slices/](docs/slices/README.md).

## Building

The only prerequisite is [Nix](https://nixos.org) with flakes enabled. The dev
shell provides the JDK and the Android SDK.

```sh
nix develop -c ./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. Commands for tests, lint, and
the emulator are in [AGENTS.md](AGENTS.md).

## Releasing

Releases are built by GitHub Actions from a version tag. `versionName` comes
from the tag (`v1.2.3` becomes `1.2.3`) and `versionCode` is derived as
`major * 10000 + minor * 100 + patch`. Use decimal components without leading
zeroes, keep minor and patch below 100, and keep the resulting code between
1 and 2,100,000,000. The release APK is signed with the release keystore.
Local release builds are unsigned unless the signing environment is set.

### What Alex set up (once)

The signing keystore and its password live in Bitwarden Secrets Manager. The
repository's GitHub Actions secrets and variables hold only:

- `BW_ACCESS_TOKEN` (secret): the access token of a read-only machine account
  for the Secrets Manager project.
- `BWS_KEYSTORE_SECRET_ID` (variable): ID of the secret holding the
  base64-encoded PKCS12 keystore.
- `BWS_KEYSTORE_PASSWORD_SECRET_ID` (variable): ID of the secret holding the
  keystore password. The alias is `damnyou15s` and the key password is the
  keystore password, as PKCS12 requires.

The command to generate a keystore in this format is:

```sh
keytool -genkeypair -v -keystore damnyou15s.p12 -alias damnyou15s \
  -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12
```

Store the keystore base64-encoded (`base64 -w0 damnyou15s.p12`) in Bitwarden.
The GitHub release runner fetches both values with `bws` from the pinned Nix
release shell (`.#release`). It masks the values and decodes a temporary copy
of the keystore for signing.

### Cutting a release

Create a new GitHub Release with a new `vMAJOR.MINOR.PATCH` tag, or push the
tag directly:

```sh
git tag v1.2.3
git push origin v1.2.3
```

The `Release` workflow waits for approval on the `prod` environment before
running. Once approved, it builds and tests the app, signs the APK with the
keystore fetched from Bitwarden, checks that `apksigner verify --print-certs`
reports the expected certificate, attaches `app-release.apk` and
`app-release.apk.sha256` to the GitHub Release (creating the release if it does
not already exist), and deletes the decoded keystore from the runner. The tag
must be `vMAJOR.MINOR.PATCH` and produce a version code in the supported range
above.

### Verifying the release build locally

Instrumented tests run against debug by default. With the emulator running,
use `-PtestBuildType=release` in the dev shell to run them against a minified
release build with test support. The opt-in retains shared Kotlin, coroutines,
Compose, and AndroidX APIs, along with app classes the tests call, including
Room entities, repositories, and persisted movement and unit enums. It also
adds the Compose test activity. Sign this build with a throwaway PKCS12 keystore:

```sh
RELEASE_KEYSTORE_PATH=/path/to/test.p12 RELEASE_KEYSTORE_PASSWORD=... \
RELEASE_KEY_ALIAS=damnyou15s RELEASE_KEY_PASSWORD=... \
  ./gradlew --no-configuration-cache -PtestBuildType=release connectedReleaseAndroidTest
```

To check R8 on the shipped configuration, build without the property and
walk the workout, movement picker, units, process restart, and body weight
flows on the emulator.

## Installing with Obtainium

With the repo public, add `https://github.com/w3irdrobot/damnyou15s` in
[Obtainium](https://github.com/ImranR98/Obtainium) and it will keep you on
the latest release. Each release ships `app-release.apk` and
`app-release.apk.sha256`.

To check that the APK was signed by the real release key, verify it on a
machine with the Android SDK:

```sh
sha256sum -c app-release.apk.sha256
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app-release.apk
```

The signer certificate's SHA-256 digest must match this fingerprint
(case and colons may differ):

```
DD:08:2C:F8:21:70:14:2C:D5:B2:11:69:7E:8F:01:EC:0E:D0:EC:11:78:BF:F5:C8:DC:5C:F5:35:1D:59:95:62
```

## License

MIT; see [LICENSE](LICENSE). The bundled Barlow fonts are under the SIL Open
Font License; see [third_party/fonts/](third_party/fonts/README.md).
