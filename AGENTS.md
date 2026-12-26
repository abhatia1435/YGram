# YGram engineering guide

YGram is Aashish Bhatia's unofficial Telegram Android client. Prioritize reliability, interoperability, privacy and accessibility. Phase 0 is engineering only. Read [the build guide](docs/BUILD.md) and the relevant section of [the code map](docs/ARCHITECTURE.md) before editing.

## Public repository policy

Use abhatia1435/YGram as the sole public source and pull request target. Preserve the license, credits and upstream provenance. Treat private test builds and distribution as separate from public releases.

Use a GitHub no-reply email. Review the whole commit range, filenames, commit metadata, release notes, screenshots, video frames and file metadata before publishing. Keep machine paths, personal email, account and device identifiers, private links, local configuration, signing material, tokens, session files, raw logs and tester data out of public history. Use placeholders and sanitized fixtures. Run the privacy check in the contributing guide before pushing. Stop if there is doubt and inspect locally without printing secrets.

## Work in small increments

- Start with a short plan. Implement one change at a time. Search targeted classes with rg, excluding generated, binary, native vendor and cache trees. Inspect the first relevant failure in saved logs. Diagnose before retrying.
- Use short-lived branches from master, scoped commits and PRs against abhatia1435/YGram. Keep TelegramMessenger/Telegram-Android read-only. Follow [upstream sync](docs/UPSTREAM.md). No force pushes, automatic merges, publishing or production signing. Obtain owner approval before merging Phase 0 or releasing.
- Preserve Telegram namespaces, JNI bindings, existing Java/Kotlin patterns, lifecycle and account boundaries. Isolate future features under org.telegram.messenger.ygram where practical. Keep hooks small and update [the feature map](docs/FEATURE_MAP.md).
- Preserve GPL notices, component licenses and Telegram API behavior. Avoid new telemetry, network services and dependencies. Never send private content to AI services. Require explicit approval before any expense. Standard public runners and Firebase Spark only.

## Preserve Telegram's look and behavior

- Every new page must follow the closest official Telegram Android page. Identify that reference in the feature map. Reuse its fragment, native title and Back behavior, insets, list styling, theme and accessibility. For full settings pages follow HeaderSettingsActivity and UniversalFragment. Reserve sheets for short contextual choices. Never simulate a page title using a sheet label or fixed status-bar spacer.
- Verify the full header including the status bar, first and last rows, scrolling, Back and reopen on a device. Check light and dark themes, large text and display cutouts. Record any untested cases.

- Treat competing gestures, mismatched selected icons and clipped or unbounded category controls as release blockers. In tag mode, taps select categories and horizontal list swipes belong to the bottom bar. With tags off, the inner pager owns directions where a category exists. Test first, middle and last pages, interrupted drags and the outer boundary in both directions. Test the strip itself separately from the list.
- Compare outlined and filled glyphs at actual size and use identical geometry for both states. Record any missing physical checks. Source checks, preview renders and a successful build alone do not establish gesture smoothness.

- When asked to remove an official Telegram feature or gesture, keep its stock path and provide a searchable on/off control in the relevant settings screen. Preserve the upstream default and isolate customization so future updates remain straightforward.

- Integrate approved options into the relevant Telegram settings screen or menu. Keep the existing layout, typography, actions, accessibility, haptics and motion. Reuse Telegram's own glass effects where present. Also surface YGram preferences in Chat Settings → YGram Settings. Reuse the original rows, handlers and stored values. Keep contextual shortcuts and search destinations.
- Preserve stock behavior with optional features off. Scope gestures to their intended control. Before changing shared navigation, gestures or a complex settings flow, flag likely conflicts and propose the smallest alternative for owner review.
- Use the original Telegram asset canvas, safe area, foreground inset and density variants. Change the glyph and palette in place. Match the surrounding font, baseline, padding and tint. Check the launcher aliases, previews, splash and notification separately.
- Give every new preference a short title and a native supporting description where needed. Register it in Settings search with a unique ID and the real destination row, including shortcuts inside sheets. Use Android resources for YGram labels. Run `./scripts/verify-ygram-ui.ps1` from the root, then test search, navigation and larger fonts on the phone.
- Compare the affected flow with the stock behavior on the same device. Check cold start, scrolling, taps, long presses, swipes and cancellation where relevant. Exercise backgrounding, account changes and repeated open/close cycles. Verify callbacks, observers and animations are released when their owner goes away.
- For changes to animation, navigation or frequently drawn views, compare frame timing and retained memory with the baseline. Keep expensive work off the UI thread. Treat new leaks, persistent stutter and broken interactions as blockers. Isolate or defer the feature if necessary. Record any unverified device checks explicitly.

