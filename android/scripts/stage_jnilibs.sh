#!/usr/bin/env bash
# Copies the native libraries the APK needs into android/app/jniLibs/arm64-v8a.
# Usage: stage_jnilibs.sh [cmake-build-dir]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
BUILD_DIR="${1:-$ROOT/out/build/android-arm64-release}"
NDK="${ANDROID_NDK_HOME:-$LOCALAPPDATA/Android/Sdk/ndk/30.0.16248370}"
DXC="${SHADOW_RECOMP_ANDROID_DXCOMPILER:-$ROOT/../deps/dxc-build-android/libdxcompiler.stripped.so}"
STRIP="$(ls "$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip* | head -1)"
OUT="$ROOT/android/app/jniLibs/arm64-v8a"

mkdir -p "$OUT"
# Strip for the APK; the unstripped copy in the build dir is kept for crash symbolication.
"$STRIP" --strip-unneeded -o "$OUT/libmain.so" "$BUILD_DIR/ShadowRecomp/libmain.so"
cp "$DXC" "$OUT/libdxcompiler.so"
# Mesa Turnip (built by build_turnip.sh) and the libadrenotools hooks that load it.
TURNIP="${SHADOW_RECOMP_TURNIP:-$ROOT/../deps/turnip-build/src/freedreno/vulkan/libvulkan_freedreno.so}"
cp "$TURNIP" "$OUT/libvulkan_freedreno.so"
for hook in hook_impl main_hook file_redirect_hook gsl_alloc_hook; do
  "$STRIP" --strip-unneeded -o "$OUT/lib$hook.so" "$(find "$BUILD_DIR/thirdparty/libadrenotools" -name "lib$hook.so" | head -1)"
done
cp "$NDK/toolchains/llvm/prebuilt/"*/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so "$OUT/"
ls -la "$OUT"
