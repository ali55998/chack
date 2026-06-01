#!/usr/bin/env bash
set -euo pipefail

sudo apt-get update
sudo apt-get install -y openjdk-17-jdk unzip wget

ANDROID_SDK_ROOT="/usr/local/android-sdk"
mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"

cd /tmp
wget -q https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -O cmdline-tools.zip
rm -rf "$ANDROID_SDK_ROOT/cmdline-tools/latest"
unzip -q cmdline-tools.zip -d "$ANDROID_SDK_ROOT/cmdline-tools"
mv "$ANDROID_SDK_ROOT/cmdline-tools/cmdline-tools" "$ANDROID_SDK_ROOT/cmdline-tools/latest"

yes | "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --licenses
"$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-34" "build-tools;34.0.0"

echo "sdk.dir=$ANDROID_SDK_ROOT" > /workspaces/chack/local.properties

./gradlew dependencies