## Maintain the tracker

Track planning, build history and open checks outside the public repository. Keep stable IDs, link fixes, carry skipped checks forward and leave acceptance open until verified. Update [YGram differences](docs/DIFFERENCES.md), the changelog and code map as features change. Keep private data out of reports.

Reuse the matching Telegram screen, cell, animation, spacing and picker before building a custom control. Use Telegram's RadialProgressView or LoadingCell for YGram inline waits and the delayed, cancellable native spinner for blocking actions. Preserve determinate progress and cancel controls for long transfers. Avoid loading text rows and repeated popups. Share tab rendering and follow the user's Tab tags preference on compatible category strips. Keep swipes local to the intended view.

## Regression practice for every feature

Before changing application code, write a failing regression test at the affected boundary. For UI-only changes record an executable device recipe with initial state, expected result and cleanup first. Reuse existing stable IDs. Capture the baseline on the previous candidate where possible. Every bug fix needs a reproducer. Review the branch against master for affected shared code and neighboring behaviors.

Run the [change gates](docs/TESTING.md) yourself. Use the Android Gradle test classpath, SQL fixtures and UI guards. A standalone javac run is a fast smoke test only. Check the changed flow on an authorized device in both themes, with cancellation, failure, Back, repeated entry, account changes and restoration where applicable. Do not substitute source checks or an older build for candidate verification. Expand to the complete affected suite when a shared surface changes. Track blocked cases and use isolated fixtures for real-world actions. Never ask the owner to repeat automation that can run locally.

Keep feature work on a branch. Before public rollout review evidence tied to the exact artifact, disclose open regressions and hold distribution on crashes, privacy or data loss, wrong-account effects or core navigation failures. Publication and schedules need explicit owner approval. Keep test identities, credentials, screenshots, chats and logs out of version control.

## Telegram-initiated batches

For completed batches requested by the owner through Telegram, use the normal branch, regression checks, CI build and PR workflow, then deliver the verified functional build to the configured owner-designated Telegram channel. This is standing authorization for that delivery, subject to the existing privacy, signing, candidate UI/device and release gates. Report blockers explicitly; never send a compilation-only APK as a functional build or treat CI/source checks as a device pass. Keep delivery credentials and destination identifiers outside public history. Merging still requires owner approval.

## Build and check

The regular app is TMessagesProj_App. TMessagesProj holds shared code, JNI and JVM tests. buildSrc controls variants and generated resources. Use JDK 17 and the wrapper. Run from the repository root in Bash (Windows native commands in BUILD.md).

```sh
bash scripts/doctor.sh
./gradlew --max-workers=3 -PygramAbi=arm64-v8a :TMessagesProj:testDebugUnitTest
bash scripts/build-debug.sh arm64-v8a
bash scripts/verify-apk.sh
```

On Windows, `.\scripts\test-jvm.ps1` runs the pure Java suite without an SDK (50 passing at initialization). Run only relevant checks first. Reuse incremental outputs. See [testing](docs/TESTING.md) for device gates. Only run smoke tests on an authorized target. Report build mode, revision, commands, results, artifact path and pending gates. The validation workflow records actual outcomes. Update this guide when commands or conventions change.

Never commit owner configuration, signing assets, local SDK paths, logs or artifacts. Use dummy inputs for PRs. Avoid printing secret-bearing diffs or generated configuration. See [security](SECURITY.md).
