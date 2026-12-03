#!/usr/bin/env bash
# Builds in WSL's own file system (Gradle on /mnt is far too slow), from a mirror of this checkout.
# Usage: build-wsl.sh [gradle args...]   Default: a release APK for arm64 phones.
# LYRE_ABIS picks the CPUs (comma-separated; arm64-v8a when unset). APKs land in <repo>/../apk.
set -euo pipefail
source "$HOME/lyre-build/env.sh"
# The release key, as YMUSIC_ANDROID_*. Without it the build is debug-signed.
[ ! -f "$HOME/.lyre-signing/env.sh" ] || source "$HOME/.lyre-signing/env.sh"
export LYRE_ABIS="${LYRE_ABIS:-arm64-v8a}"
SRC="$(cd "$(dirname "$0")/../.." && pwd)"
DST="$HOME/lyre-build/Lyre"
mkdir -p "$DST"
rsync -a --delete --exclude='/.git/' --exclude='build/' --exclude='.gradle/' --exclude='.cxx/' --exclude='.kotlin/' \
    --exclude='/desktopRust/target/' --exclude='/androidApp/src/main/assets/' --exclude='local.properties' "$SRC/" "$DST/"
cd "$DST"
# The build reads the commit it was made from.
if [ ! -d .git ]; then git init -q && git -c user.name=lyre -c user.email=lyre@localhost commit -q --allow-empty -m build; fi
echo "sdk.dir=$ANDROID_HOME" > local.properties
sed -i 's/\r$//' gradlew
[ $# -gt 0 ] || set -- :androidApp:assembleRelease
bash ./gradlew -Dorg.gradle.daemon.idletimeout=600000 --max-workers=6 -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" \
    -Pkotlin.compiler.execution.strategy=in-process "$@"
mkdir -p "$SRC/../apk"
find androidApp/build/outputs/apk -name '*.apk' -newer local.properties -exec cp {} "$SRC/../apk/" \; 2>/dev/null || true
