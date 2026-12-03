<div align="center">
  <h1>FaceFlow</h1>
  <p><strong>Hands-Free Android Navigation Powered by On-Device Facial Landmark Tracking</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform Android" />
    <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Language Kotlin" />
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20(Material%203)-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Vision-MediaPipe%20478%20Landmarks-0097A7?style=flat-square" alt="MediaPipe" />
    <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device-10B981?style=flat-square" alt="100% On-Device" />
  </p>
</div>

---

## Overview

**FaceFlow** is a privacy-first Android accessibility and hands-free control application that lets users scroll feeds, swipe pages, like short-form videos, and auto-pause media using subtle facial gestures and eye gaze—without touching the screen.

All camera frames and 478-point 3D facial landmarks are processed **100% locally on-device** using CameraX and Google MediaPipe `FaceLandmarker`. No video, facial geometry, or telemetry ever leaves the phone.

---

## Key Features

- **Effortless Gesture Controls**
  - **Eyebrow Raise** → Scroll Down / Next Reel
  - **Head Turn Left** → Swipe Left
  - **Head Turn Right** → Swipe Right
  - **Double Blink** → Like Reel / Double-Tap Media
  - **Eye Look-Away** → Auto-Pause Playback (resumes automatically when looking back)
- **Non-Clumsy Single-Winner Gesture Engine**
  - Mutual-exclusion arbitration, refractory cooldowns, axis re-arm thresholds, and sudden-jolt velocity guards prevent accidental double-triggers or unintended taps.
  - Automatically pauses gesture execution on the Android Home Launcher and inside FaceFlow itself.
- **Multi-User Biometric Face Security**
  - Extracts a normalized 16-dimensional 3D facial geometry signature on-device to lock control exclusively to enrolled user profiles.
  - Supports enrolling and managing multiple trusted users locally with zero cloud storage.
- **Battery-Efficient Background Overlay**
  - Throttles camera inference to ~15 FPS with GPU delegate acceleration and automatic CPU fallback.
  - Minimalist, edge-snapping floating status bubble (28dp, semi-transparent when idle) with long-press quick settings and automatic pause when the screen turns off.
- **Adaptive Material 3 Interface**
  - Clean Light and Dark themes with a 3-tab floating navigation bar (**Control**, **Gestures**, and **Security**), per-app gesture filtering (Instagram, YouTube, Chrome, or All Apps), and guided onboarding calibration.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Concurrency** | Kotlin, Coroutines, StateFlow |
| **UI Framework** | Jetpack Compose, Material 3 (Adaptive Light/Dark) |
| **Computer Vision** | CameraX (`ImageAnalysis`), MediaPipe Tasks Vision (`FaceLandmarker` — 478 landmarks + 52 ARKit blendshapes) |
| **System Integration** | Android `AccessibilityService` (`dispatchGesture`), `WindowManager` System Overlay, `AudioManager` Media Keys |
| **Local Persistence** | DataStore / SharedPreferences (on-device settings & 16D facial profiles) |

---

## Architecture

```text
app/src/main/java/com/example/faceflow/
├── camera/          # CameraX lifecycle binding & ~15 FPS frame throttling
├── vision/          # MediaPipe FaceLandmarker wrapper, iris gaze & head pose extraction
├── gestures/        # Single-winner GestureEngine, detectors, calibration & cooldown state
├── security/        # 16D facial vector extraction, cosine similarity gate & multi-profile store
├── actions/         # Non-clicking directional Accessibility swipe & media-key dispatcher
├── overlay/         # Edge-snapping floating bubble controller & quick settings
├── service/         # Foreground AccessibilityService & screen-off lifecycle management
└── ui/              # Material 3 Control, Gestures, Security screens & biometric scanner
```

---

## Getting Started

### Prerequisites
- Android Studio Ladybug or newer (JDK 17+)
- Android device running **Android 8.0 (API 26)** or higher with a front-facing camera

### Build & Run Locally

```bash
# 1. Clone the repository
git clone [https://github.com/fida4264/faceflow.git](https://github.com/fida4264/faceflow.git)
cd faceflow

# 2. Build the debug APK and run unit tests
./gradlew assembleDebug testDebugUnitTest

# 3. Install on a connected Android device via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### First-Time Setup on Device
1. Open **FaceFlow** and complete the quick **Biometric Face Scan** to enroll your primary profile.
2. Grant **Camera**, **Display Over Other Apps**, and **Accessibility Service** permissions when prompted.
3. Toggle **FaceFlow Active** ON, open **YouTube Shorts** or **Instagram Reels**, and navigate hands-free.

---

## Privacy & Security

- **Zero Data Collection:** FaceFlow contains no analytics SDKs, ad networks, or backend servers.
- **Ephemeral Frame Processing:** Camera frames are analyzed in volatile memory and discarded immediately after landmark extraction.
- **Explicit Accessibility Scope:** Android's `AccessibilityService` is used strictly to perform user-initiated directional scroll/swipe gestures and media double-taps—never to read screen text or passwords.
- See [PRIVACY_POLICY.md](PRIVACY_POLICY.md) for full details.

---

## License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
