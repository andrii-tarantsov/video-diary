#!/usr/bin/env bash
# Runs inside the CI emulator: installs the app and the test, runs it, collects screenshots.
set -euo pipefail

# Data of an earlier run (notes of another test account) would change what the tests see.
adb uninstall dev.videodiary >/dev/null 2>&1 || true
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# Android shows a one-time "Viewing full screen" hint that covers the app; mark it as seen.
adb shell settings put secure immersive_mode_confirmations confirmed

adb logcat -c
adb shell am instrument -w dev.videodiary.test/androidx.test.runner.AndroidJUnitRunner | tee smoke-result.txt

adb pull /sdcard/Android/data/dev.videodiary/files/screens screenshots || true
adb logcat -d > screenshots/logcat.txt 2>/dev/null || adb logcat -d > logcat.txt

grep -q "^OK (" smoke-result.txt
