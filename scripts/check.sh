#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
g++ -std=c++23 -Wall -Wextra -Werror tests/core.cpp -o "$tmp/core"
"$tmp/core"
# Run after npm run apk. Use the Kotlin compiler and Android libraries
# already resolved for this exact application build.
cache=${GRADLE_USER_HOME:-$HOME/.gradle}/caches
curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$tmp/json.jar"
cp="app/build/tmp/kotlin-classes/debug:$tmp/json.jar:$ANDROID_HOME/platforms/android-35/android.jar:$(find "$cache/modules-2/files-2.1" -name '*.jar' | paste -sd:):$(find "$cache/8.9/transforms" -name '*-runtime.jar' | paste -sd:)"
java -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$cp" tests/{Backup,Tools,Integration,Quotes}.kt -d "$tmp/checks.jar"
for t in Tools Backup Integration; do java -cp "$tmp/checks.jar:$cp" kg.tabls.${t}Kt; done
if [ "${ONLINE:-0}" = 1 ]; then java -cp "$tmp/checks.jar:$cp" kg.tabls.QuotesKt; fi
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose app/build/outputs/apk/debug/app-debug.apk
