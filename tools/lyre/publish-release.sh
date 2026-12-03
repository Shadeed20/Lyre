#!/usr/bin/env bash
# Prepares a GitHub release, and publishes it only when told to.
# Usage: publish-release.sh <notes-file> [--publish]
#   Without --publish it only writes <repo>/../release/v<version>/: the APKs and one update-<abi>.json each.
#   With --publish it creates the release those files belong to; every installed Lyre is then offered it.
# Needs bash, sha256sum and node; --publish also needs `gh`, signed in. Build the APKs first (build-wsl.sh), with
# lyre.versionName and lyre.versionCode raised in gradle.properties.
set -euo pipefail
REPO="Shadeed20/Lyre"
SRC="$(cd "$(dirname "$0")/../.." && pwd)"
NOTES="${1:?usage: publish-release.sh <notes-file> [--publish]}"
NOTES="$(cd "$(dirname "$NOTES")" && pwd)/$(basename "$NOTES")"
prop() { sed -n "s/^$1=//p" "$SRC/gradle.properties" | tr -d '\r'; }
VERSION="$(prop lyre.versionName)"
CODE="$(prop lyre.versionCode)"
[ -n "$VERSION" ] && [ -n "$CODE" ] || { echo "no lyre.version* in gradle.properties" >&2; exit 1; }
TAG="v$VERSION"
OUT="$SRC/../release/$TAG"
rm -rf "$OUT" && mkdir -p "$OUT"
shopt -s nullglob
APKS=()
# Emulator builds (x86_64) are never published.
for abi in arm64-v8a armeabi-v7a; do
    apk="$SRC/../apk/Lyre-$VERSION-$abi-release.apk"
    [ -f "$apk" ] || continue
    name="$(basename "$apk")"
    cp "$apk" "$OUT/$name"
    APKS+=("$OUT/$name" "$OUT/update-$abi.json")
    VERSION="$VERSION" CODE="$CODE" SIZE="$(wc -c < "$apk" | tr -d ' ')" SHA="$(sha256sum "$apk" | cut -c1-64)" \
    URL="https://github.com/$REPO/releases/download/$TAG/$name" PAGE="https://github.com/$REPO/releases/tag/$TAG" \
    node -e '
        const e = process.env;
        const notes = require("fs").readFileSync(0, "utf8").trim();
        console.log(JSON.stringify({ versionCode: Number(e.CODE), versionName: e.VERSION, notes, url: e.URL,
            size: Number(e.SIZE), sha256: e.SHA, changelogUrl: e.PAGE, downloadPage: e.PAGE }, null, 2));
    ' < "$NOTES" > "$OUT/update-$abi.json"
done
[ ${#APKS[@]} -gt 0 ] || { echo "no release APK of $VERSION in apk/: build it first" >&2; exit 1; }
ls -l "$OUT"
if [ "${2:-}" != "--publish" ]; then
    echo "Nothing uploaded. Add --publish to release $TAG."
    exit 0
fi
gh release create "$TAG" --repo "$REPO" --title "Lyre $VERSION" --notes-file "$NOTES" "${APKS[@]}"
