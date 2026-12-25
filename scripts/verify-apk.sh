#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0"
apk=TMessagesProj_App/build/outputs/apk/afat/debug/app.apk
test -s "$apk"
"$tools/apksigner" verify "$apk"
bash scripts/verify-branding.sh "$apk"
badging=$("$tools/aapt" dump badging "$apk")
grep -F "package: name='com.abhatia1435.ygram.beta'" <<< "$badging"
grep -F "application-label:'YGram Beta'" <<< "$badging"
grep -F "sdkVersion:'23'" <<< "$badging"
grep -F "targetSdkVersion:'36'" <<< "$badging"
grep -F 'application-debuggable' <<< "$badging"
grep -Fx "native-code: 'arm64-v8a'" <<< "$badging"
for library in libtmessages.49.so libtwidget.so; do
    unzip -Z1 "$apk" "lib/arm64-v8a/$library"
done
