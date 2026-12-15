# YGram engineering guide

YGram is Aashish Bhatia's unofficial Telegram Android client. Prioritize reliability, interoperability, privacy and accessibility. Phase 0 is engineering only. Read [the build guide](docs/BUILD.md) and the relevant section of [the code map](docs/ARCHITECTURE.md) before editing.

## Work in small increments

- Start with a short plan. Implement one change at a time. Search targeted classes with rg, excluding generated, binary, native vendor and cache trees. Inspect the first relevant failure in saved logs. Diagnose before retrying.
- Use short-lived branches from master, scoped commits and PRs against abhatia1435/YGram. Keep TelegramMessenger/Telegram-Android read-only. Follow [upstream sync](docs/UPSTREAM.md). No force pushes, automatic merges, publishing or production signing. Obtain owner approval before merging Phase 0 or releasing.
- Preserve Telegram namespaces, JNI bindings, existing Java/Kotlin patterns, lifecycle and account boundaries. Isolate future features under org.telegram.messenger.ygram where practical. Keep hooks small and update [the feature map](docs/FEATURE_MAP.md).
- Preserve GPL notices, component licenses and Telegram API behavior. Avoid new telemetry, network services and dependencies. Never send private content to AI services. Require explicit approval before any expense. Standard public runners and Firebase Spark only.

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
