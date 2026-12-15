#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
abi=${1:-arm64-v8a}
./gradlew --max-workers=3 "-PygramAbi=$abi" :TMessagesProj_App:assembleAfatDebug
apk=TMessagesProj_App/build/outputs/apk/afat/debug/app.apk
test -s "$apk"
echo "Debug APK: $apk"
