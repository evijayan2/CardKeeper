#!/usr/bin/env bash
# Runs the Kards emulator UI tests on an Android emulator only.
# Builds the debug and test APKs, uses a running emulator or boots an AVD,
# runs the instrumentation tests (which reset vault state), and stops any
# emulator that this script started.

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUNNER_COMPONENT="com.impactflowlabs.cardkeeper.test/androidx.test.runner.AndroidJUnitRunner"
DEFAULT_CLASSES="com.impactflowlabs.cardkeeper.ui.DynamicCardFlowsUiTest,com.impactflowlabs.cardkeeper.ui.StartupRetryUiTest,com.impactflowlabs.cardkeeper.ui.AppNavigationTest,com.impactflowlabs.cardkeeper.ui.ExportOptionsDialogTest,com.impactflowlabs.cardkeeper.ui.PinnedQuickActionsUiTest,com.impactflowlabs.cardkeeper.ui.monetization.ProTitleBadgeTest,com.impactflowlabs.cardkeeper.ui.monetization.ProUpgradeBottomSheetTest,com.impactflowlabs.cardkeeper.ui.SearchUiTest,com.impactflowlabs.cardkeeper.data.repository.DocumentSearchFtsInstrumentedTest,com.impactflowlabs.cardkeeper.billing.EntitlementCacheInstrumentedTest,com.impactflowlabs.cardkeeper.ui.NfcScanButtonUiTest,com.impactflowlabs.cardkeeper.ui.settings.RegionPackPreviewSheetTest,com.impactflowlabs.cardkeeper.ui.SettingsLanguageAndAutoLockUiTest,com.impactflowlabs.cardkeeper.ui.AutoLockBehaviorUiTest,com.impactflowlabs.cardkeeper.ui.DocumentDeepLinkUiTest"

SERIAL="${ANDROID_SERIAL:-}"
AVD="${CARDKEEPER_AVD:-${ANDROID_AVD:-}}"
CLASSES="${UI_TEST_CLASSES:-$DEFAULT_CLASSES}"
BOOT_TIMEOUT="${UI_TEST_BOOT_TIMEOUT:-300}"
LOGCAT_PATTERN="${UI_TEST_LOGCAT_PATTERN:-}"

ADB=""
EMULATOR_BIN=""
TMP_DIR=""
EMULATOR_LOG=""
STARTED_EMULATOR=0
EMULATOR_PID=""

log() { printf '\n==> %s\n' "$*"; }
die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }

usage() {
    cat <<'EOF'
Usage: ./scripts/run-emulator-ui-tests.sh [options]

Runs the Kards emulator UI tests on an Android emulator only.

Options:
  -s, --serial SERIAL    Use this running emulator (default: ANDROID_SERIAL).
  -a, --avd NAME         Boot this AVD when no emulator is running
                         (default: CARDKEEPER_AVD, then the first AVD).
  -c, --classes CLASSES  Comma-separated test classes (default: all emulator
                         UI test classes).
  -h, --help             Show this help.

Environment:
  UI_TEST_HEADLESS=0        Show the emulator window (default: headless).
  UI_TEST_SKIP_BUILD=1      Reuse already built debug and test APKs.
  UI_TEST_BOOT_TIMEOUT=N    Boot wait in seconds (default: 300).
  UI_TEST_EXPECTED_COUNT=N  Fail unless N tests pass.
  UI_TEST_LOGCAT_PATTERN=R  Clear logcat before tests and print matching lines
                            afterwards (before stopping a started emulator).
EOF
}

parse_args() {
    while [ $# -gt 0 ]; do
        case "$1" in
            -s|--serial)
                [ $# -ge 2 ] || die "Missing value for $1."
                SERIAL="$2"
                shift 2
                ;;
            -a|--avd)
                [ $# -ge 2 ] || die "Missing value for $1."
                AVD="$2"
                shift 2
                ;;
            -c|--classes)
                [ $# -ge 2 ] || die "Missing value for $1."
                CLASSES="$2"
                shift 2
                ;;
            -h|--help)
                usage
                exit 0
                ;;
            *)
                usage >&2
                die "Unknown option: $1"
                ;;
        esac
    done
    [ -n "$CLASSES" ] || die "Test classes must not be empty."
}

