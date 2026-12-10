# Shadow Recompiled DS — install guide

Shadow Recompiled DS is an unofficial Android fork of [Shadow Recompiled](https://github.com/FoxWorkshop/ShadowRecomp),
the PC port of the Xbox version of Shadow the Hedgehog (2005), made for dual-screen handhelds
such as the AYN Thor. The game plays on the top screen. The bottom screen shows an enemy
radar, the story route and a frame-rate counter.

It is not made or supported by the Shadow Recompiled team. Please don't report problems with
this fork to them.

**No game files are included. You need your own copy of the Xbox version of the game.** The
GameCube and PlayStation 2 versions won't work.

## What you need

- An Android 10 or newer device with a 64-bit Snapdragon chip and an Adreno 600- or
  700-series GPU. The app brings its own graphics driver (Mesa Turnip), which only supports
  these GPUs.
  - Tested on the AYN Thor Pro (Snapdragon 8 Gen 2). The Thor Lite (Snapdragon 865) should
    work but hasn't been tested.
  - On a single-screen device the game still runs; there's just no bottom screen.
- About 2.5 GB of free storage for the installed game, plus room for your game copy while
  installing.
- Your copy of the game: an Xbox disc image (`.iso`), or the extracted game folder with its
  `default.xbe`.
- A controller. Handhelds with built-in controls (like the Thor) just work.

## Installing

1. Copy your game `.iso` (or the extracted game folder) onto the device's own storage or its
   SD card, for example into `Download`.
2. Copy `ShadowRecompDS-<version>.apk` to the device and open it. If Android asks, allow your
   file manager to install unknown apps, then tap **Install**.
3. Open **Shadow Recompiled DS**. The installer starts.
4. Choose **Browse**. The first time, Android asks for **All files access**; turn it on for
   Shadow Recompiled DS, then go back to the game (Android may restart it) and choose
   **Browse** again.
5. In the file picker, go to the device storage (not "Recent" or another app) and pick your
   `.iso`, or the `default.xbe` inside your extracted folder.
6. The installer checks your files and copies the game into the app. This takes a few
   minutes. Once it's finished, you can delete the `.iso` if you need the space.

The very first launch after installing takes a little longer while the graphics driver
prepares its shaders. It saves them, so later launches start quickly.

## 120 fps on the AYN Thor

The game runs at your screen's highest refresh rate, up to 120 fps. Android keeps most games
at 60 Hz unless the system allows more, so on the Thor turn on 120 Hz in the quick-settings
tile for the peak refresh rate (or in the display settings) before you start the game.

The **FPS** tab on the bottom screen shows the frame rate the game is actually reaching.

## Bottom screen

Tap the tabs at the top of the bottom screen to switch between:

- **Radar**: enemies around Shadow, coloured by faction (Black Arms red, GUN blue, Eggman
  yellow, Artificial Chaos green). The arrow is Shadow, facing up. Tap the radar to change its range.
- **Story Route**: the stages you've played this story, where each of the current stage's
  missions leads, and the ending each final stage can reach.
- **FPS**: the game's frame rate.

The bottom screen uses the art and font from your own game files, so it only looks complete
once the game is installed.

## Your saves and settings

Everything the app keeps (the installed game, your saves and settings) is in:

```
Android/data/io.github.shadowrecompds/files/
```

- Saves are in the `save` folder. Copy it somewhere safe from time to time.
- **Uninstalling the app deletes this whole folder**, including your saves and the installed
  game. Back up `save` before you uninstall.
- Settings are in `config.toml`, and most of them can be changed in the game's options menu.

## Updating

Install the new APK over the old one; your saves and installed game stay. If Android says the
app "conflicts with an existing package", your installed copy was signed with a different key
(for example a test build): back up your `save` folder, uninstall, install the new version,
run the installer again and put `save` back.

## Troubleshooting

- **The file picker won't let the installer read the file.** Pick it from the device storage
  itself (internal storage or SD card), not from "Recent", Google Drive or another app, and
  check that All files access is on in Android's settings for Shadow Recompiled DS.
- **The game stays at 60 fps.** Turn on 120 Hz for the system (see above), then restart the
  game.
- **The installer rejects the game.** It needs the Xbox version and checks every file. A
  damaged or modified copy will fail; make a fresh copy from your disc.
- **The app closes right away.** Your GPU may not be supported by the bundled driver (see
  "What you need").

## Credits

Shadow Recompiled, the PC port this fork is built on, is the work of the FoxWorkshop team, led by
Sora with dreamsyntax, Sewer56 and many others: https://github.com/FoxWorkshop/ShadowRecomp.
This fork adds the Android port and the bottom screen. It was developed with AI assistance: Claude
(Anthropic's AI model) wrote most of the code and these docs, with tywill1027-bot directing and
testing it on an AYN Thor Pro.

## License and source code

Shadow Recompiled DS is free software under the GNU General Public License v3, like Shadow
Recompiled itself (`LICENSE.txt`). The libraries it bundles are listed with their licenses in
`THIRD_PARTY_LICENSES.txt`. The source code for this build is available at:
SOURCE_URL

## Building a release

For whoever builds the APK (see `android/README.md` for the full build):

1. Make a release key once, and keep it and its passwords safe and private. Every update must
   be signed with the same key, or users will have to uninstall (losing their saves) to update.

   ```
   keytool -genkeypair -v -keystore shadowrecompds-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias shadowrecompds
   ```

2. Create `android/keystore.properties` (it's ignored by git) next to the key:

   ```
   storeFile=../shadowrecompds-release.jks
   storePassword=...
   keyAlias=shadowrecompds
   keyPassword=...
   ```

   `storeFile` is relative to the `android` folder.

3. Set `versionCode` (one higher than the last release) and `versionName` in
   `android/app/build.gradle.kts`, then run:

   ```
   SHADOW_SOURCE_URL=<link to the source of this build> bash android/scripts/release.sh
   ```

   The release goes to `out/release/<version>/`: the APK, its SHA-256, this guide (with the
   source link filled in) and the license files.
