# LCD Panel Studio for Android

Create messages, color individual letters, download artwork, draw pixels, and program a compatible Bluetooth panel directly from your phone. Independent software by [DigitalRCS.com](https://digitalrcs.com). No Windows computer or account is required. Editing and Bluetooth programming work offline; app updates and artwork downloads use GitHub.

## Choose your platform

| Platform | Project | Downloads |
| --- | --- | --- |
| **Android phone / tablet** | **[LCD Panel Studio Android](https://github.com/digitalrcs/LCDPanelStudioAndroid)** — this repository | [Android APK releases](https://github.com/digitalrcs/LCDPanelStudioAndroid/releases) |
| **Windows 11 PC** | [LCD Panel Studio for Windows](https://github.com/digitalrcs/LCDPanelStudio) | [Windows installer / portable releases](https://github.com/digitalrcs/LCDPanelStudio/releases) |

The apps use the same panel protocol and downloadable artwork collection. Connect only one app to a panel at a time. Android 0.2 adds `.lcdpanel` project import/export for text, letter colors, drawings, embedded images/GIFs, and editor settings. Fonts are substituted between operating systems, so text layout can differ. Windows projects containing video should first be converted to GIF; Android does not import embedded video projects.

<img src="docs/studio-colors.png" width="320" alt="Rainbow letter colors in LCD Panel Studio Android" /> <img src="docs/studio-library.png" width="320" alt="Downloaded artwork with author credits" />

## Install and update

1. On **Android 8.0 or newer**, open [Android releases](https://github.com/digitalrcs/LCDPanelStudioAndroid/releases).
2. Download `LCDPanelStudio-Android-0.2.1-preview.1.apk` and open it. Choose the APK asset, not the source-code ZIP.
3. If asked, allow your browser or file manager to **install unknown apps**.
4. Open **LCD Panel Studio**. This is a preview for physical-device testing, not a Google Play listing.

**Upgrading from 0.1:** install the 0.2 APK once using the steps above. It uses the same signing key and keeps app data. Version 0.1 has no built-in updater.

In **Updates**, use **Check for new version**, then **Download and install update**. Automatic startup checks and inclusion of preview releases are configurable. The app verifies the download size, SHA-256, package identity, version, and signing certificate before offering installation. Android asks you to allow this app as an installation source and confirms the update; installation is never silent. A downloaded update can be installed later. Your editor project is saved before opening the installer and restored when you reopen the app. Debug builds use a separate package and cannot install release updates in place.

**Hardware status:** the reference panel is a 96 × 20 PBT-3C026-m7-2 running V2.9.0. Android-to-panel Bluetooth transfers and retained playback still require testing with a physical phone and panel. Emulator tests do not establish hardware compatibility. See [validation](docs/VALIDATION.md).

## First design

1. Power the panel and close other controller apps connected to it.
2. Swipe the tab strip to **Connect**, tap **Scan for panels**, grant Bluetooth permissions, and select the panel. Canvas dimensions are detected on connection.
3. Choose **Text**, **Image**, or **Draw**. Use **Update preview** after editing. The preview plays scrolling text and GIFs.
4. Leave **Temporary preview** on while experimenting, then tap **Send to panel**.
5. To retain a program, turn off Temporary preview, choose program **1–90**, and confirm replacement. There is no reliable stored-artwork readback or empty-slot detection.
6. **Save design to phone** keeps a separate offline copy. **Saved** also opens and exports editable `.lcdpanel` projects through Android's file picker.

Keep the app in the foreground during transfers and downloads. Cancel or backgrounding interrupts active work and closes Bluetooth; reconnect and resend the whole design. Packets already accepted cannot be rolled back, and a saved slot can be partially replaced by a failed transfer.

## Features

| Feature | Android 0.2 preview |
| --- | --- |
| Text | Still/scrolling, three native font families, bold, size, speed, default foreground/background |
| Letter colors | Select letters, apply foreground or background, rainbow, reset to defaults; retained in saved projects |
| Artwork library | Same 843-item Windows collection, download/refresh, search, animation filter, thumbnails, author attribution, offline browsing |
| Images and GIFs | Fit/fill/stretch; exact-size GIF bytes preserved; other GIFs resized with animation timing |
| Video | Locally convert clips up to 15 seconds into 10 fps GIFs; Android-supported codecs, no audio |
| Drawing | Touch pixels, palette, eraser, undo, PNG export |
| Projects | Named editable phone designs, Windows `.lcdpanel` import/export, draft recovery, update recovery |
| Updates | Startup/manual checks, preview channel, verified APK download, Android installer handoff |
| Programs | Temporary preview, programs 1–90, selected/all playback, playlist read/write, pause/resume, confirmed single/all deletion |
| Panel tools | Brightness, power, orientation, clock/time sync, countdown, stopwatch, scoreboard, panel microphone, color cycle, firmware games/buttons |

### Color selected letters

Tap **Color letters…** above the message, or use the keyboard **Color letters / Done** action after typing. The separate color workspace hides the keyboard. Tap letter tiles to select/deselect them, or use **Select all** / **Clear selection**. With no text selection, all letters start selected; an existing selection is preserved. Long messages have 30-letter pages. Tap a color swatch, choose **Custom color…** for RGB sliders, or turn on **Color letter backgrounds**. **Rainbow** and **Reset colors** affect selected letters. **Apply colors** saves the changes and refreshes the preview; **Cancel** or Back discards them. No keyboard is needed for selection or color changes.

### Download the artwork library

Open **Library → Download / refresh artwork**. The shared collection is about 24.7 MB and is downloaded separately from the APK. It includes 809 animations and 34 still images. Downloads and extracted files are verified before replacing the active collection; a failed or cancelled refresh keeps the previous library. Search by title or artwork ID, filter animations/stills, and tap artwork to load it in **Image**. Nothing is sent to the panel until you tap Send. Author credits and **Artwork attribution** are available in the library.

### Limits

This is not complete Windows feature parity. Fonts, video codecs, file dialogs, and installation follow Android. Firmware functions depend on the panel; firmware flashing and factory reset are not exposed. Advanced Windows-specific editing options may not carry across a project.

Source images: up to 30 MB / 40 megapixels. GIFs: up to 8 MB / 400 frames / 40 million source frame pixels. Generated animations: up to 6 million frame pixels. Text: 500 characters / 3,000 rendered pixels. Generated GIFs preserve an exact palette up to 256 colors, otherwise use RGB332. The upload bound of 8 MB is **not a claim of panel capacity**.

New saved designs retain editor data; older 0.1 designs still open as rendered artwork. Export important projects before uninstalling: uninstalling removes saved designs and the downloaded library.

## Permissions and privacy

Android 12+ requests Nearby devices permissions. Android 8–11 needs location permission and enabled system Location for Bluetooth discovery; the app does not collect location. See [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions).

Internet access is used for public GitHub release checks and downloads. Startup checks can be disabled. GitHub receives normal request information, such as your IP address. There are no accounts, analytics, advertising, microphone permission, or broad storage permission. Microphone mode uses the panel's microphone. Files use the system document picker; designs and library files stay in app-private storage. Installing downloaded updates uses Android's per-app [unknown-source permission](https://developer.android.com/reference/android/content/pm/PackageManager#canRequestPackageInstalls()).

## Build

Use Android Studio, JDK 17+ (JDK 21 supported), SDK 35 and Build Tools 35.0.0. Gradle wrapper 8.11.1 and Android Gradle Plugin 8.9.2 are pinned.

```powershell
./build.ps1                  # Unit tests, lint, debug APK
./build.ps1 -DeviceTests     # Also run emulator/device tests
```

On macOS/Linux: `./gradlew testDebugUnitTest lintDebug assembleDebug`. See [building and signing](docs/BUILDING.md) and [validation](docs/VALIDATION.md).

## Source structure

- `Protocol.java` / `PanelConnection.java`: panel packets and serialized Android Bluetooth transactions.
- `Artwork.java` / `GifEncoder.java` / `GifInfo.java`: text, image/video rendering, GIF validation/encoding.
- `TextColors.java` / `PanelProject.java`: editable styles and Windows project interchange.
- `ReleaseDownloads.java` / `UpdateInstaller.java`: verified downloads and Android installation.
- `LibraryStore.java` / `OnlineFeatures.java`: verified offline collection and update/library screens.
- `MainActivity.java` / `PixelView.java`: native Android editor and touch drawing.
- `app/src/test` / `app/src/androidTest`: regression and rendering/workflow tests.

The legacy APK was used only as a local protocol reference. Neither that APK, its implementation, nor third-party artwork is embedded in this repository or the Android package. The optional shared artwork download includes its own attribution.
