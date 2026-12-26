# VxpEmu for Android

<p align="center">
  <img src="res/logo-banner.png" alt="VxpEmu" width="600">
</p>

<p align="center">
  <a href=".github/workflows/android.yml"><img src="https://github.com/sawyer-dad/VxpEmudash/actions/workflows/android.yml/badge.svg" alt="Android APK CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL%203.0-blue.svg" alt="License: GPL 3.0"></a>
  <a href="docs/Game-Compatibility.md"><img src="https://img.shields.io/badge/Android-9%2B%20(API%2028)-4F8CFF" alt="Android 9 or newer"></a>
</p>

VxpEmu is a native Android emulator for the Vogins VRE and MediaTek MRE
feature-phone application platforms. It runs `.vxp` and legacy `.axf`
packages through the existing Rust **libretro core**. The Android application
is a frontend and integration layer: it does not reimplement the CPU,
package loader, guest API bridge, renderer, or save-state engine.

## Android release

The official project release contains **only these two files**:

- `VxpEmu-0.1.0.apk` — the signed, universal Android application
- `VxpEmu-0.1.0.apk.sha256` — its SHA-256 checksum

There is no separate RetroArch core download, ZIP, TAR archive, or desktop
binary in the Android release. The required `libvxpemu.so` core and the JNI
frontend are packaged inside the APK for every supported ABI.

Install the APK on **Android 9 (API 28) or newer**. The APK includes 32-bit
and 64-bit native libraries for `arm64-v8a`, `armeabi-v7a`, `x86`, and
`x86_64`. Native libraries are linked with 16 KiB page alignment for recent
Android releases.

Verify the download before installing it:

```bash
sha256sum -c VxpEmu-0.1.0.apk.sha256
```

## First launch and game library

1. Open VxpEmu and choose **Import game folder** when prompted.
2. Select a folder containing `.vxp` or `.axf` files with Android's folder
   picker. The app uses the Storage Access Framework and does not request
   broad storage access.
3. Folders are scanned recursively. Each package appears in the Material
   library with its title, format, screen hint, size, and **original artwork
   extracted from the package's `.vm_res` resources** when available.
4. Tap a game to open it. Use **Rescan** after adding or removing packages,
   or **Forget imported folder** in Settings to start over.

The folder permission is remembered when the document provider supports it.
Because the libretro core requires a real full path, the selected package is
copied to app-private runtime storage immediately before it is opened. The
original folder remains the source of the library; no game files are uploaded
or modified.

## Included Android features

- Material 3 library, search, Settings, About, empty states, and adaptive app
  icons using the VxpEmu branding
- Original package-icon extraction for regular, compressed, ELF `.vxp`, and
  legacy `.axf` packages
- RGB565 video at the core's 30 FPS rate
- Feature-phone directional, OK, soft-key, digit, `*` and `#` controls
- Physical keyboard, gamepad and analog-stick mapping, plus direct touch/pen input
- Optional core-rendered virtual phone keypad: a portrait dock or landscape
  side rails, with an Android fallback keypad when it is disabled
- Save states and persistent guest files in app-private storage
- Automatic screen detection from package paths plus fixed screen profiles
- Keep-screen-on option and portrait/landscape-aware keypad layout

The current core does not produce guest audio or online network services.
Compatibility remains package-dependent; consult the
[compatibility list](docs/Game-Compatibility.md) for tested titles and known
limitations rather than treating every package as guaranteed to run.

## Controls

| Android input | VRE/MRE input |
| --- | --- |
| D-pad or arrow keys | Directions |
| Enter / DPAD center | OK / confirm |
| X / Z | Left / right soft key |
| S / A | `*` / `#` |
| Number keys | Digit keys |
| Gamepad face buttons / sticks | Soft keys, symbols, directions, and analog directions |
| Touch on the game | Pen/touch event |
| On-screen keypad | The corresponding phone key |

The gameplay screen also provides **Save state**, **Load state**, and
**Restart** actions. Guest-created files persist when **Save guest files** is
enabled in Settings.

## Build from source

Requirements:

- Rust stable and `cargo-ndk`
- Android NDK r27c
- JDK 17 and Android SDK 35
- Android targets `aarch64-linux-android`, `armv7-linux-androideabi`,
  `i686-linux-android`, and `x86_64-linux-android`

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi \
  i686-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
./scripts/build-android-apk.sh
```

The script builds the existing `vxpemu-libretro` core and the new
`vxpemu-android` JNI bridge, stages both libraries for all four ABIs, and
runs the Gradle release build. Generated native libraries and build outputs
are ignored by Git.

For a signed local release, provide a keystore through the environment:

```bash
export ANDROID_KEYSTORE_PATH=/secure/path/release.keystore
export ANDROID_KEYSTORE_PASSWORD='...'
export ANDROID_KEY_ALIAS='...'
export ANDROID_KEY_PASSWORD='...'
./scripts/build-android-apk.sh
```

CI creates an ephemeral signing key only when production signing variables
are not configured. Keep production keys in your secret manager, never in
this repository. The resulting `dist/` directory intentionally contains only
the APK and its `.sha256` file.

## Project layout

| Path | Purpose |
| --- | --- |
| `crates/vxpemu-core` | Platform-independent emulator, package parser, renderer, input, and save states |
| `crates/vxpemu-libretro` | Existing libretro `libvxpemu.so` core; reused unchanged by the app |
| `crates/vxpemu-android` | Thin JNI/libretro frontend and read-only package-icon inspector |
| `android/` | Kotlin Material UI, SAF library, settings, gameplay, and Gradle configuration |
| `scripts/build-android-apk.sh` | Reproducible multi-ABI APK and checksum build |

## Documentation

- [Android APK guide](docs/Android-Libretro-Core.md)
- [Release process](docs/Release-Process.md)
- [VXP/AXF package format](docs/Vxp-Format.md)
- [Game compatibility](docs/Game-Compatibility.md)
- [Architecture](docs/architecture.md)
- [RetroArch core controls and options](docs/RetroArch-Core.md)

VxpEmu is distributed under the [GPL-3.0-or-later](LICENSE) license.