find_tool() {
    local name="$1" subdir="$2" candidate root
    candidate="$(command -v "$name" 2>/dev/null || true)"
    if [ -n "$candidate" ]; then
        printf '%s\n' "$candidate"
        return 0
    fi
    for root in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}" "$HOME/Android/Sdk" \
        "$HOME/Library/Android/sdk" "${LOCALAPPDATA:-}/Android/sdk" "/usr/local/lib/android/sdk"; do
        [ -n "$root" ] || continue
        candidate="$root/$subdir/$name"
        if [ -x "$candidate" ]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    return 1
}

device_state() {
    "$ADB" -s "$1" get-state 2>/dev/null | tr -d '\r\n' || true
}

is_emulator() {
    local serial="$1" props
    case "$serial" in
        emulator-*) ;;
        *) return 1 ;;
    esac
    [ "$(device_state "$serial")" = "device" ] || return 1
    props="$("$ADB" -s "$serial" shell 'getprop ro.kernel.qemu; getprop ro.boot.qemu' 2>/dev/null | tr -d '\r' || true)"
    printf '%s\n' "$props" | grep -qx '1'
}

resolve_running_emulator() {
    if [ -n "$SERIAL" ]; then
        [ "$(device_state "$SERIAL")" = "device" ] ||
            die "Emulator '$SERIAL' is not connected. Start it or omit -s."
        is_emulator "$SERIAL" ||
            die "Refusing to run on '$SERIAL': only Android emulators are allowed."
        return 0
    fi
    local emulators=() serial
    while IFS= read -r serial; do
        [ -n "$serial" ] || continue
        if is_emulator "$serial"; then
            emulators+=("$serial")
        fi
    done < <("$ADB" devices 2>/dev/null | tr -d '\r' | awk '$2 == "device" {print $1}')
    if [ "${#emulators[@]}" -gt 1 ]; then
        die "More than one emulator is running (${emulators[*]}). Select one with -s SERIAL."
    fi
    if [ "${#emulators[@]}" -eq 1 ]; then
        SERIAL="${emulators[0]}"
    fi
}

list_avds() {
    "$EMULATOR_BIN" -list-avds 2>/dev/null | tr -d '\r' | sed '/^[[:space:]]*$/d'
}

choose_avd() {
    [ -n "$EMULATOR_BIN" ] ||
        die "Android emulator command was not found. Install the Android emulator or add it to PATH."
    local avds=() avd found=0 available="none"
    while IFS= read -r avd; do
        [ -n "$avd" ] || continue
        avds+=("$avd")
    done < <(list_avds)
    if [ -z "$AVD" ]; then
        [ "${#avds[@]}" -gt 0 ] ||
            die "No Android virtual devices found. Create an AVD or start an emulator first."
        AVD="${avds[0]}"
        if [ "${#avds[@]}" -gt 1 ]; then
            log "Several AVDs exist; starting '$AVD'. Pass -a NAME to choose another."
        fi
    fi
    if [ "${#avds[@]}" -gt 0 ]; then
        available="${avds[*]}"
        for avd in "${avds[@]}"; do
            [ "$avd" = "$AVD" ] && found=1
        done
    fi
    [ "$found" -eq 1 ] ||
        die "AVD '$AVD' was not found. Available AVDs: $available."
}

