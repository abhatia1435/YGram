# Building YGram

## Baseline

Use a 64-bit host. CI targets Ubuntu 24.04 x86_64. The upstream Dockerfile references Linux x86_64, command-line tools archive 15859902 and JDK 17. CI uses the runner's SDK manager under Java 21 and switches to Temurin 17 for Gradle. Desktop Windows and macOS native builds still need field verification.

| Component | Pin |
| --- | --- |
| Gradle Wrapper / Android Gradle Plugin | 9.9.2 / 9.5.2 |
| Kotlin plugin / Google Services | 2.2.10 / 4.5.0 |
| Java / compile and target SDK / minimum | 17 / 36 / 23 |
| Build Tools / NDK / CMake | 36.0.0 / 27.2.12479018 / 3.22.1 |

In Android Studio SDK Manager, enable **Show Package Details**. Install Android 36, Platform Tools, command-line tools, Build Tools, NDK (side by side) and CMake at the versions above. Accept the SDK licenses. The NDK supplies LLVM and the SDK CMake package supplies Ninja. Prebuilt archives include Rust libraries. Keep dependencies and the wrapper pinned.

Set JAVA_HOME to JDK 17 and select it as the Gradle JDK in Android Studio. Set ANDROID_HOME to the SDK directory. Typical paths are `%LOCALAPPDATA%\Android\Sdk` on Windows, `$HOME/Android/Sdk` on Linux and `$HOME/Library/Android/sdk` on macOS. Include platform-tools on PATH. Open the project root. The upstream README names Studio 2025.1.4. Check IDE compatibility with AGP 9.5.2 if sync fails.

For a fresh checkout, initialize dependencies before Gradle sync. Media3 is an included build loaded during settings evaluation.

```sh
git submodule update --init --recursive --depth 1 --jobs 4
bash scripts/doctor.sh
```

Two nested test262 suites intentionally specify update=none. CI omits the large tinyasr source/model checkout because the APK consumes prebuilt headers and libtgrust.a. Full checkout is needed when rebuilding that archive.

## Choose the configuration

**Compilation-only** is the default. Leave owner inputs absent. The regular module includes dummy Firebase clients and the library uses API ID 0 and an empty hash. Never authenticate, publish or share these APKs as functional clients.

**Functional beta** requires both of the following locally.

1. Copy `ygram.properties.example` to ignored `ygram.properties` at the root and replace both values privately. The environment variables TELEGRAM_API_ID and TELEGRAM_API_HASH override file entries. Use a positive decimal ID and a 32-character hexadecimal hash.
2. Place the downloaded Firebase Android client JSON in ignored `TMessagesProj_App/src/debug/google-services.json`. It must contain `com.abhatia1435.ygram.beta`. The Google Services plugin selects this build-type file ahead of the module's tracked placeholder. Never overwrite any tracked JSON. Keep production configuration outside the checkout.

Partial inputs fail configuration. Confirm the selected client privately before login. Return to placeholder mode by moving both files outside the checkout and unsetting both variables. Keep local credentials outside cloud sync if using a synchronized workspace. The project location on Desktop may be OneDrive-backed. Prefer environment variables for the API pair and an unsynced checkout for functional work.

## Incremental build

```powershell
.\gradlew.bat --max-workers=3 -PygramAbi=arm64-v8a :TMessagesProj_App:assembleAfatDebug
```

```sh
bash scripts/build-debug.sh arm64-v8a
# Equivalent Gradle task
./gradlew --max-workers=3 -PygramAbi=arm64-v8a :TMessagesProj_App:assembleAfatDebug
```

Use x86_64 for an Intel/AMD emulator. The unfiltered upstream flavor also supports armeabi-v7a and x86. Gradle uses an 8 GiB heap limit. Reduce worker count if memory is tight. On Windows, use a short unsynced path if native paths or locking cause issues. A Linux filesystem inside WSL2 with its own Linux SDK is a fallback. Never share native output directories between hosts.

Expected output is `TMessagesProj_App/build/outputs/apk/afat/debug/app.apk`. Run `bash scripts/verify-apk.sh` on Linux for ARM64. Push and pull request validation do not upload APKs. A manual Android validation run makes a compile-only artifact available for three days. Extract it and run `sha256sum -c SHA256SUMS.txt` in the extracted directory. On Windows compare `Get-FileHash *.apk -Algorithm SHA256` with SHA256SUMS.txt.

Debug signing uses the Android development key. Each ephemeral runner may generate a different key. Android requires matching certificates for in-place updates. Retain a local debug key for upgrade testing. Uninstalling removes local data. Release signing and production builds are outside Phase 0.

## Signed distribution build

Use an isolated local checkout with the pinned submodules and no beta client file. Supply the owner API pair through the environment. Move the production Firebase file into ignored `TMessagesProj_App/src/release/google-services.json`. The matching package is `com.abhatia1435.ygram`. Building with the distribution property requires complete inputs. Never distribute a placeholder APK. Restrict access to generated code, Gradle logs and mapping files.

```sh
./gradlew --no-daemon --no-scan --no-configuration-cache --no-build-cache --max-workers=2 -PygramAbi=arm64-v8a -PygramDistribution=true :TMessagesProj_App:assembleAfatRelease
```

By default this builds native code from source. Only for an already verified, source-matched ARM64 pair, supply `-PygramNativeDir=/absolute/path/to/prebuilt` with the two libraries inside `arm64-v8a/`. This skips CMake. Check their digests and native revision independently. Never use untrusted binaries.

Sign the unsigned output outside the source tree using Android apksigner and the owner release keystore. Avoid command-line passwords. Store the certificate digest separately. Increment APP_VERSION_CODE before the next distributed build. Check the final package with JDK 17, Android Build Tools 36.0.0 and PowerShell.

```powershell
./scripts/verify-alpha1.ps1 -Apk $apk -ExpectedSignerSha256 $trustedDigest -Version '0.1.0' -VersionCode 74249 -PreviousCode 74239 -ReportDirectory $report
```

See the [release checklist](TESTING.md) before sharing. Distribution requires the corresponding source and device sign-off.

For an authorized test device, use the same parameters with `scripts/test-release-device.ps1`. Add `-Model Pixel_8_Pro` or the target model from `adb devices -l`, plus `-Mode Upgrade` or `-Mode Clean`. The script rechecks the artifact before installing and launching it. Upgrade requires the previous version on the device and checks installation continuity. Clean refuses any existing production install. It never uninstalls, unlocks or signs in. Save results for each mode and confirm the visible welcome screen. A successful process check alone cannot verify the UI.

In addition to the signed artifact and manifest, the release gate verifies the index in `assets/string_resource_ids.bin` against every packaged string ID and name hash. Run it on the final optimized package. A missing welcome string in the first RC caused a launch crash before authentication. Keep release resource shrinking disabled until the packaged string check and clean launch both pass with it enabled.
