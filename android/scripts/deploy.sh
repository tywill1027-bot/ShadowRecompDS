#!/usr/bin/env bash
# Build libmain.so, package the APK, install it on the connected device and launch it.
# Usage: deploy.sh [--no-build]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
ADB_BIN="${ADB:-$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe}"
# Keep Git Bash from rewriting device paths like /storage/... in adb arguments.
adb() { MSYS_NO_PATHCONV=1 "$ADB_BIN" "$@"; }
JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21}"
export JAVA_HOME

if [ "${1:-}" != "--no-build" ]; then
  bash "$ROOT/android/scripts/build_native.sh" > "$ROOT/out/build-android.log" 2>&1 || {
    grep -E "error:|FAILED" "$ROOT/out/build-android.log" | head -30; exit 1; }
fi
bash "$ROOT/android/scripts/stage_jnilibs.sh" > /dev/null
(cd "$ROOT/android" && ./gradlew assembleRelease -q --console=plain 2>&1 | grep -iv "deprecat\|warning-mode\|userguide\|^$" || true)
APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
command -v cygpath >/dev/null && APK="$(cygpath -w "$APK")"
adb install -r "$APK" | tail -1
adb shell am force-stop io.github.shadowrecompds
adb logcat -c
adb shell am start -n io.github.shadowrecompds/.ShadowActivity > /dev/null
echo "launched"
