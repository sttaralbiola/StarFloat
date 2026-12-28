# StarFloat

A lightweight Android floating launcher with a movable bubble, an iPhone-inspired app shelf, and optional Shizuku-assisted freeform launching.

## Features
- Choose which installed launcher apps appear in the floating shelf.
- Keep a small, draggable launcher bubble above other apps.
- Open the selected app shelf without leaving the current app.
- Use Shizuku (ADB/shell permission) to request Android freeform window mode when the device firmware supports it.
- Fall back to normal app launching when freeform mode is unavailable.
- Run the user-visible overlay as a foreground service.

## Requirements
- Android 8.0 (API 26) or newer.
- Allow **Display over other apps**.
- Shizuku is optional. Start Shizuku and grant StarFloat its permission to try freeform launching.
- Device firmware must expose Android freeform / windowed mode for actual third-party app windows. Shizuku cannot add this feature to firmware that does not support it.

## Screen-off and background behavior
The foreground service can remain active while StarFloat is in the background, subject to Android and OEM battery-management rules. A display overlay cannot be seen or interacted with while the screen is off. Apps that are opened may pause or stop their own UI when the display sleeps; StarFloat does not force the screen to stay awake.

On some phones, including vendor-customized Android builds, you may need to allow background activity / auto-start for StarFloat in system settings.

## Build
Open the **Actions** tab and run **Android APK** (or push a commit). The workflow installs Gradle and Android SDK 35, builds the debug APK, and uploads `app-debug.apk` as an artifact.

The generated APK is unsigned for Play Store distribution and intended for local testing.
