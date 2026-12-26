# Test and verification gates

Use a dedicated test account and keep device reports outside the public repository.

## Change gates

Run `pwsh -File scripts/test-change.ps1` from the checkout with JDK 17, the Android SDK and sqlite3. Use `-Offline` with a populated cache. This runs SQL fixtures, UI source guards and the Android Gradle unit tests. Standalone javac can expose methods missing from the Android test classpath. The Gradle report is authoritative.

Before code, record the failing fixture or the smallest device scenario. Then test the changed feature and its neighbors. Reuse IDs in local QA records. Include the applicable rows below. Combine runs on one candidate when changes overlap.

| Change | Required coverage |
| --- | --- |
| New UI or shared dialog | Light and dark, Glass both ways, Back and cancel, rapid reopen, title insets, settings search, no stale overlay. For restart prompts repeat N41 with multiple timings and compare PID and Android exit history before force-stop. |
| Shared tabs, paging or startup | N31–34 and N41–44. Test both tag modes, blank areas, reversal, every shortcut, separated Profile and account boundaries. Compare cold starts, frames and settled memory. |
| Message, sticker or media tools | Native tap, hold and neighboring actions, protected content, offline, failed download, low storage, cancellation, account switch and cleanup. Check the resulting file, not just a success toast. |
| Moderation or server changes | Test plan, permissions, partial results, stop, retry and flood waits with synthetic fixtures. Live tests require explicitly authorized disposable accounts and destinations. Never try real groups to prove the UI. |
| Exports and operations | Date, sender, text and topic scopes, skip counts, notification reopen, backgrounding, cancellation, no partial files, archive readback and no cross-account effects. |
| Packaging or launcher | Validate branding, ABI, signer and hash. Check clean install, same-key upgrade, all launcher aliases and splash. Verify private configuration is absent from source. |

Record candidate revision and hash, device and OS, passes, failures, cleanup and remaining gates in the QA record. Static wiring and desktop tests cannot certify phone behavior. Repeat the full shared suite for a release candidate or a change spanning several affected areas. Do not schedule or publish from the test runner.

### Private candidate handoff

Use the combined private ARM64 APK for a clean test on a separate Android phone. Verify the local checksum before transferring over USB. Install from Files and revoke temporary install access afterwards. Keep the beta private. Never upload it to a public release, a shared drive or an issue. For updates verify the original package and signing certificate before installation. An app with a different identity or signer is a separate install or needs a migration plan. Do not uninstall a working app to resolve a mismatch.

## Archive avatar regression (UI-ARCHIVE-01)

Use a synthetic archived chat on an authorized test account. Record the original style, theme, account and archive visibility for cleanup.

1. Select Material 3 Expressive, accept the native restart, select a dark theme and open Chats with the archive row visible. The archive foreground must fill its rounded-square base without blue corners.
2. Hide and reveal Archive with the existing gestures. Interrupt and reverse the reveal at several points: the foreground must stay centered, remain inside the base and cover it fully when settled. Open Archive, return with Back, scroll the row off/on screen and repeat.
3. Repeat in light theme and classic Telegram style, with Glass enabled/disabled where supported. Classic circular archive, normal, Saved and Replies avatars must retain their existing shapes.
4. Repeat after background/resume, account switch and restart. Check larger text, cutouts, TalkBack and first/last rows. Compare transition frame timing and retained memory with the previous candidate.
5. Restore the original settings and account, and unarchive the synthetic chat. Record candidate revision/hash and every blocked check privately.

The source guard detects the original unconditional circular foreground. It does not establish visual correctness or animation smoothness on a device. Candidate device acceptance remains open until this recipe passes.

## Common gates

Record the commit, configuration mode, ABI, Android version, result and first relevant failure for each gate. Mark unexecuted steps pending. Public CI uses placeholders and no user accounts.

1. Run `bash scripts/doctor.sh`. Check wrapper integrity and pinned submodules.
2. Run `./gradlew --max-workers=3 -PygramAbi=arm64-v8a :TMessagesProj:testDebugUnitTest`. On Windows use `.\gradlew.bat`. The library includes broadcast and gallery tests. For a focused check append `--tests '*GalleryDiffTest'`.
3. Build the selected ABI per [BUILD.md](BUILD.md). Verify APK existence separately from compilation. For Linux ARM64 run `bash scripts/verify-apk.sh` to inspect identity, SDKs, signing and packaged native libraries.
4. On an authorized target, verify installation, cold launch, correct launcher label/icon, account isolation, and coexistence with official Telegram. Confirm the screen remains responsive. Inspect crash output locally.
5. Only the owner should authenticate, using an authorized functional beta. Record regression outcomes without sharing private content.

## Windows JVM fallback

From PowerShell, run `.\scripts\test-jvm.ps1`. Optionally pass `-Studio 'D:\Android Studio'`. This compiles tracked pure Java tests and their dependencies with the IDE's javac targeting Java 17, then uses its bundled JUnit 4 and Hamcrest. The default Windows installation passed all 50 tests during Phase 0. This shortcut depends on the IDE jar layout and covers neither Android resource processing nor packaging. Use the Gradle task in CI.

## Device checks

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
