# Shadow Recompiled DS — Android build

Android (arm64) build of Shadow Recompiled, aimed at dual-screen handhelds such as
the AYN Thor. Milestone 1 runs the game single-screen on the top display.

## What you need

- Android SDK with NDK `30.0.16248370`, platform 35, build-tools 35
- CMake 3.20+ and Ninja
- Visual Studio 2022 Build Tools with the **C++ ATL** component, and LLVM (`clang-cl`)
  installed at `C:\Program Files\LLVM` (only for the host tool builds)
- JDK 17 or 21 for Gradle
- `default.xbe` from your own copy of the game in `ShadowRecompLib/private/`

## 1. Host tools (once)

```bat
android\scripts\build_host_tools.bat
```

Builds `file_to_c.exe` into `out/host-tools/bin`.

## 2. DXC for Android (once)

The game converts some Xbox shaders while it runs, so it needs Microsoft's
shader compiler (DXC) on the device. There's no official Android build, so build it:

```bat
git clone --depth 1 --branch v1.9.2609 --recurse-submodules --shallow-submodules https://github.com/microsoft/DirectXShaderCompiler deps\dxc
android\scripts\build_dxc_host_tblgen.bat deps\dxc deps\dxc-build-host
bash android/scripts/build_dxc_android.sh deps/dxc deps/dxc-build-host deps/dxc-build-android
```

The result is `deps/dxc-build-android/libdxcompiler.stripped.so`.

## 2b. Turnip Vulkan driver (once)

The stock Adreno driver has no `shaderInt64`, which the recompiled shaders need, so the APK
bundles Mesa's Turnip driver and loads it through libadrenotools (`thirdparty/libadrenotools`).
Build it from a Mesa release (tested with 26.3.1) with meson, mako and pyyaml on PATH, and
flex/bison (on Windows: `winget install WinFlexBison.win_flex_bison`):

```bash
bash android/scripts/build_turnip.sh <mesa-src> ../deps/turnip-build
```

`stage_jnilibs.sh` picks up `../deps/turnip-build/src/freedreno/vulkan/libvulkan_freedreno.so`
(override with `SHADOW_RECOMP_TURNIP`). Set `SHADOW_USE_SYSTEM_VULKAN=1` to skip it.
`build_native.sh` also applies `android/patches/*.patch` to their submodules (plume needs a
hook to use the custom driver).

## 3. Game library

```bash
export ANDROID_NDK_HOME="$LOCALAPPDATA/Android/Sdk/ndk/30.0.16248370"
export SHADOW_RECOMP_ANDROID_DXCOMPILER=<path to libdxcompiler.stripped.so>
cmake --preset android-arm64-release
cmake --build out/build/android-arm64-release --target ShadowRecomp
```

## 4. APK

```bash
bash android/scripts/stage_jnilibs.sh   # copies libmain.so, libdxcompiler.so, libc++_shared.so, Turnip and the adrenotools hooks
cd android && ./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## 5. Game files

The app keeps everything in its external files folder:
`/storage/emulated/0/Android/data/io.github.shadowrecompds/files/`.

On first launch the installer asks for an Xbox ISO or the `default.xbe` of an extracted copy.
Browse asks once for "All files access" (Android kills and restarts the app when it is granted),
then opens the system file picker. Pick the file from the device's own storage (internal or SD
card) rather than Recent or another app, so the installer can read it by path.

Without the installer, an installed `game` folder from a PC install can also be pushed directly:

```bash
adb push <PC install>/game /storage/emulated/0/Android/data/io.github.shadowrecompds/files/
```

Logs: `adb logcat -s ShadowRecomp SDL`.

## 120 fps

The game asks for the top screen's fastest refresh rate and caps its frame rate to it (`FPS = 120`
by default on Android, with VSync on). Android won't go above the system's peak refresh rate, so
on the AYN Thor turn on 120 Hz with the "peak refresh rate" quick-settings tile or the display
settings.

Over adb, set both values: the Thor's firmware only applies a refresh-rate change once both
`peak_refresh_rate` and `min_refresh_rate` have changed (the minimum can stay at 60). Writing the
exact text a setting already holds isn't a change, so if `adb shell settings get system min_refresh_rate`
already prints `60`, write `60.0` instead.

```bash
adb shell settings put system peak_refresh_rate 120.0
adb shell settings put system min_refresh_rate 60
```
