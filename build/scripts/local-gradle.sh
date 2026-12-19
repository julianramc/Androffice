#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Euro-Office contributors
# SPDX-License-Identifier: AGPL-3.0-only

# Runs Gradle tasks of the app with the real editors, without Docker (after local-prepare.sh),
# again if the network failed, e.g. local-gradle.sh :appmanager:assembleDebug
# Needs JDK 17 (JAVA_HOME) and the Android SDK (ANDROID_HOME) with the NDK of libs.versions.toml.
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/../../documents-app-android/app_manager"
if [ -z "${JAVA_HOME:-}" ]; then
    for jdk in "$HOME"/.gradle/jdks/*-17-*; do [ -d "$jdk/bin" ] && export JAVA_HOME="$jdk"; done
fi
[ -n "${ANDROID_HOME:-}" ] || export ANDROID_HOME="${LOCALAPPDATA:-$HOME}/Android/Sdk"
log="$(mktemp)"
trap 'rm -f "$log"' EXIT
for _ in $(seq 1 12); do
    ./gradlew --console=plain -PwithNativeCore=true "$@" 2>&1 | tee "$log"
    status=${PIPESTATUS[0]}
    [ "$status" -eq 0 ] && exit 0
    grep -qE "Could not (GET|HEAD|resolve|download)|UnknownHost|timed out|Connection reset|Host desconocido" "$log" || exit "$status"
    sleep 5
done
exit 1
