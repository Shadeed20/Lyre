#!/usr/bin/env bash
# Builds the FFmpeg packs the app links against. Usage: ffmpeg-wsl.sh [abi...] (default: arm64-v8a)
set -euo pipefail
source "$HOME/lyre-build/env.sh"
cd "$HOME/lyre-build/ffmpeg-build"
# ffmpeg and its dependencies are cross-compiled; conda's host compiler must not leak into them.
unset CC CXX AR LD CFLAGS CXXFLAGS LDFLAGS CPPFLAGS PKG_CONFIG_PATH
for abi in "${@:-arm64-v8a}"; do
    [ -f "out/android-$abi/pack/libffmpeg.so" ] && { echo "$abi: already built"; continue; }
    scripts/build-android.sh "$abi"
done
