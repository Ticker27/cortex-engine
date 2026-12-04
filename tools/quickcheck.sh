#!/usr/bin/env bash
# Fast local gate: no Gradle, no emulator, ~40s.
#
# The CI build is six minutes; most mistakes (stale imports, manifest/class
# mismatches, JNI table drift, a broken channel) are caught here first. Run it
# before every push:
#
#   tools/quickcheck.sh
#
# It compiles api/core/stub with kotlinc against a cached android.jar and runs
# the static audit. Native sources are syntax-checked with clang when present.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CACHE="${ROOT}/.cache"
mkdir -p "$CACHE"

ANDROID_JAR="${CACHE}/android-35.jar"
if [ ! -f "$ANDROID_JAR" ]; then
    echo "== downloading android.jar (platform-35) =="
    curl -sL --max-time 300 -o "${CACHE}/platform35.zip" \
        https://dl.google.com/android/repository/platform-35_r02.zip
    unzip -o -q "${CACHE}/platform35.zip" -d "${CACHE}/platform35"
    cp "${CACHE}/platform35/android-35/android.jar" "$ANDROID_JAR"
    rm -rf "${CACHE}/platform35" "${CACHE}/platform35.zip"
fi

KOTLINC="${KOTLINC:-kotlinc}"
command -v "$KOTLINC" >/dev/null || KOTLINC=/opt/kotlinc/bin/kotlinc

echo "== audit =="
python3 "${ROOT}/tools/audit.py"

# One compiler run for the engine tree: the modules reference each other, and
# three JVM startups cost more than compiling everything together.
echo "== kotlinc engine (api + core + stub) =="
"$KOTLINC" -nowarn -jvm-target 17 -classpath "${ANDROID_JAR}" \
    "${ROOT}"/engine/api/src/main/kotlin \
    "${ROOT}"/engine/core/src/main/kotlin \
    "${ROOT}"/engine/stub/src/main/kotlin -d "${CACHE}/engine.jar"

echo "== kotlinc guest =="
"$KOTLINC" -nowarn -jvm-target 17 -classpath "${ANDROID_JAR}" \
    "${ROOT}"/samples/guest/src/main/kotlin -d "${CACHE}/guest.jar"

if command -v clang++ >/dev/null; then
    echo "== clang native =="
    mkdir -p "${CACHE}/android-stub/android"
    cat > "${CACHE}/android-stub/android/log.h" <<'HEADER'
#pragma once
#define ANDROID_LOG_DEBUG 3
#define ANDROID_LOG_INFO  4
#define ANDROID_LOG_WARN  5
#define ANDROID_LOG_ERROR 6
static inline int __android_log_print(int p, const char* t, const char* f, ...) {
    (void)p; (void)t; (void)f; return 0;
}
HEADER
    JAVA_HOME_DIR="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
    clang++ -std=c++20 -fsyntax-only -Wall -Wextra -fno-exceptions -fno-rtti \
        -I"${CACHE}/android-stub" \
        -I"${JAVA_HOME_DIR}/include" -I"${JAVA_HOME_DIR}/include/linux" \
        "${ROOT}/engine/native/src/main/cpp/jni_bridge.cpp" \
        "${ROOT}/engine/native/src/main/cpp/io_policy.cpp" \
        "${ROOT}/engine/native/src/main/cpp/inline_hook.cpp"
fi

echo "quickcheck: clean"
