# Validation — Android preview 0.1.0

## Automated and emulator checks

Development environment: Windows, JDK 21, Android Gradle Plugin 8.9.2, Gradle 8.11.1, compile/target SDK 35. Emulator: Pixel 3a, Android 13 / API 33.

- 14 JVM test cases pass: Windows golden query frame, checksum/sequence bounds, all notification split positions, noise/corruption resynchronization, invalid frame lengths, bounded buffering, TLV length boundaries/malformed fields, RGB palette thresholds/row packing, raw RGB fallback, upload reassembly (including 62,736 and 120,123 byte resources), temporary/saved slot targeting, input bounds, and clock bytes.
- 7 Android instrumentation tests pass: still/scrolling text rendering; independent Android GIF decoding with frame colors and timing; byte-identical GIF import and size rejection; still-image fit/stretch; navigation and blocked offline send; dictionary resets with all 16,384 decoded pixels compared; drawing-grid redraw color regression.
- Debug build and Android lint complete successfully (no lint errors). Remaining lint warnings include English-only strings, target SDK version, and version-specific manifest attributes.
- Signed release APK built and verified with Android apksigner; installed and launched in the emulator. Portrait editor and landscape drawing layout visually inspected. Saved-design creation and reopening exercised in the installed release. Drawing recovery verified after backgrounding, force-stop/relaunch, and an in-place signed APK update.
- Generated default scrolling message measured 51,227 bytes after LZW compression (544,695 bytes before). Imported GIF bytes remain unchanged.
- Release signing certificate SHA-256: `bed0e0405d973db0738e7b69abe340273bc938a2ef08c64d5acf4a8bbdddda30`.

The JVM byte fixtures are checked against the Windows implementation. The Android decoder independently validates generated GIF timing and frame pixels. Neither software checks nor successful command acknowledgments prove correct panel display behavior.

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
