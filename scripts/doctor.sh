#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
failed=0
check() {
    if [[ -e "$1" ]]; then
        echo "Found $1"
    else
        echo "Missing $1"
        failed=1
    fi
}
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z $sdk && -n ${LOCALAPPDATA:-} && -d "$LOCALAPPDATA/Android/Sdk" ]]; then
    sdk="$LOCALAPPDATA/Android/Sdk"
    echo "Detected Windows SDK. Set ANDROID_HOME for Gradle and verification."
    failed=1
fi
echo "Android SDK: ${sdk:-unset}"
java_bin=${JAVA_HOME:+$JAVA_HOME/bin/}java
if java_version=$("$java_bin" -version 2>&1); then
    echo "${java_version%%$'\n'*}"
    [[ $java_version == *'version "17.'* ]] || failed=1
else
    echo "Missing Java"
    failed=1
fi
for path in platforms/android-36/android.jar build-tools/36.0.0 platform-tools ndk/27.2.12479018 cmake/3.22.1; do
    check "$sdk/$path"
done
check gradle/wrapper/gradle-wrapper.jar
modules=$(git submodule status --recursive)
if grep -E '^[-+U]' <<< "$modules" | grep -Ev '^-.*( TMessagesProj/jni/tinyasr|/test262)$'; then
    echo "Check missing or mismatched submodules."
    failed=1
else
    echo "Required APK submodules match the recorded revisions."
fi
if [[ -f ygram.properties || -n ${TELEGRAM_API_ID:-} || -n ${TELEGRAM_API_HASH:-} || -f TMessagesProj_App/src/debug/google-services.json ]]; then
    echo "Local configuration detected. Gradle will check completeness."
else
    echo "Compilation-only configuration."
fi
exit "$failed"
