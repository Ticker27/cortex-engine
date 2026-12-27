#!/usr/bin/env bash
# Local host APK build (same commands as CI job "host").
# Prerequisites: JDK 17, Flutter 3.24.5, Gradle 8.11.1, Android SDK 35 + NDK 27.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT/apps/host"

flutter pub get
flutter analyze --no-fatal-infos

cd android
gradle wrapper --gradle-version 8.11.1
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease \
    --stacktrace --no-daemon

echo "APK(s):"
find app/build/outputs/apk -name '*.apk' -print