start_emulator() {
    local avd="$1" before serial candidate
    local args=(-avd "$avd" -no-snapshot-save -no-boot-anim -no-audio)
    if [ "${CI:-}" = "true" ] || [ "${UI_TEST_HEADLESS:-1}" != "0" ]; then
        args+=(-no-window -gpu swiftshader_indirect)
    fi
    before="$("$ADB" devices 2>/dev/null | tr -d '\r' | awk '$2 == "device" {print $1}' || true)"
    EMULATOR_LOG="$TMP_DIR/emulator.log"
    log "Starting emulator AVD '$avd'..."
    "$EMULATOR_BIN" "${args[@]}" >"$EMULATOR_LOG" 2>&1 &
    EMULATOR_PID=$!
    STARTED_EMULATOR=1
    local deadline=$((SECONDS + 120))
    while [ "$SECONDS" -lt "$deadline" ]; do
        if ! kill -0 "$EMULATOR_PID" 2>/dev/null; then
            tail -n 40 "$EMULATOR_LOG" >&2 || true
            die "Emulator exited before it registered with adb."
        fi
        serial=""
        while IFS= read -r candidate; do
            [ -n "$candidate" ] || continue
            if printf '%s\n' "$before" | grep -qxF "$candidate"; then
                continue
            fi
            case "$candidate" in
                emulator-*)
                    serial="$candidate"
                    break
                    ;;
            esac
        done < <("$ADB" devices 2>/dev/null | tr -d '\r' | awk '$2 == "device" {print $1}')
        if [ -n "$serial" ]; then
            SERIAL="$serial"
            return 0
        fi
        sleep 1
    done
    tail -n 40 "$EMULATOR_LOG" >&2 || true
    die "Emulator AVD '$avd' did not register with adb within 120s."
}

wait_for_boot() {
    local deadline=$((SECONDS + BOOT_TIMEOUT)) booted="" pkg=""
    log "Waiting for emulator $SERIAL to finish booting..."
    while [ "$SECONDS" -lt "$deadline" ]; do
        if [ "$STARTED_EMULATOR" = "1" ] &&
            ! kill -0 "$EMULATOR_PID" 2>/dev/null; then
            tail -n 40 "$EMULATOR_LOG" >&2 || true
            die "Emulator exited before boot completed."
        fi
        booted="$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n' || true)"
        if [ "$booted" = "1" ]; then
            pkg="$("$ADB" -s "$SERIAL" shell pm path android 2>/dev/null | tr -d '\r' || true)"
            case "$pkg" in
                package:*)
                    wait_for_launcher
                    # Best effort for default AVD keyguards. Secure PINs are not changed.
                    "$ADB" -s "$SERIAL" shell input keyevent 224 >/dev/null 2>&1 || true
                    "$ADB" -s "$SERIAL" shell wm dismiss-keyguard >/dev/null 2>&1 || true
                    "$ADB" -s "$SERIAL" shell input keyevent 82 >/dev/null 2>&1 || true
                    return 0
                    ;;
            esac
        fi
        sleep 2
    done
    die "Timed out after ${BOOT_TIMEOUT}s waiting for emulator $SERIAL to boot."
}

# Cold boots are CPU-heavy: System UI and the launcher often ANR right after boot.
# Wait for the launcher to show before tests start, so the test process is not killed.
wait_for_launcher() {
    local deadline=$((SECONDS + 90)) resumed=""
    while [ "$SECONDS" -lt "$deadline" ]; do
        resumed="$("$ADB" -s "$SERIAL" shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -m1 'topResumedActivity=' || true)"
        if [ -n "$resumed" ]; then
            return 0
        fi
        sleep 2
    done
    return 0
}

build_apks() {
    if [ "${UI_TEST_SKIP_BUILD:-0}" = "1" ]; then
        log "Skipping APK build (UI_TEST_SKIP_BUILD=1)."
        return 0
    fi
    log "Building debug and instrumentation APKs..."
    (cd "$ROOT_DIR" && CI=true sh ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain)
}

install_apk() {
    local apk="$1" output
    [ -f "$apk" ] || die "Missing APK: $apk. Build the APKs first."
    log "Installing $(basename "$apk") on $SERIAL..."
    if ! output="$("$ADB" -s "$SERIAL" install -r -t "$apk" 2>&1)"; then
        printf '%s\n' "$output" >&2
        die "Failed to install $apk."
    fi
    case "$output" in
        *Success*) ;;
        *)
            printf '%s\n' "$output" >&2
            die "Failed to install $apk."
            ;;
    esac
}

