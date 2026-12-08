#!/usr/bin/env bash
# Boot or stop the headless emulator the dev shell provides.
#
#   scripts/emulator.sh start [api]   write the AVD, boot it, wait for boot
#   scripts/emulator.sh stop          shut this emulator down
#
# The API level defaults to 35 (the level the frames and tests run on). The
# other supported levels are 26, the minimum the app supports, and 37, the
# version the app's own phone runs and the one that forces predictive back.
# All three AVDs live under $ANDROID_AVD_HOME, outside the repo.
#
# The AVD matches the approved frames: 1170x2532 px at 480 dpi, which is a
# 390x844 dp screen.
#
# The emulator uses console port 5556 so it never takes 5554, the first port
# other projects' emulators get. It registers with the default adb server,
# which other projects share, so stop kills only this emulator, not the server.
set -euo pipefail

if [[ "${DEBUG:-0}" == "1" ]]; then
	set -x
fi

readonly DEFAULT_API=35
readonly BOOT_TIMEOUT_SECONDS=300
readonly CONSOLE_PORT=5556
readonly EMULATOR_SERIAL="emulator-$CONSOLE_PORT"

# How long stop waits for the emulator to leave adb after the kill.
readonly DISCONNECT_TIMEOUT_SECONDS=10

# The emulator, its network simulator, and adb leave android-$USER, netsim.ini*,
# and adb.*.log in $TMPDIR. stop removes them only when $TMPDIR resolves to a
# directory of its own that `nix develop` made for this shell, such as
# /tmp/nix-shell.AbC123 or one nested inside it. Anywhere else, /tmp included,
# other sessions keep their files there too, so it is left alone.
readonly SHELL_TMPDIR_PATTERN='^/tmp/nix-shell\.[^/]+(/nix-shell\.[^/]+)*$'

require_dev_shell() {
	if [[ -z "${DY15_EMULATOR_SDK:-}" || -z "${ANDROID_AVD_HOME:-}" ]]; then
		printf 'Run this inside the dev shell: nix develop -c %s\n' "$0" >&2
		exit 1
	fi
}

# Sets AVD_NAME and SYSTEM_IMAGE for the requested API level.
configure_api() {
	local api="$1"
	case "$api" in
	26 | 35) ;;
	37)
		# The API 37 system image is published as android-37.0.
		SYSTEM_IMAGE="system-images/android-37.0/default/x86_64"
		AVD_TARGET="android-37.0"
		AVD_API=$api
		AVD_NAME="dy15-api$api"
		return
		;;
	*)
		printf 'Unsupported API level: %s (expected 26, 35 or 37)\n' "$api" >&2
		exit 2
		;;
	esac
	AVD_API=$api
	AVD_NAME="dy15-api$api"
	SYSTEM_IMAGE="system-images/android-$api/default/x86_64"
	AVD_TARGET="android-$api"
}

emulator_adb() {
	adb -s "$EMULATOR_SERIAL" "$@"
}

remove_scratch() {
	local dir
	if ! dir=$(realpath -e -- "${TMPDIR:-}" 2>/dev/null); then
		printf 'TMPDIR is unset or missing; the emulator scratch is not cleaned up.\n' >&2
		return 0
	fi
	if [[ ! "$dir" =~ $SHELL_TMPDIR_PATTERN ]]; then
		printf 'TMPDIR is %s, not a nix-shell directory of its own; the emulator scratch is not cleaned up.\n' \
			"$dir" >&2
		return 0
	fi
	local path
	while IFS= read -r path; do
		rm -rf -- "$path"
	done < <(find "$dir" -mindepth 1 -maxdepth 1 \
		\( -name "android-$USER" -o -name 'netsim.ini*' -o -name 'adb.*.log' \))
}

# Rewritten on every start so a change to the profile reaches existing AVDs.
write_avd() {
	local avd_dir="$ANDROID_AVD_HOME/$AVD_NAME.avd"
	mkdir -p "$avd_dir"
	cat >"$ANDROID_AVD_HOME/$AVD_NAME.ini" <<-EOF
		avd.ini.encoding=UTF-8
		path=$avd_dir
		target=$AVD_TARGET
	EOF
	cat >"$avd_dir/config.ini" <<-EOF
		AvdId=$AVD_NAME
		avd.ini.displayname=$AVD_NAME
		abi.type=x86_64
		hw.cpu.arch=x86_64
		hw.cpu.ncore=2
		hw.ramSize=2048
		hw.lcd.width=1170
		hw.lcd.height=2532
		hw.lcd.density=480
		hw.keyboard=yes
		hw.gpu.enabled=yes
		hw.gpu.mode=software
		disk.dataPartition.size=4G
		image.sysdir.1=$SYSTEM_IMAGE/
		tag.id=default
		tag.display=Default Android System Image
	EOF
}

wait_for_boot() {
	local waited=0
	until [[ "$(emulator_adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; do
		if ((waited >= BOOT_TIMEOUT_SECONDS)); then
			printf 'Emulator did not finish booting in %ss\n' "$BOOT_TIMEOUT_SECONDS" >&2
			exit 1
		fi
		sleep 2
		waited=$((waited + 2))
	done
}

start() {
	write_avd
	adb start-server
	local log_file="$ANDROID_USER_HOME/emulator.log"
	ANDROID_SDK_ROOT="$DY15_EMULATOR_SDK" ANDROID_HOME="$DY15_EMULATOR_SDK" \
		nohup "$DY15_EMULATOR_SDK/emulator/emulator" -avd "$AVD_NAME" \
		-port "$CONSOLE_PORT" \
		-no-window -no-audio -no-boot-anim -no-snapshot -wipe-data \
		>"$log_file" 2>&1 &
	wait_for_boot
	# Gesture navigation, like the frames, which draw no navigation buttons.
	# The overlay only exists from API 29; older images have it hard-failed.
	if ((AVD_API >= 29)); then
		emulator_adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
	fi
	# Animations make UI tests and screenshots flaky.
	emulator_adb shell settings put global window_animation_scale 0
	emulator_adb shell settings put global transition_animation_scale 0
	emulator_adb shell settings put global animator_duration_scale 0
	# A software-rendered emulator often finds System UI or the phone app "not
	# responding" in its first minutes. The dialog takes focus from the app
	# under test and swallows its taps, Back presses, and keypad.
	emulator_adb shell settings put global hide_error_dialogs 1
	printf 'Emulator %s is up (log: %s)\n' "$AVD_NAME" "$log_file" >&2
}

stop() {
	local status=0
	# A kill that fails, or an emulator that already exited, still leaves the
	# scratch to clear, so the status is kept and the cleanup always runs.
	emulator_adb emu kill || status=$?
	# The kill returns before the emulator exits. The wait is bounded: a console
	# kill that failed can leave the ADB transport connected, and this must not
	# hang on a disconnect that will not come.
	timeout "$DISCONNECT_TIMEOUT_SECONDS" adb -s "$EMULATOR_SERIAL" wait-for-disconnect || true
	remove_scratch
	return "$status"
}

main() {
	require_dev_shell
	case "${1:-}" in
	start)
		configure_api "${2:-$DEFAULT_API}"
		start
		;;
	stop) stop ;;
	*)
		printf 'Usage: %s start [api] | stop\n' "$0" >&2
		exit 2
		;;
	esac
}

main "$@"
