# Release Process

## Android-only deliverable

VxpEmu's official releases contain **only an Android APK and its SHA-256
checksum**. No standalone desktop binary, libretro archive, ZIP, TAR, iOS,
webOS, Switch, Vita, or browser bundle is published as a project release.

The current artifact names are:

- `VxpEmu-0.1.0.apk`
- `VxpEmu-0.1.0.apk.sha256`

The APK is universal across `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`
and supports Android 9 (API 28) and newer. The core and JNI bridge are inside
the APK; there is no separate core download.

## Versioning

The Rust workspace version in `Cargo.toml` and the Android
`versionName`/`versionCode` in `android/app/build.gradle` are release
metadata. Update them together, and update the artifact filename in
`scripts/build-android-apk.sh` and the release notes if the version changes.
Releases are tagged `vX.Y.Z` on `master`.

## Tagged release

Pushing a `v*` tag runs `release.yml`. That workflow calls the same
`android.yml` build used for pull requests, downloads its artifact, verifies
that it contains exactly the APK and checksum, and publishes those two files
to the GitHub release. It does not build or attach other platform artifacts.

The release must be signed. Production signing values are supplied through
the `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
and `ANDROID_KEY_PASSWORD` secrets. CI's ephemeral key is only a fallback for
installable development artifacts; it is not a production signing identity.

## Rolling nightly

The `nightly-build` workflow uses the same Android build and publishes a
rolling `nightly-build` prerelease containing only the APK and checksum. It
never adds core archives or other platform bundles.

## Checklist

1. Update the Rust and Android version metadata together.
2. Update `docs/Game-Compatibility.md` with titles verified since the last
   release.
3. Confirm the Android workflow and the existing Rust checks are green.
4. Confirm the release signing secret is configured and protected.
5. Tag and push `vX.Y.Z`.
6. Verify the release has exactly two assets and run
   `sha256sum -c VxpEmu-0.1.0.apk.sha256` on the downloaded files.
7. Test installation on at least one 64-bit and, when available, one 32-bit
   Android device; confirm folder import and original game icons work.