run_tests() {
    local raw="$TMP_DIR/instrumentation.raw" out="$TMP_DIR/instrumentation.txt"
    local status actual attempt
    log "Running UI tests on $SERIAL (tests reset vault state)..."
    for attempt in 1 2; do
        if [ -n "$LOGCAT_PATTERN" ]; then
            "$ADB" -s "$SERIAL" logcat -c >/dev/null 2>&1 || true
        fi
        set -- am instrument -w -r -e class "$CLASSES"
        if [ -n "${SEARCH_BENCH_MAX_MS:-}" ]; then
            case "$SEARCH_BENCH_MAX_MS" in
                *[!0-9]*) die "SEARCH_BENCH_MAX_MS must be a positive integer." ;;
            esac
            set -- "$@" -e searchBenchMaxMs "$SEARCH_BENCH_MAX_MS"
        fi
        if [ -n "${SEARCH_BENCH_MIN_PASS_COUNT:-}" ]; then
            case "$SEARCH_BENCH_MIN_PASS_COUNT" in
                *[!0-9]*) die "SEARCH_BENCH_MIN_PASS_COUNT must be a positive integer." ;;
            esac
            set -- "$@" -e searchBenchMinPassCount "$SEARCH_BENCH_MIN_PASS_COUNT"
        fi
        set -- "$@" "$RUNNER_COMPONENT"
        set +e
        "$ADB" -s "$SERIAL" shell "$@" >"$raw" 2>&1
        status=$?
        set -e
        tr -d '\r' <"$raw" >"$out"
        if [ "$attempt" -eq 1 ] && grep -q 'Process crashed' "$out" &&
            ! grep -q '^INSTRUMENTATION_STATUS:' "$out"; then
            log "Test process crashed before the first test started; waiting 20s and retrying once."
            sleep 20
            continue
        fi
        break
    done
    cat "$out"

    if [ -n "$LOGCAT_PATTERN" ]; then
        log "Logcat lines matching '$LOGCAT_PATTERN':"
        "$ADB" -s "$SERIAL" logcat -d | tr -d '\r' | grep -E "$LOGCAT_PATTERN" || true
    fi

    [ "$status" -eq 0 ] || die "Instrumentation command failed with exit code $status."
    if grep -Eq '^(FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED)' "$out" ||
        grep -q 'Process crashed' "$out"; then
        die "UI tests failed on $SERIAL."
    fi
    if ! grep -Eq '^OK \([1-9][0-9]* tests?\)$' "$out"; then
        die "UI tests did not report OK on $SERIAL."
    fi
    actual="$(sed -nE 's/^OK \(([0-9]+) tests?\)$/\1/p' "$out" | tail -n 1)"
    if [ -n "${UI_TEST_EXPECTED_COUNT:-}" ] && [ "$actual" != "$UI_TEST_EXPECTED_COUNT" ]; then
        die "Expected $UI_TEST_EXPECTED_COUNT passing tests, but $actual passed."
    fi
    log "UI tests passed: OK ($actual tests)."
}

cleanup() {
    local status=$? state i=0
    trap - EXIT INT TERM
    if [ "$STARTED_EMULATOR" = "1" ]; then
        if [ -n "$SERIAL" ]; then
            log "Stopping emulator $SERIAL..."
            "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
            while [ "$i" -lt 30 ]; do
                state="$(device_state "$SERIAL")"
                [ "$state" = "device" ] || break
                sleep 1
                i=$((i + 1))
            done
        fi
        if [ -n "$EMULATOR_PID" ]; then
            kill "$EMULATOR_PID" 2>/dev/null || true
        fi
    fi
    if [ -n "$TMP_DIR" ]; then
        rm -rf "$TMP_DIR"
    fi
    exit "$status"
}

main() {
    parse_args "$@"
    ADB="$(find_tool adb platform-tools || true)"
    [ -n "$ADB" ] || die "adb was not found. Install Android platform-tools and add adb to PATH."
    EMULATOR_BIN="$(find_tool emulator emulator || true)"
    TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/kards-ui-tests.XXXXXX")"
    trap cleanup EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM

    resolve_running_emulator
    if [ -z "$SERIAL" ]; then
        choose_avd
        start_emulator "$AVD"
    fi
    log "Using emulator $SERIAL."
    wait_for_boot
    build_apks
    install_apk "$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
    install_apk "$ROOT_DIR/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    run_tests
}

main "$@"
