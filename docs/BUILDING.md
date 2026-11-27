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
