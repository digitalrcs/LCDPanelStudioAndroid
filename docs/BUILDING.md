# Building and signing

Install Android Studio with SDK platform 35 and Build Tools 35.0.0. Use JDK 17 or 21. Gradle wrapper and dependencies are pinned; the initial build needs Internet access.

Set `ANDROID_HOME` to your SDK or put `sdk.dir=/your/Android/Sdk` in an untracked `local.properties`. Windows paths in that file may use forward slashes.

`./build.ps1` runs unit tests, lint and a debug build, then copies the APK and SHA-256 checksum to `artifacts/`. Debug builds use the developer's Android debug certificate; do not present them as production-signed releases.

## Release APK

Release builds must be signed with a persistent publisher key kept **outside this repository**. The key alias is `lcdpanelstudio`. Provide its path and password as process environment variables:

```powershell
$env:LCDPANEL_KEYSTORE = 'C:/private/location/lcdpanelstudio-release.jks'
# Load LCDPANEL_STORE_PASSWORD from your private credential store; do not put it in source.
./build.ps1 -Release
Remove-Item Env:LCDPANEL_STORE_PASSWORD
```

Gradle uses the same password for the key and store. Without signing variables, direct `assembleRelease` produces an unsigned APK; `build.ps1 -Release` refuses to package an unsigned release. Keep a secure backup of the keystore and its password: Android updates require the same certificate. Never commit signing keys, passwords, local SDK paths, or original reference APKs.

Use the SDK's `apksigner verify --verbose --print-certs <apk>` to verify the distributed APK. Compare it with `artifacts/SHA256SUMS.txt`. Debug builds use the separate package `com.digitalrcs.lcdpanel.debug` so they can coexist with the release app. Their designs and signing identities are separate; uninstalling either removes that package's app-private designs.

## Tests

```powershell
./gradlew.bat testDebugUnitTest lintDebug assembleDebug
./gradlew.bat connectedDebugAndroidTest
```

Instrumentation tests require a booted emulator or an explicitly selected development phone. They test local rendering, GIF preservation, GIF decode/timing/colors, image scaling, navigation, and offline-send handling. They never write to a physical panel.

CI builds a debug artifact and runs protocol tests and lint. Actual Bluetooth compatibility requires the manual hardware checklist; CI does not prove it.

## Optional live-download test

The normal suite does not require GitHub access. To test the real shared artwork pack and published APK on an emulator, build/install the debug and test APKs and explicitly enable the online test:

```powershell
./gradlew.bat assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e online true -e class com.digitalrcs.lcdpanel.OnlineIntegrationTest com.digitalrcs.lcdpanel.debug.test/androidx.test.runner.AndroidJUnitRunner
```

This downloads the shared collection, verifies the ZIP and each artwork/thumbnail hash, loads all 843 items, downloads/verifies the release APK, and checks that the release APK is rejected as an update for the separate debug package. It never contacts a physical panel.

## Installer regression fixture

For a full update test on a disposable emulator, build a private lower-version fixture with the same persistent signing key:

```powershell
./gradlew.bat assembleRelease '-PtestVersionCode=1' '-PtestVersionName=0.1.1-preview.1'
```

The version properties are only for test fixtures. Do not publish that APK. Install it on the emulator before the real higher-version build, then use its Updates screen against the published release. Verify the per-source installation permission, Android's confirmation dialog, same-key upgrade, version change, and preservation of saved designs/library/editor state. The original 0.1 release does not contain an updater; users install 0.2 manually once. Normal release builds must omit both test-version properties and increment `versionCode` for every new release.

The synthetic video test asset was generated with FFmpeg `testsrc2=size=192x40:rate=10:duration=1`, H.264, `-bf 0`, and `yuv420p`. Disabling B-frames avoids Android 13 interpreting the MP4 edit-list duration as 1.1 seconds.
