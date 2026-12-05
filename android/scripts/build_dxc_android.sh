#!/usr/bin/env bash
# Stage 2 of the DXC Android cross-build: builds libdxcompiler.so for arm64-v8a.
# Usage: build_dxc_android.sh <dxc-source-dir> <host-tblgen-build-dir> <build-dir>
# Needs ANDROID_NDK_HOME (or the default SDK location) and Ninja on PATH.
set -euo pipefail

DXC_SRC="${1:?dxc source dir}"
HOST_BUILD="${2:?host tblgen build dir}"
BUILD_DIR="${3:?android build dir}"
NDK="${ANDROID_NDK_HOME:-$LOCALAPPDATA/Android/Sdk/ndk/30.0.16248370}"
EXE=""
abspath() { (cd "$1" && pwd -P); }
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) EXE=".exe"; abspath() { cygpath -m "$(cd "$1" && pwd -P)"; } ;;
esac
DXC_SRC="$(abspath "$DXC_SRC")"
HOST_BUILD="$(abspath "$HOST_BUILD")"
mkdir -p "$BUILD_DIR"; BUILD_DIR="$(abspath "$BUILD_DIR")"

cmake -S "$DXC_SRC" -B "$BUILD_DIR" -G Ninja \
  -C "$DXC_SRC/cmake/caches/PredefinedParams.cmake" \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-29 \
  -DANDROID_STL=c++_shared \
  -DLLVM_TABLEGEN="$HOST_BUILD/bin/llvm-tblgen$EXE" \
  -DCLANG_TABLEGEN="$HOST_BUILD/bin/clang-tblgen$EXE" \
  -DHLSL_INCLUDE_TESTS=OFF -DSPIRV_BUILD_TESTS=OFF -DLLVM_INCLUDE_TESTS=OFF \
  -DCLANG_INCLUDE_TESTS=OFF -DLLVM_APPEND_VC_REV=OFF \
  -DLLVM_ENABLE_ASSERTIONS=OFF -DHLSL_OPTIONAL_PROJS_IN_DEFAULT=OFF

cmake --build "$BUILD_DIR" --target dxcompiler
"$NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip$EXE" --strip-unneeded \
  -o "$BUILD_DIR/libdxcompiler.stripped.so" "$BUILD_DIR/lib/libdxcompiler.so"
echo "DXC_ANDROID_OK $BUILD_DIR/libdxcompiler.stripped.so"
