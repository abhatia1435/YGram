# YGram changes to review during sync

| Change | Integration points | Check |
| --- | --- | --- |
| Beta identity, icon and signing | TMessagesProj_App/build.gradle, src/ygram manifest, main/debug resource overlays | Inspect merged label, aliases, providers, signing and both app IDs |
| Account separation | ContactsController, res/xml/auth.xml, auth_menu.xml, sync_contacts.xml, account_type.xml | Verify sync and coexistence with Telegram |
| Intent icons | Shared AndroidManifest.xml | Intent filters inherit the installed app's icon |
| Credentials and ABI | gradle/ygram.gradle, TMessagesProj/build.gradle, BuildVars, regular app Firebase placeholder | Reject partial inputs, inspect APK ABI and check token delivery privately |
| Push privacy | BuildVars, GcmPushListenerService, PushListenerController | Logging defaults off. Keep tokens, decryption keys and payloads out of diagnostics even when enabled. |
| Build and QA | scripts, gradlew.bat, .github/workflows/validation.yml | Wrapper checksum, unit tests, signed ARM64 APK and digest |

Keep the upstream protocol version fields separate from the YGram display version. Official-only passkeys and Firebase phone number verification are disabled per upstream's fork guidance. Standard Telegram login and FCM require owner testing. Standalone, Huawei and HockeyApp distributions remain outside the supported YGram target.
