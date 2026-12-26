#!/usr/bin/env bash
# Build the Android application and stage the already-existing libretro core.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to an Android NDK installation}"
export ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
# Android 15 requires 16 KiB page-aligned native libraries.
export RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384"

ABIS=(arm64-v8a armeabi-v7a x86 x86_64)
TRIPLES=(aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android)

# These are generated, ignored directories. Clean them so a failed or older
# build can never leave stale native libraries or release files behind.
rm -rf android/app/src/main/jniLibs dist

cargo ndk \
  -t arm64-v8a -t armeabi-v7a -t x86 -t x86_64 \
  --platform 28 \
  build -p vxpemu-libretro -p vxpemu-android --release

for index in "${!ABIS[@]}"; do
  abi="${ABIS[$index]}"
  triple="${TRIPLES[$index]}"
  destination="android/app/src/main/jniLibs/$abi"
  mkdir -p "$destination"
  cp "target/$triple/release/libvxpemu.so" "$destination/libvxpemu.so"
  cp "target/$triple/release/libvxpemu_android.so" "$destination/libvxpemu_android.so"
done

(
  cd android
  ./gradlew :app:assembleRelease
)

mkdir -p dist
apk="$(find android/app/build/outputs/apk/release -maxdepth 1 -name 'app-release.apk' -print -quit)"
if [[ -z "$apk" ]]; then
  echo "assembleRelease did not produce app-release.apk" >&2
  exit 1
fi
cp "$apk" dist/VxpEmu-0.1.0.apk
if command -v sha256sum >/dev/null 2>&1; then
  (cd dist && sha256sum VxpEmu-0.1.0.apk > VxpEmu-0.1.0.apk.sha256)
else
  (cd dist && shasum -a 256 VxpEmu-0.1.0.apk > VxpEmu-0.1.0.apk.sha256)
fi
printf 'Created dist/VxpEmu-0.1.0.apk and dist/VxpEmu-0.1.0.apk.sha256\n'
