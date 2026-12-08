{
  description = "Damn You, 15s: Android dev shell";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-26.11";

  outputs =
    { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = import nixpkgs {
        inherit system;
        config = {
          android_sdk.accept_license = true;
          # The Android SDK and Bitwarden Secrets Manager CLI are unfree.
          allowUnfreePredicate =
            pkg: (pkg.meta.homepage or "") == "https://developer.android.com/tools" || (pkg.pname or "") == "bws";
        };
      };

      compileSdk = "37.2";
      buildTools = "37.0.0";
      emulatorApi = "35";
      # API 26 (minSdk) check: same image type and ABI as the API 35 emulator.
      oldestSupportedApi = "26";
      # API 37.0 (Android 17), the version Alex's phone runs and the one that
      # forces predictive back; same image type and ABI as the others.
      newestSupportedApi = "37.0";

      # What Gradle needs to build and lint.
      buildSdk = pkgs.androidenv.composeAndroidPackages {
        platformVersions = [ compileSdk ];
        buildToolsVersions = [ buildTools ];
        includeEmulator = false;
        includeSystemImages = false;
        includeCmake = false;
      };

      # What instrumented tests and screenshots run on: the API 35 image the
      # build server is known to boot headless, plus the API 26 image the app
      # supports as its minimum, used for the floor check, plus API 37
      # (Android 17) to exercise the predictive-back path the phone uses.
      # One SDK root holds all of them; scripts/emulator.sh boots any of them.
      emulatorSdk = pkgs.androidenv.composeAndroidPackages {
        platformVersions = [ emulatorApi oldestSupportedApi newestSupportedApi ];
        buildToolsVersions = [ buildTools ];
        includeEmulator = true;
        includeSystemImages = true;
        systemImageTypes = [ "default" ];
        abiVersions = [ "x86_64" ];
        includeCmake = false;
      };

      jdk = pkgs.jdk21_headless;

      # The CI shell has the tools for building and running `check`.
      # The default shell also includes the emulator and system images.
      ciShellHook = ''
        export JAVA_HOME=${jdk}
        export ANDROID_HOME=${buildSdk.androidsdk}/libexec/android-sdk
        export ANDROID_SDK_ROOT="$ANDROID_HOME"
        export GRADLE_USER_HOME="''${GRADLE_USER_HOME:-$HOME/.cache/damnyou15s/gradle}"
        export PATH="$ANDROID_HOME/platform-tools:$PATH"
      '';
      defaultShell = pkgs.mkShellNoCC {
        packages = [
          jdk
          pkgs.shellcheck
          pkgs.shfmt
          pkgs.python3
        ];

        shellHook = ciShellHook + ''
          export DY15_EMULATOR_SDK=${emulatorSdk.androidsdk}/libexec/android-sdk
          # Caches, the AVD, and emulator data stay out of the repo and off the
          # small root disk.
          export ANDROID_USER_HOME="$HOME/.cache/damnyou15s/android"
          export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
          export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
        '';
      };

      ciShell = pkgs.mkShellNoCC {
        packages = [
          jdk
          pkgs.python3
        ];

        shellHook = ciShellHook;
      };

      # Only tagged releases need the Secrets Manager CLI.
      releaseShell = pkgs.mkShellNoCC {
        inputsFrom = [ ciShell ];
        packages = [ pkgs.bws ];
      };
    in
    {
      devShells.${system} = {
        default = defaultShell;
        ci = ciShell;
        release = releaseShell;
      };
    };
}
