# LCD Panel Studio for Android

Create a message, import artwork, draw pixels, and program a compatible Bluetooth panel directly from your phone. Independent software by [DigitalRCS.com](https://digitalrcs.com). No Windows computer, account, or cloud connection is required.

## Choose your platform

| Platform | Project | Downloads |
| --- | --- | --- |
| **Android phone / tablet** | **[LCD Panel Studio Android](https://github.com/digitalrcs/LCDPanelStudioAndroid)** — this repository | [Android APK releases](https://github.com/digitalrcs/LCDPanelStudioAndroid/releases) |
| **Windows 11 PC** | [LCD Panel Studio for Windows](https://github.com/digitalrcs/LCDPanelStudio) | [Windows installer / portable releases](https://github.com/digitalrcs/LCDPanelStudio/releases) |

The applications are separate projects using the same panel protocol. Only one application should connect to a panel at a time. Android saved designs and Windows `.lcdpanel` projects are not interchangeable; PNG and panel-sized GIF files can be shared between platforms.

<img src="docs/studio-text.png" width="340" alt="LCD Panel Studio Android showing a mint-colored ANDROID message and the text editor" />

## Install on your phone

1. On an **Android 8.0 or newer** device, open the [Android releases page](https://github.com/digitalrcs/LCDPanelStudioAndroid/releases).
2. Download `LCDPanelStudio-Android-0.1.0-preview.1.apk`, then open it. Download the APK asset, not the source-code ZIP.
3. If Android asks, allow your browser or file manager to **install unknown apps** for this installation. You can turn that permission off afterward.
4. Open **LCD Panel Studio**. This is a preview build for physical-device testing; it is not published on Google Play.

**Hardware status:** the protocol is ported from the Windows controller, whose reference device is a 96 × 20 PBT-3C026-m7-2 panel running V2.9.0. Android-to-panel Bluetooth transfers and retained playback after a power cycle still require physical-phone testing. An emulator cannot establish those claims. See [validation](docs/VALIDATION.md).

## First design

1. Power the panel and close other apps connected to it.
2. Swipe the tab strip to **Connect**, tap **Scan for panels**, allow Bluetooth permissions, and select your panel. Canvas dimensions are detected on connection.
3. Choose **Text**, **Image**, or **Draw**. Tap **Update preview** after changing text or image settings. The preview plays generated scrolls and imported GIFs.
4. Leave **Temporary preview** on while experimenting, then tap **Send to panel**.
5. To keep a program on the panel, turn off Temporary preview, choose program **1–90**, and confirm replacement. There is no reliable stored-artwork readback or empty-slot detection.
6. Use **Panel** for playback, playlists, brightness, screen power, orientation, and native tools. **Save design to phone** keeps a separate offline copy in **Saved**.

Keep the app in the foreground during transfers. The screen stays awake while working. Cancel or backgrounding the app interrupts active work and closes Bluetooth; reconnect and resend the complete design. Packets already accepted by the panel cannot be rolled back. A saved slot can be partially replaced if a transfer fails.

## Features in this preview

- Bluetooth LE discovery, service verification, notifications, command acknowledgments, negotiated packet sizing, progress, cancellation, and timeout recovery.
- Still or scrolling text, font size, speed, foreground/background colors, and animated on-phone preview.
- PNG/JPEG import with fit, fill, or stretch. Panel-sized GIFs are sent byte-for-byte with their original animation timing.
- Touch drawing, stroke undo, eraser, and PNG export through Android's file picker.
- Named offline designs, text-setting recovery, and drawing recovery across app restarts.
- Temporary preview, saved programs 1–90, selected/all-program playback, playlists, pause/resume, and confirmed single-slot deletion.
- Brightness, display power, orientation, clock/time sync, countdown, stopwatch, scoreboard, panel microphone visualization, and color cycle.

### Current limits

This first Android version does not include the Windows artwork downloader, MP4 conversion, automatic updates, per-character text colors, Windows project import, GIF resizing, or firmware games. Import individual artwork files with Android's file picker. It does not expose firmware flashing or factory reset.

Use GIFs that already match your panel size (usually **96 × 20**). Still images are resized locally. Source images are limited to 30 MB / 40 megapixels; upload resources to 8 MB; text to 500 characters / 3,000 rendered pixels. Generated scrolls use an RGB332 palette and a bounded GIF encoder, so text colors can shift slightly. The 8 MB limit is a software bound, **not a claim of panel capacity**.

Saved designs contain rendered content, not editable text project documents. Save important designs before changing canvas dimensions. Uninstalling the app removes its internal saved designs; use PNG export for drawings you want to keep elsewhere.

## Permissions and privacy

Android 12+ requests Nearby devices permissions. Android 8–11 requires location permission and enabled system Location for Bluetooth discovery; the app does not collect location. This follows [Android's Bluetooth permission model](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions).

The app has no Internet permission, analytics, account, advertising, microphone permission, or broad storage permission. Microphone mode uses the panel's own microphone. Files are selected through the system document picker; designs are stored in app-private storage.

## Build

Open the project in Android Studio, using JDK 17+ (JDK 21 is supported), Android SDK 35, and Build Tools 35.0.0. The checked-in Gradle wrapper uses 8.11.1 and Android Gradle Plugin 8.9.2.

```powershell
./build.ps1                  # Unit tests, lint, and installable debug APK
./build.ps1 -DeviceTests     # Also run tests on an attached emulator or phone
```

On macOS/Linux: `./gradlew testDebugUnitTest lintDebug assembleDebug`. See [building and signing](docs/BUILDING.md) for release builds and [validation](docs/VALIDATION.md) for the hardware test checklist.

## Source structure

- `Protocol.java`: framing, incremental decoder, TLVs, raster packing, program upload packets, clock encoding.
- `PanelConnection.java`: serialized Android GATT connection and transactions.
- `Artwork.java` / `GifEncoder.java`: local image/text rendering and independent animation encoding.
- `MainActivity.java` / `PixelView.java`: native Android editor and touch drawing.
- `app/src/test` / `app/src/androidTest`: protocol regression and Android rendering/workflow tests.

The legacy APK was used only as a local protocol reference. Neither that APK, its implementation, nor third-party artwork is included in this repository or the Android package.
