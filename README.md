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

## License

MIT; see [LICENSE](LICENSE). The bundled Barlow fonts are under the SIL Open
Font License; see [third_party/fonts/](third_party/fonts/README.md).
