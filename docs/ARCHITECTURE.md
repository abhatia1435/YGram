# Architecture and integration points

| Location | Responsibility |
| --- | --- |
| settings.gradle, build.gradle, gradle.properties | Included builds, plugins and upstream compatibility version |
| buildSrc/src/main/kotlin/org/telegram | App variant filter, output names, resource IDs, localization and schema test generation |
| TMessagesProj_App | Regular application, ApplicationLoaderImpl, identity, Firebase client selection and signing |
| TMessagesProj/src/main/java/org/telegram/messenger | ApplicationLoader, BuildVars, MessagesController, ContactsController, SharedConfig and UserConfig |
| TMessagesProj/src/main/java/org/telegram/ui | LaunchActivity, ActionBar, Components and settings screens |
| TMessagesProj/src/main/java/org/telegram/tgnet | ConnectionsManager, protocol classes and JNI boundary |
| TMessagesProj/jni | CMake, native networking, crypto, storage, voice, media, prebuilt archives and isolated widgets |
| TMessagesProj_Modules | Media3 included build, WebRTC Java bindings and JLatexMath |
| TMessagesProj/src/test, TMessagesProj_AppTests/src/androidTest | JVM tests and Android instrumentation |

The app depends on the shared library. The regular app's application ID controls installation and provider authorities. Its namespace remains org.telegram.messenger.regular. JNI and legacy component names still reference Telegram packages. The app overlays the account type used by Android sync, account preferences and ContactsController.

The Google Services plugin processes the selected Firebase client. PushListenerController obtains a token. GcmPushListenerService receives token changes and messages. Registration proceeds through sendRegistrationToServer and MessagesController.registerForPush for each active account. Delivery requires independent device verification.

AvatarDrawable draws the archive foreground with the same rounded outline as its base when a custom radius is set; the stock circular path is unchanged. UI-ARCHIVE-01 covers the archive reveal boundary.

Keep future YGram code in a focused package. Reuse existing navigation, account lifecycle, storage and dispatch queues. Keep disk/network work off the UI thread. Respect typography, localization, TalkBack, theme changes and multiple accounts. Preserve native interfaces and upstream resources during sync.
