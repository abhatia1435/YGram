#!/usr/bin/env bash
# Verify the linked resources, including Android's version-specific overrides.
set -euo pipefail
apk=${1:?Supply the path to the YGram APK}
aapt2="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0/aapt2"
# Never print the resource table. A functional APK also contains private settings.
"$aapt2" dump resources "$apk" | tr -d '\r' | awk '
    $1 == "resource" { key = $3; next }
    key == "bool/ygram_branding" && $2 == "true" { enabled = 1 }
    key == "string/Page1Title" && $2 == "\"YGram\"" { welcome = 1 }
    key == "string/TelegramVersion" && $2 == "\"YGram" && /%1\$s/ { version = 1 }
    key ~ /^drawable\/telegram_logo(_2)?$/ && $1 ~ /^\(anydpi/ {
        if ($2 != "@drawable/ygram_wordmark") wrongLogo = 1
        logo[key] = 1
    }
    key == "drawable/intro_tg_plane" && $1 ~ /^\(anydpi/ && $2 == "@drawable/ygram_intro_mark" { mark[key] = 1 }
    key == "drawable/notification" && $1 ~ /^\(anydpi/ && $2 == "@drawable/ygram_mark" { mark[key] = 1 }
    key ~ /^drawable\/ygram_icon(_(aqua|nox|premium|turbo|vintage))?$/ && $1 == "(v26)" { adaptive[key] = 1 }
    $1 ~ /^\(anydpi/ {
        if (key ~ /^mipmap\/icon(_[35])?_foreground_sa$/ && $2 == "@drawable/ygram_foreground") preview[key] = 1
        if (key == "mipmap/icon_6_foreground_sa" && $2 == "@drawable/ygram_foreground_solid") preview[key] = 1
        if (key == "mipmap/icon_4_foreground_sa" && $2 == "@drawable/ygram_foreground_frost") preview[key] = 1
        if (key == "mipmap/icon_2_foreground_sa" && $2 == "@drawable/ygram_foreground_nox") preview[key] = 1
        if (key == "mipmap/icon_2_background_sa" && $2 == "@drawable/ygram_nox_background") night = 1
    }
    END {
        if (!enabled || !welcome || !version) { print "Missing local YGram identity"; exit 1 }
        if (wrongLogo || length(logo) != 2 || length(mark) != 2) { print "Check YGram artwork overrides"; exit 1 }
        if (length(adaptive) != 6) { print "Check adaptive launcher variants"; exit 1 }
        if (length(preview) != 6 || !night) { print "Check launcher previews and Nox background"; exit 1 }
        print "YGram branding verified"
    }
'
