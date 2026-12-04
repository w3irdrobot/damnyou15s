#!/usr/bin/env python3
"""Fetch, mask, and use the release signing secrets in one CI step."""

import base64
import json
import os
from pathlib import Path
import subprocess


def fetch_secret(id_variable: str) -> str:
    secret_id = os.environ.get(id_variable)
    if not secret_id:
        raise SystemExit(f"Missing repository variable {id_variable}.")

    # Keep the CLI's secret-bearing stdout out of the runner log.
    try:
        result = subprocess.run(
            ["bws", "secret", "get", secret_id, "--output", "json"],
            capture_output=True,
            check=True,
        )
    except subprocess.CalledProcessError as error:
        message = f"bws failed to fetch {id_variable} (exit {error.returncode})."
        diagnostic = error.stderr.decode("utf-8", errors="replace").rstrip("\r\n")
        if diagnostic:
            message += f"\n{diagnostic}"
        raise SystemExit(message) from None
    except OSError:
        raise SystemExit(f"bws failed to fetch {id_variable}.") from None

    try:
        value = json.loads(result.stdout)["value"]
    except (ValueError, KeyError, TypeError):
        raise SystemExit(f"Invalid bws response for {id_variable}.") from None
    if not isinstance(value, str) or not value.strip() or "\0" in value:
        raise SystemExit(f"Empty or invalid secret for {id_variable}.")

    # GitHub decodes these escapes before registering the full value and its
    # individual lines as masks.
    escaped = value.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
    print(f"::add-mask::{escaped}", flush=True)
    return value


def main() -> int:
    encoded_keystore = fetch_secret("BWS_KEYSTORE_SECRET_ID")
    password = fetch_secret("BWS_KEYSTORE_PASSWORD_SECRET_ID")
    try:
        # Base64 may be wrapped across lines. Reject other non-base64 bytes.
        keystore = base64.b64decode(
            encoded_keystore.replace("\r", "").replace("\n", ""), validate=True
        )
    except ValueError:
        raise SystemExit("The release keystore is not valid base64.") from None

    keystore_path = Path(os.environ["RUNNER_TEMP"]) / "damnyou15s.p12"
    keystore_file = os.open(keystore_path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(keystore_file, "wb") as output:
        output.write(keystore)

    signing_env = os.environ.copy()
    signing_env.pop("BWS_ACCESS_TOKEN", None)
    signing_env.update(
        RELEASE_KEYSTORE_PATH=str(keystore_path),
        RELEASE_KEYSTORE_PASSWORD=password,
        RELEASE_KEY_ALIAS="damnyou15s",
        RELEASE_KEY_PASSWORD=password,
    )
    # Keep the passwords out of long-lived Gradle daemons and the serialized
    # configuration cache under .gradle/.
    return subprocess.run(
        ["./gradlew", "--no-daemon", "--no-configuration-cache", "assembleRelease"],
        env=signing_env,
    ).returncode


if __name__ == "__main__":
    raise SystemExit(main())
