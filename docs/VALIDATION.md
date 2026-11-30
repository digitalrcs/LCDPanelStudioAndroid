# Validation — Android preview 0.2.0

## Automated and emulator checks

Development environment: Windows, JDK 21, Android Gradle Plugin 8.9.2, Gradle 8.11.1, compile/target SDK 35. Emulator: Pixel 3a, Android 13 / API 33.

- **21 JVM tests pass:** 14 protocol regressions plus numeric release/preview ordering and five letter-style edit/selection boundary tests. Protocol cases cover framing, checksum/sequence bounds, incremental notifications, corruption recovery, TLVs, raster packing, upload reassembly, slot targeting, and clock bytes.
- **15 Android instrumentation tests pass:** text and per-letter raster/scroll colors, exact indexed GIF colors, independent GIF decoding/timing/pixels, image scaling, GIF resizing/frame timing, video conversion, editable project round-trip, preserving text projects while viewing non-editor tabs, navigation/offline send, drawing redraw, release-channel/asset validation, and staged-library hash/traversal/cancellation failures.
- **One additional opt-in live integration test passes:** download the public 24,715,466-byte artwork ZIP, verify and install all 843 items, load every item at 96 × 20, download/check the published APK, reject a release APK as an updater for the separate debug package. Normal tests skip this network-dependent test.
- Release build and Android lint pass with **0 errors**. Warnings include localization, version-specific APIs/attributes, and target SDK advice; see generated reports when building.
- Release signing verified with Android `apksigner`. Certificate SHA-256: `bed0e0405d973db0738e7b69abe340273bc938a2ef08c64d5acf4a8bbdddda30` (same identity as 0.1).
- Earlier 0.1 release checks covered portrait/landscape layout, saved-design reopening, and drawing persistence across backgrounding, force-stop, and in-place signed installation.

- **Published-APK installer flow passed on Android 13:** a private same-key lower-version fixture found and downloaded public `v0.2.0-preview.1`, verified it, opened the per-source installation permission, and launched Android's update confirmation. Android reported “App installed”; the installed package reported versionCode 2 / versionName 0.2.0-preview.1. Reopening restored the editable rainbow-text project. Saved designs reopened and all 843 library entries remained installed. This fixture tests the updater introduced in 0.2; the original 0.1 still requires one manual APK installation.
- Manual emulator UI checks: selected-all rainbow colors, named design save/reopen, live library download, loading a library animation with Wi-Fi/mobile data disabled, and post-update current-version check. Screenshots: [letter colors](studio-colors.png), [library](studio-library.png), [updates](studio-updates.png).
- [GitHub CI passed for the released source](https://github.com/digitalrcs/LCDPanelStudioAndroid/actions/runs/46095641736): unit tests, lint, and debug APK build. Published APK SHA-256: `6c6fe9065074dab30cfc488033c37342859d1c1f95be4f23e1793274a8a2eba1`.

The JVM byte fixtures are checked against the Windows implementation. Android's decoder independently validates generated GIF timing and pixels. Software checks and successful command acknowledgments do not prove correct physical-panel display behavior.

## Physical-phone checklist — not yet performed

Use a powered compatible panel and close all other controller apps. Start with temporary previews.

1. Test permission grant, denial, and recovery on an Android 12+ phone. Also test Android 8–11 Location permission/service behavior on older hardware.
2. Scan, select, connect, verify dimensions, then disconnect/reconnect. Test Bluetooth turned off and panel power loss while connected.
3. Send a still message and scrolling text with several colors. Check readability, scroll direction, timing, and pixel orientation on the panel.
4. Import a 96 × 20 animated GIF (or the detected panel size). Verify the physical animation and timing, including a resource over 60 KB.
5. Send a drawing and photograph. Confirm brightness, screen power, pause/resume, and orientation.
6. Cancel during preparation and mid-transfer, then reconnect and resend. Test range loss. Ensure no automatic retry overwrites a saved slot.
7. With an explicitly expendable slot, save a program, play it, power-cycle the panel, and confirm retention. Do not infer empty storage from a key query or playlist.
8. Test a playlist and confirmed deletion of that expendable slot. Existing artwork cannot be read back for backup.
9. Visually check clock, countdown, stopwatch, scoreboard, microphone mode, and color cycle; these are firmware-dependent.

Physical BLE transfer speed/reliability, storage capacity, retention, and native modes remain unverified on Android until these checks are performed. The app is distributed as a **prerelease**, not as a hardware-validated stable release.

## 0.2.1 keyboard-free letter coloring

Text entry and letter coloring are separate. `LetterColorDialog` has no editable text controls, hides the current input method, and sets `FLAG_ALT_FOCUSABLE_IM`. Apply/Cancel remain outside the scroll area. Letter selection uses grapheme boundaries, spans all pages, and edits a copy until Apply. Custom colors use RGB sliders.

This follows Android's [dialog and keyboard guidance](https://developer.android.com/develop/ui/views/touch-and-input/keyboard-input/visibility). The local legacy-app reference used separate popup state for color/effects and a touch-based canvas color picker; it did not establish the same native selected-letter workflow. The new Android implementation is independent and includes no copied legacy app source.

Validation for 0.2.1: 21 JVM tests and 18 Android instrumentation tests passed on API 33 (the opt-in network integration test was skipped). Added tests cover preserving an initial range, cancellation without committing, choosing a background on the second page, emoji/combining-mark boundaries, rainbow and reset. Release lint: zero errors. Signed with the existing publisher certificate; APK SHA-256: `4102700c7d5c575382ddf7a2d810f21f90e22249a982538bb71e0358b71c204d`.

Manual API 33 checks: opened the actual soft keyboard and used its Done action to enter the color workspace; confirmed the keyboard was hidden, colored the message with Rainbow, opened the RGB sliders without a keyboard, rotated to landscape and scrolled while Apply/Cancel remained visible, then applied the colors. Same-key APK upgrade installed successfully. [GitHub CI passed](https://github.com/digitalrcs/LCDPanelStudioAndroid/actions/runs/46333586638).
