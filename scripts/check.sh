#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK path}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
g++ -std=c++23 -Wall -Wextra -Werror tests/core.cpp -o "$tmp/core"
"$tmp/core"
gradle --no-daemon --stacktrace :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
apk=app/build/outputs/apk/debug/app-debug.apk
tools="$ANDROID_HOME/build-tools/35.0.0"
"$tools/apksigner" verify --verbose "$apk"
"$tools/zipalign" -c -P 16 4 "$apk"
unzip -tq "$apk"
for packaged in "$apk" "$(ls -t app/build/outputs/apk/release/app-release*.apk | head -1)"; do
    unzip -p "$packaged" assets/symbols > "$tmp/catalog"
    gzip -dc app/src/main/assets/symbols.gz | cmp - "$tmp/catalog"
    unzip -p "$packaged" assets/coins.txt | cmp - app/src/main/assets/coins.txt
done
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
    unzip -p "$apk" "lib/$abi/libtabls.so" > "$tmp/$abi.so"
    test -s "$tmp/$abi.so"
done
mkdir -p dist
cp "$apk" dist/Tabls.apk
sha256sum dist/Tabls.apk
