# Building Lyre on Windows

Lyre is a personal fork of [YMusicV4](https://github.com/ymusic-io/YMusicV4) (GPL-3.0). It builds in WSL, without root.

1. Once: `bash tools/lyre/setup-wsl.sh` installs the toolchain, the Android SDK and NDK, and the FFmpeg sources under
   `~/lyre-build`.
2. Once per CPU: `bash tools/lyre/ffmpeg-wsl.sh arm64-v8a` (also `x86_64` for an emulator).
3. Every build: `bash tools/lyre/build-wsl.sh` mirrors the checkout into WSL and builds a release APK into `../apk`.
   Its arguments replace the Gradle tasks; `LYRE_ABIS` picks the CPUs (default `arm64-v8a`).

Debug builds crash on purpose when the engine thread stalls; on a slow emulator use a release build.

Releases are signed with the key `~/.lyre-signing/env.sh` names (`YMUSIC_ANDROID_*`, read by `AndroidSigning.kt`); without it,
with WSL's debug key. Keep a backup: an APK signed with another key can't update an installed one.

## Releasing

Installed copies update themselves from this repository's GitHub releases (`LyreReleases.kt`).

1. Raise `lyre.versionName` and `lyre.versionCode` in `gradle.properties`; the code must grow, or phones ignore the release.
   Check that the root README lists any new major difference from YMusic, and thanks any new library.
2. Build (step 3 above).
3. Write short notes to a file (the update dialog shows 7 lines), then `bash tools/lyre/publish-release.sh notes.md`
   to check the files it makes, and once more with `--publish` to release them.

The APK must be signed with the same key as the installed one.

## Upstream

To take upstream changes: `git fetch upstream`, then merge `upstream/master`.
The root README is Lyre's own: keep it in a conflict.
