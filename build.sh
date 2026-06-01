#!/usr/bin/env bash
set -euo pipefail

./gradlew assembleDebug

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

if [[ -f "$APK_PATH" ]]; then
  echo "APK: $APK_PATH"
else
  echo "APK not found at $APK_PATH"
  exit 1
fi
