# Agent Island

Follow coding agents from the top of your Android screen. Tap below the camera to see what is running, what needs your input and what just finished.

**Independent, unofficial companion for T3 Code.** This project is not affiliated with, endorsed by or maintained by T3 Tools, Inc.

**[Download Android APK · 0.1.0-alpha01](https://github.com/djordjeveljkovic/agent-island/releases/download/v0.1.0-alpha01/Agent-Island-0.1.0-alpha01-arm64-v8a.apk)** · [Release notes and SHA-256](https://github.com/djordjeveljkovic/agent-island/releases/tag/v0.1.0-alpha01)

Android 16+ · ARM64. Open the downloaded APK on your phone, install it and follow [Setup](#setup). Building from source is optional. Read the [permission and privacy notes](SECURITY.md) before granting access.

[![Verify](https://github.com/djordjeveljkovic/agent-island/actions/workflows/verify.yml/badge.svg)](https://github.com/djordjeveljkovic/agent-island/actions/workflows/verify.yml)
[![License](https://img.shields.io/badge/license-MIT-58e8c8)](LICENSE)

<img src="docs/tasks.png" alt="Agent Island activity panel showing a question, active tasks and recent completions with sample data" width="305"> <img src="docs/camera.png" alt="Android settings for a pill around the camera cutout" width="270">

## What you get

- A moving indicator during work, a pulse for approvals and questions, and a still indicator when work finishes.
- **All**, **Live** and **Recent** views when both active tasks and history exist. Tap a task to open its thread in the official mobile app.
- Separate alerts for approvals, questions, completions and failures. Adjust sound and vibration, then send a five-second preview.
- An expandable notification or a request for Android Live Updates. Android and your device manufacturer decide whether to promote it.
- Two sources of activity. Mirror notifications already delivered by the official app, or connect the optional read-only desktop bridge for more detail.

**Public alpha.** The Android build targets ARM64 devices running Android 16 or newer. The reference desktop setup uses Linux. The bridge depends on the current local database schema. There is no hosted Agent Island service. Signed APKs are distributed through GitHub Releases.

## Camera and display

Open **Camera** and turn on the indicator. Grant permission to display over other apps. The app uses the display geometry reported by Android and requires no camera access.

| Shape | Use it for |
| --- | --- |
| Automatic | Fit the reported top cutout. Fall back to a slim bar if none is reported. |
| Circle | A single lens with manual diameter control. |
| Pill | A wide or double opening with separate height and width. |
| Notch | An opening that touches the top edge. |
| No cutout | A slim activity bar below the status area, including phones with a hidden camera. |

Choose **Follow cutout**, **Left**, **Center** or **Right**. Use the offset sliders for large moves and the arrows for single-pixel adjustments. Enable **Show area background** to see the green touch target while calibrating. Its width and height are independent of the visual outline. Manual placement can cover the clock or other system icons. Some devices hide their true camera bounds. Use manual settings if the automatic placement looks wrong.

The overlay hides in landscape and on the lock screen. You can switch off **Show camera island** and keep the notification shade controls.

## Build

Use Linux x86-64, JDK 21 or 25, Go 1.27.4 or a Go installation with automatic toolchain downloads enabled, Bash and the Android SDK command-line tools. The Gradle wrapper builds the embedded Android network library using the NDK.

```sh
git clone https://github.com/djordjeveljkovic/agent-island.git
cd agent-island
export ANDROID_HOME="$HOME/Android/Sdk"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
  "platforms;android-37.0" "build-tools;36.0.0" "ndk;27.1.12297006" "platform-tools"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
./gradlew :app:assembleDebug
adb devices
adb -s YOUR_DEVICE install -r app/build/outputs/apk/debug/app-debug.apk
```

Replace YOUR_DEVICE with the target from adb devices. Gradle uses a local debug signing key. Keep it private. The public application ID is `io.github.djordjeveljkovic.agentisland`. A personal build with another ID keeps its own settings and permissions. Running both overlays can cause overlapping touch targets.

## Setup

1. Open Agent Island and allow notifications. Under **Permissions & access**, enable notification access for Agent Island. Review [what this allows](SECURITY.md) before granting it.
2. Try **Preview for 12 seconds**. For basic mirroring, install the official mobile app and enable its agent notifications. Mirroring can show only what arrives on the phone.
3. For live desktop status, follow the [bridge setup](bridge/README.md). Choose direct Wi-Fi, Tailscale, or both. Pairing uses ADB once. Normal operation requires no ADB connection.
4. Use **Alerts** to choose vibration and sound by category. Android channel settings and Do Not Disturb take precedence.

The desktop needs to remain awake and connected for the live feed. Android background limits can delay alerts. If updates stop with the screen off, check battery restrictions for Agent Island. Allowing unrestricted background use can increase battery drain.

## Development

Run the [local checks](CONTRIBUTING.md). The [security policy](SECURITY.md) describes stored data and device revocation. See [attribution](NOTICE.md) and the [MIT license](LICENSE).
