# Android APK

VxpEmu's official Android deliverable is a single installable application:
`VxpEmu-0.1.0.apk`, accompanied only by `VxpEmu-0.1.0.apk.sha256`.
The application embeds the existing `libvxpemu.so` libretro core and its own
JNI frontend. Users do not install a separate core or configure RetroArch.

> **Compatibility:** experimental and package-dependent. See
> [Game Compatibility](Game-Compatibility.md). The current core does not
> produce guest audio or online network services.

## Requirements

- Android 9 (API 28) or newer
- A device ABI included in the APK: `arm64-v8a`, `armeabi-v7a`, `x86`, or
  `x86_64` (32-bit and 64-bit support)
- A folder containing `.vxp` or `.axf` packages

The native libraries use 16 KiB page alignment for Android 15 and later.

## Install and verify

Download the APK and its checksum from the project release, then run:

```bash
sha256sum -c VxpEmu-0.1.0.apk.sha256
```

Install `VxpEmu-0.1.0.apk` using your device's normal Android package
installer flow. No storage permission prompt is required for the game
library: the app uses Android's Storage Access Framework (SAF).

## Import a folder

1. Launch VxpEmu.
2. Choose **Import game folder** in the first-launch dialog or library.
3. Select the folder containing your packages. Subfolders are scanned
   recursively, up to the library's safety limits.
4. The Material library lists each package with its detected title, format,
   resolution hint, size, and original resource icon when one can be decoded.
5. Tap **Rescan** after changing the folder contents. **Forget imported
   folder** in Settings clears the remembered SAF location.

The app reads package bytes through `ContentResolver`; it does not need
`READ_EXTERNAL_STORAGE` or `MANAGE_EXTERNAL_STORAGE`. Package inspection is
capped at 64 MiB per file for metadata/icon extraction, and the library keeps
at most 2,000 entries and 12 levels of subfolders. Larger packages remain
launchable but may use the generic icon.

When a game is opened, the app copies the selected package to a private
runtime directory because the libretro core's `need_fullpath` contract requires
a real filesystem path. The copy is refreshed from the selected source. Guest
save data and save states remain in separate app-private directories.

## Gameplay and settings

The core supplies RGB565 video at 30 FPS, feature-phone keypad events, pen
input, optional virtual-keypad composition, save states, and guest-file
persistence. The Android frontend supplies:

- direct touch coordinates as libretro pointer input;
- keyboard, gamepad/analog-stick, and on-screen keypad input;
- portrait/landscape orientation for the core's keypad layout;
- save-state and restart actions;
- persistent guest-file storage and screen-profile selection.

Settings include **Virtual phone keypad**, **Save guest files**,
**Keep screen on while playing**, and **Screen profile**. The core's virtual
keypad is drawn below a portrait game or in side rails in landscape. Disabling
it shows the Android fallback keypad instead.

## Build the APK

Install Rust, `cargo-ndk`, JDK 17, Android SDK 35, and Android NDK r27c. Add
the four Rust Android targets and run:

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi \
  i686-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
./scripts/build-android-apk.sh
```

The script performs these steps without changing core emulator logic:

1. Builds `vxpemu-libretro` and `vxpemu-android` for all four ABIs with
   `--platform 28` and `-Wl,-z,max-page-size=16384`.
2. Stages `libvxpemu.so` and `libvxpemu_android.so` in the corresponding
   Gradle `jniLibs` directories.
3. Runs `./gradlew :app:assembleRelease` in `android/`.
4. Writes only `dist/VxpEmu-0.1.0.apk` and
   `dist/VxpEmu-0.1.0.apk.sha256` as release outputs.

For signing, set `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. CI uses an ephemeral key only
when those production values are absent. Never commit a keystore or password.

## Native integration notes

`crates/vxpemu-android` dynamically loads the already-built
`libvxpemu.so` and calls the libretro ABI. It does not contain another emulator
implementation. The read-only package inspector uses `vxpemu-core` solely for
metadata and resource artwork. Video callbacks copy RGB565 frames to Android;
input callbacks expose RetroPad, keyboard, and pointer state; serialization
callbacks expose the core's existing save-state format.

If native initialization fails, check that the APK contains the libraries for
the device ABI and that the device is Android 9 or newer. Logcat uses the
`VxpEmu` tag.
