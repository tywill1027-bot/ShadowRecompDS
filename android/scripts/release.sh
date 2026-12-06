#!/usr/bin/env bash
# Builds a shareable release into out/release/<version>/: the signed APK, its SHA-256,
# the install guide and the licenses of everything the APK bundles.
# Usage: SHADOW_SOURCE_URL=<link to this build's source> release.sh [--no-build]
#        (--no-build reuses the last native build)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DEPS="$ROOT/../deps"
VCPKG="$ROOT/out/build/android-arm64-release/vcpkg_installed/arm64-android/share"
JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21}"
export JAVA_HOME
BUILD_TOOLS="$(ls -d "$LOCALAPPDATA/Android/Sdk/build-tools/"* | sort -V | tail -1)"

# The GPL requires the source to be available to everyone who gets the APK.
if [ -z "${SHADOW_SOURCE_URL:-}" ]; then
  echo "Set SHADOW_SOURCE_URL to where this build's source code is published." >&2
  exit 1
fi

if [ ! -f "$ROOT/android/keystore.properties" ]; then
  echo "android/keystore.properties is missing, so the APK would be signed with the debug key." >&2
  echo "Create a release key first (see android/INSTALL.md, \"Building a release\")." >&2
  exit 1
fi

if [ "${1:-}" != "--no-build" ]; then
  bash "$ROOT/android/scripts/build_native.sh" > "$ROOT/out/build-android.log" 2>&1 || {
    grep -E "error:|FAILED" "$ROOT/out/build-android.log" | head -30; exit 1; }
fi
bash "$ROOT/android/scripts/stage_jnilibs.sh" > /dev/null
(cd "$ROOT/android" && ./gradlew clean assembleRelease -q --console=plain 2>&1 | grep -iv "deprecat\|warning-mode\|userguide\|^$" || true)

APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
VERSION="$(grep -o 'versionName = "[^"]*"' "$ROOT/android/app/build.gradle.kts" | cut -d'"' -f2)"
OUT="$ROOT/out/release/$VERSION"
rm -rf "$OUT"; mkdir -p "$OUT"
NAME="ShadowRecompDS-$VERSION.apk"
cp "$APK" "$OUT/$NAME"

# Refuse to ship a debug-signed or debuggable APK.
CERTS="$("$BUILD_TOOLS/apksigner.bat" verify --print-certs "$(cygpath -w "$OUT/$NAME")" 2>&1)" || { echo "$CERTS"; exit 1; }
if grep -q "CN=Android Debug" <<<"$CERTS"; then echo "APK is signed with the debug key" >&2; exit 1; fi
if "$BUILD_TOOLS/aapt2.exe" dump badging "$(cygpath -w "$OUT/$NAME")" | grep -q "application-debuggable"; then
  echo "APK is debuggable" >&2; exit 1; fi

(cd "$OUT" && sha256sum "$NAME" > "$NAME.sha256")
sed "s|^SOURCE_URL\$|$SHADOW_SOURCE_URL|" "$ROOT/android/INSTALL.md" > "$OUT/INSTALL.md"

# Licenses: the game code is GPL-3.0; the APK also bundles these libraries.
{
  echo "Shadow Recompiled DS $VERSION bundles the following third-party software."
  echo "Shadow Recompiled DS itself is licensed under the GNU GPL v3 (LICENSE.txt)."
  section() {
    printf '\n\n==============================================================================\n%s\n==============================================================================\n\n' "$1"
  }
  for f in "$ROOT"/thirdparty/{SDL,SDL_mixer,concurrentqueue,ddspp,imgui,implot,libadrenotools,msdf-atlas-gen,plume,rapidhash,rapidjson,stb,unordered_dense}/[Ll][Ii][Cc][Ee][Nn][Ss][Ee]* \
           "$ROOT"/tools/{XboxRecomp/LICENSE.md,XboxRecomp2/LICENSE,XShaderRecomp/LICENSE.md} \
           "$VCPKG"/{brotli,bzip2,freetype,libpng,zlib}/copyright \
           "$DEPS/dxc/LICENSE.TXT" "$DEPS/mesa/docs/license.rst"; do
    [ -f "$f" ] || { echo "missing license: $f" >&2; exit 1; }
    name="${f#"$ROOT"/thirdparty/}"; name="${name#"$ROOT"/tools/}"; name="${name#"$VCPKG"/}"; name="${name#"$DEPS"/}"
    section "${name%%/*}"
    cat "$f"
  done
  section o1heap
  sed -n '1,/^\/\/ Authors:/p' "$ROOT/thirdparty/o1heap/o1heap.h"
} > "$OUT/THIRD_PARTY_LICENSES.txt"
cp "$ROOT/LICENSE" "$OUT/LICENSE.txt"

echo "Release $VERSION in $OUT:"
ls -1 "$OUT"
grep -m1 "SHA-256" <<<"$CERTS" | sed 's/^/  signing key /'
