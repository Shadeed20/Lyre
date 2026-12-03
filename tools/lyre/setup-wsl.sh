#!/usr/bin/env bash
# One-time build environment for Lyre inside WSL. Needs no root: everything lands in ~/lyre-build.
set -euo pipefail
ROOT="$HOME/lyre-build"
NDK=28.2.13676358
FFMPEG_REF=$(sed -n 's/^ *FFMPEG_BUILD_REF: //p' "$(dirname "$0")/../../.github/workflows/release.yml")
mkdir -p "$ROOT" && cd "$ROOT"

if [ ! -x bin/micromamba ]; then
    mkdir -p bin
    curl -fsSL -o bin/micromamba https://github.com/mamba-org/micromamba-releases/releases/latest/download/micromamba-linux-64
    chmod +x bin/micromamba
fi
export MAMBA_ROOT_PREFIX="$ROOT/mamba"
if [ ! -x "$MAMBA_ROOT_PREFIX/envs/lyre/bin/cmake" ]; then
    bin/micromamba create -y -n lyre -c conda-forge openjdk=21 nodejs=22 cmake=3.31 ninja meson make gcc gxx \
        nasm autoconf automake libtool pkg-config patchelf unzip m4 perl bzip2 diffutils patch
fi

SDK="$ROOT/android-sdk"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    mkdir -p "$SDK/cmdline-tools"
    curl -fsSL -o clt.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
    "$MAMBA_ROOT_PREFIX/envs/lyre/bin/unzip" -q clt.zip -d "$SDK/cmdline-tools"
    mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
    rm clt.zip
fi
export JAVA_HOME="$MAMBA_ROOT_PREFIX/envs/lyre/lib/jvm"
[ -d "$JAVA_HOME" ] || JAVA_HOME="$MAMBA_ROOT_PREFIX/envs/lyre"
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" --install "platform-tools" "platforms;android-36" "build-tools;36.0.0" "ndk;$NDK" > /dev/null

if [ ! -d ffmpeg-build ]; then
    git clone -q --recursive --shallow-submodules https://github.com/ymusic-io/ffmpeg-build
fi
git -C ffmpeg-build checkout -q "$FFMPEG_REF"
git -C ffmpeg-build submodule update -q --init --recursive --depth 1

cat > env.sh <<ENV
export MAMBA_ROOT_PREFIX="$MAMBA_ROOT_PREFIX"
export JAVA_HOME="$JAVA_HOME"
export ANDROID_HOME="$SDK"
export ANDROID_NDK_ROOT="$SDK/ndk/$NDK"
export PATH="\$JAVA_HOME/bin:$MAMBA_ROOT_PREFIX/envs/lyre/bin:$SDK/platform-tools:/usr/local/bin:/usr/bin:/bin"
ENV
echo "setup done"
