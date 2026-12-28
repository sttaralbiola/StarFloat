# StarFloat

StarFloat is an Android floating launcher with a draggable bubble, an iPhone-inspired app shelf, and optional Shizuku-assisted freeform launch requests.

## Included

- Choose launchable apps from the installed-app list.
- Save the selection locally and show those apps in the floating shelf.
- Drag the StarFloat bubble around the screen.
- Open the shelf above the current app.
- Request Android freeform window mode through Shizuku when available.
- Fall back to a normal app launch when Shizuku is not available or the freeform request fails.
- Keep the overlay service running with a user-visible foreground notification.

## Android compatibility

- Android 8.0 (API 26) or newer.
- Grant Display over other apps before starting the bubble.
- Shizuku is optional. It is used only for the freeform launch attempt.
- Device firmware must support Android freeform / windowed mode for another app to appear in a real resizable window. Shizuku cannot add missing window-management support to firmware.
- Some apps also opt out of resizing, so freeform behavior can vary by app.

## Shizuku setup

1. Install Shizuku from its official download page: https://shizuku.rikka.app/download/
2. Start the Shizuku service. On non-rooted Android 11+ devices, Shizuku can be started with Wireless debugging.
3. Open StarFloat and grant its Shizuku permission.
4. Select apps and activate the floating bubble.

The current Shizuku API dependency is 13.1.5. StarFloat checks permission before requesting a freeform launch and does not need Shizuku for its normal floating launcher.

## Background and screen-off behavior

StarFloat uses a foreground service and a persistent notification so Android can keep the bubble available while the app is in the background. Android and the phone manufacturer's battery-management settings can still stop it. If needed, allow StarFloat's background activity / auto-start and set its battery use to unrestricted in system settings.

When the display is off, an overlay cannot be seen or interacted with. StarFloat does not keep the display awake. Other apps can continue audio or background work only when those apps support it and Android allows it.

## Build an APK

The GitHub Actions workflow is at .github/workflows/build.yaml.

- Push to main, or open Actions → Android APK → Run workflow.
- Download the StarFloat-debug-apk artifact from the completed run.
- The artifact contains app-debug.apk.

The debug APK is intended for local installation and testing. It is not a Play Store release build.
