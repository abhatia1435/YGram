#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
package=com.abhatia1435.ygram.beta
apk=TMessagesProj_App/build/outputs/apk/afat/debug/app.apk
adb get-state
adb install -r "$apk"
adb shell am force-stop "$package"
result=$(adb shell am start -W -n "$package/org.telegram.ui.LaunchActivity")
echo "$result"
grep -q 'Status: ok' <<< "$result"
sleep 5
adb shell pidof "$package" | grep -q '[0-9]'
echo "Process alive after launch. Check the foreground screen and crash log manually."
