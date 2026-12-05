#!/usr/bin/env bash
# Builds Mesa's Turnip Vulkan driver (Adreno, KGSL kernel interface) for Android arm64,
# loaded at runtime through libadrenotools in place of the stock Qualcomm driver.
# Usage: build_turnip.sh <mesa-source-dir> <build-dir>
# Needs meson + mako + pyyaml on PATH (e.g. a venv), Ninja, and flex/bison
# (on Windows: WinFlexBison, `winget install WinFlexBison.win_flex_bison`).
set -euo pipefail

MESA_SRC="${1:?mesa source dir}"
BUILD_DIR="${2:?build dir}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
NDK="${ANDROID_NDK_HOME:-$LOCALAPPDATA/Android/Sdk/ndk/30.0.16248370}"
NDK_BIN="$(ls -d "$NDK"/toolchains/llvm/prebuilt/*/bin | head -1)"
to_native() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
NDK_BIN="$(to_native "$NDK_BIN")"

# Build-machine tools. On Windows these are WinFlexBison's win_flex/win_bison, given to
# Mesa as plain flex/bison: Mesa's own win_flex path adds --wincompat, whose <io.h>
# output doesn't build for Android.
find_tool() {
  for name in "$@"; do
    command -v "$name" 2>/dev/null && return 0
  done
  ls "$LOCALAPPDATA"/Microsoft/WinGet/Packages/WinFlexBison*/"$2.exe" 2>/dev/null | head -1
}
FLEX="$(to_native "$(find_tool flex win_flex)")"
BISON="$(to_native "$(find_tool bison win_bison)")"

CROSS="$BUILD_DIR.cross.ini"
sed -e "s|@NDK_BIN@|$NDK_BIN|g" -e "s|@FLEX@|$FLEX|" -e "s|@BISON@|$BISON|"   "$ROOT/android/turnip/android-aarch64.ini" > "$CROSS"

# Mesa's freedreno XML-include lint runs through awk and misreads Windows paths; it
# skips itself when awk is absent, so hide Git Bash's Unix tools during configure.
MESON_PATH="$PATH"
case "$(uname -s)" in
  MINGW*|MSYS*) MESON_PATH="$(echo "$PATH" | tr ':' '
' | grep -vxE '/usr/bin|/bin' | paste -sd: -)" ;;
esac

PATH="$MESON_PATH" meson setup "$BUILD_DIR" "$MESA_SRC" --cross-file "$CROSS" --wipe \
  --force-fallback-for=libdrm \
  -Dbuildtype=release -Db_ndebug=true \
  -Dplatforms=android -Dplatform-sdk-version=29 -Dandroid-stub=true \
  -Dgallium-drivers= -Dvulkan-drivers=freedreno -Dfreedreno-kmds=kgsl \
  -Dvulkan-beta=true -Dllvm=disabled -Dzstd=disabled -Dexpat=disabled \
  -Dvalgrind=disabled -Dlibunwind=disabled -Dlmsensors=disabled \
  -Dopengl=false -Degl=disabled -Dgles1=disabled -Dgles2=disabled -Dglx=disabled -Dgbm=disabled \
  -Dbuild-tests=false -Dstrip=true

ninja -C "$BUILD_DIR" src/freedreno/vulkan/libvulkan_freedreno.so
echo "TURNIP_OK $BUILD_DIR/src/freedreno/vulkan/libvulkan_freedreno.so"
