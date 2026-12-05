#!/usr/bin/env bash
# Configures (if needed) and builds libmain.so for Android arm64.
# Usage: build_native.sh [extra ninja args...]
# Env: ANDROID_NDK_HOME (defaults to the SDK's NDK 30) and
#      SHADOW_RECOMP_ANDROID_DXCOMPILER (defaults to ../deps/dxc-build-android).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
to_cmake_path() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }

export VCPKG_ROOT="$(to_cmake_path "$ROOT/thirdparty/vcpkg")"
export ANDROID_NDK_HOME="$(to_cmake_path "${ANDROID_NDK_HOME:-$LOCALAPPDATA/Android/Sdk/ndk/30.0.16248370}")"
export SHADOW_RECOMP_ANDROID_DXCOMPILER="$(to_cmake_path "${SHADOW_RECOMP_ANDROID_DXCOMPILER:-$ROOT/../deps/dxc-build-android/libdxcompiler.stripped.so}")"

BUILD_DIR="$ROOT/out/build/android-arm64-release"
cd "$ROOT"
# Submodule patches the Android build relies on, applied once.
for patch in "$ROOT"/android/patches/*.patch; do
  sub="thirdparty/$(basename "$patch" | cut -d- -f1)"
  if ! git -C "$sub" apply --reverse --check "$patch" 2>/dev/null; then
    git -C "$sub" apply "$patch"
  fi
done
if [ ! -f "$BUILD_DIR/build.ninja" ]; then
  cmake --preset android-arm64-release
fi
cmake --build "$BUILD_DIR" --target ShadowRecomp -- "$@"
