# Test and verification gates

Record the commit, configuration mode, ABI, Android version, result and first relevant failure for each gate. Mark unexecuted steps pending. Public CI uses placeholders and no user accounts.

1. Run `bash scripts/doctor.sh`. Check wrapper integrity and pinned submodules.
2. Run `./gradlew --max-workers=3 -PygramAbi=arm64-v8a :TMessagesProj:testDebugUnitTest`. On Windows use `.\gradlew.bat`. The library includes broadcast and gallery tests. For a focused check append `--tests '*GalleryDiffTest'`.
3. Build the selected ABI per [BUILD.md](BUILD.md). Verify APK existence separately from compilation. For Linux ARM64 run `bash scripts/verify-apk.sh` to inspect identity, SDKs, signing and packaged native libraries.
4. On an authorized target, verify installation, cold launch, correct launcher label/icon, account isolation, and coexistence with official Telegram. Confirm the screen remains responsive. Inspect crash output locally.
5. Only the owner should authenticate, using an authorized functional beta. Record regression outcomes without sharing private content.

## Windows JVM fallback

From PowerShell, run `.\scripts\test-jvm.ps1`. Optionally pass `-Studio 'D:\Android Studio'`. This compiles tracked pure Java tests and their dependencies with the IDE's javac targeting Java 17, then uses its bundled JUnit 4 and Hamcrest. The default Windows installation passed all 50 tests during Phase 0. This shortcut depends on the IDE jar layout and covers neither Android resource processing nor packaging. Use the Gradle task in CI.

## Device checks (deferred)

In Android Studio Device Manager, create a phone AVD using an accelerated Google Play x86_64 image on x64 hosts. API 34 is already available on the owner's machine. API 36 is the next target. Match the APK ABI to the image. Save a clean snapshot before login. For a real ARM64 phone, enable USB debugging, authorize the host and select the serial locally via ANDROID_SERIAL if multiple devices are attached.

```sh
adb devices
adb shell getprop ro.product.cpu.abilist
bash scripts/smoke-test.sh
adb shell pm list packages com.abhatia1435.ygram
adb shell pm list packages org.telegram.messenger
adb logcat -b crash -d
```

The smoke script installs with `adb install -r`, stops only the beta, launches LaunchActivity and checks process survival after five seconds. A surviving process alone does not prove correct rendering. Inspect logs privately and redact identifiers, message content and tokens.

TMessagesProj_AppTests contains separate Android instrumentation and generated schema/native tests (minimum API 26). Inspect `:TMessagesProj_AppTests:tasks --all` before selecting the connected test task. Run isolated tests on a disposable emulator after reviewing any network and data dependencies. Its upstream .web test app is distinct from the regular beta.

## Owner regression checklist

- Fresh install, login, two-factor authentication, logout, account switching and contact sync. Verify Telegram's existing accounts remain intact.
- Send and receive messages with an official client. Exercise groups, channels, forum topics, search, uploads, downloads and calls.
- Confirm Firebase package match, token acquisition and Telegram device registration separately. Grant notification permission, background the app normally, lock the screen and send from a second account. Verify delivery and tap routing over Wi-Fi and mobile data. Repeat after a network interruption. Avoid force-stop for delivery tests.
- Check light/dark themes, large text, screen reader labels, rotation and settings persistence after restart.
- Install a newer beta signed by the same key over an existing one. Verify sessions, settings and notification channels. Record incompatible-signature failures before considering a fresh install.
