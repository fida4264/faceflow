# CLAUDE.md — FaceFlow (working name)

Read this file and `SPEC.md` at the start of every session.

## What we are building
An Android app that lets the user control **any app** (Instagram Reels, YouTube, Shorts, PDFs, articles, browsers) hands-free with **face and head gestures** picked up by the front camera.
- Raise eyebrows → scroll / next reel
- Turn head left/right → swipe left/right
- More gestures and actions are added over time, so the gesture → action system must be **pluggable and user-configurable**.

The user starts/pauses it from a small **floating bubble** that sits on top of every app and can be dragged to the screen edge. The floating bubble stays hidden when the Accessibility Service is first enabled, only appears when the user explicitly turns FaceFlow ON inside `MainActivity`, and automatically hides + stops the camera if the user swipes FaceFlow away from Recent Apps (`onTaskRemoved`).

Planned for Phase 3.5 (after Settings & Calibration): **Face authentication**, allowing the user to enroll specific authorized faces locally so gestures only trigger for registered users.

## Tech stack (do not change without asking)
- Language: **Kotlin** only. UI: **Jetpack Compose** (Material 3).
- minSdk **26**, targetSdk / compileSdk **35**. Gradle Kotlin DSL + version catalog (`libs.versions.toml`).
- Camera: **CameraX** (`ImageAnalysis`, 640x480, `STRATEGY_KEEP_ONLY_LATEST`).
- Face tracking: **MediaPipe Tasks Vision – FaceLandmarker** (`com.google.mediapipe:tasks-vision`), `LIVE_STREAM` mode, `outputFaceBlendshapes = true`, `outputFacialTransformationMatrixes = true`, model `face_landmarker.task` in `app/src/main/assets/`.
- Settings storage: **DataStore (Preferences)**.
- Async: Kotlin **coroutines + Flow**. No RxJava.
- No dependency-injection framework for now — simple constructors / a small `AppContainer`.
- **No INTERNET permission.** Nothing leaves the device.

## Architecture
One `AccessibilityService` is the heart of the app (same approach as Google's open-source Project Gameface for Android — use it as a reference when stuck):
- It hosts the floating bubble as a `TYPE_ACCESSIBILITY_OVERLAY` window (no "draw over other apps" permission needed).
- It runs the camera + face pipeline.
- It performs actions with `dispatchGesture()` and `performGlobalAction()`.

```
app/src/main/java/<package>/
  service/   FaceControlService.kt        AccessibilityService: lifecycle, wires everything together
  camera/    CameraPipeline.kt            CameraX setup, frame throttling, start/stop
  vision/    FaceAnalyzer.kt              MediaPipe wrapper -> emits FaceSignals
             FaceSignals.kt               data class: blendshapes map, yaw, pitch, roll, faceFound, timestamp
  gestures/  GestureType.kt               enum of gestures (EYEBROW_RAISE, HEAD_LEFT, HEAD_RIGHT, NOD_UP, ...)
             GestureDetector.kt           interface: (FaceSignals) -> GestureType?
             detectors/                   one class per gesture
             GestureEngine.kt             runs all detectors, applies cooldown, emits GestureEvent
             Calibration.kt               per-user baselines and thresholds
  actions/   ActionType.kt                enum (SCROLL_DOWN, SCROLL_UP, SWIPE_LEFT, SWIPE_RIGHT, BACK, HOME, RECENTS, PLAY_PAUSE, NONE)
             ActionExecutor.kt            turns ActionType into dispatchGesture / global action / media key
  overlay/   BubbleController.kt          draggable bubble, states: OFF / ACTIVE / PAUSED / NO_FACE (hidden until explicitly turned ON in MainActivity; hidden on task removal)
  auth/      (Phase 3.5)                  on-device face enrollment & verification for authorized users
  settings/  SettingsRepository.kt        DataStore: mappings, sensitivities, cooldowns, calibration, enrolled faces
  ui/        MainActivity + Compose screens: Onboarding, Home, Gesture mapping, Calibration, Settings
res/xml/accessibility_service_config.xml   canPerformGestures="true"
```

### Rules for the gesture system
- **Detectors must be pure Kotlin** (no Android imports) so they can be unit tested with fake `FaceSignals`.
- Every gesture uses: calibrated **baseline** + **threshold**, a minimum **hold time** (~150 ms), **hysteresis** (must drop back below a lower threshold before it can fire again), and a global **cooldown** (default 800 ms).
- Head turn fires once on "turn past ~20° then return toward centre", never repeatedly while held.
- Eyebrow raise uses `browInnerUp` plus `browOuterUpLeft/Right` blendshapes.
- Yaw/pitch/roll come from the facial transformation matrix (convert to Euler angles in degrees).
- Adding a new gesture = add an enum value + one detector class + register it. Adding a new action = enum value + one branch in `ActionExecutor`. Keep it that simple.

### Rules for actions
- Scroll/swipe = `GestureDescription` stroke, ~250 ms, from 70% → 30% of the screen (vertical) or 80% → 20% (horizontal), centred.
- PLAY_PAUSE = media key via `AudioManager.dispatchMediaKeyEvent`.

## Performance & battery (important)
- Analyse at most ~15 fps; drop extra frames.
- Try MediaPipe GPU delegate, fall back to CPU.
- Auto-pause analysis when the screen turns off, and show NO_FACE on the bubble if no face for 3 s.
- Stop the camera completely when the user turns the feature OFF.
- Keep the bubble hidden when `FaceControlService` first connects; only show it when the user turns FaceFlow ON inside `MainActivity`, and hide it + stop the camera in `onTaskRemoved`.

## Known risks — verify early, don't assume
- Confirm the camera keeps running inside the AccessibilityService while other apps are in the foreground on **Android 14+** (test on a real phone). If it doesn't, report the exact error before trying workarounds.
- Some apps (e.g. games, banking apps) may block or ignore injected gestures — that's acceptable, just log it.
- Play Store requires an Accessibility API declaration + prominent in-app disclosure. Keep a clear onboarding screen explaining camera + accessibility use.

## How to work in this repo
- Work **one phase from SPEC.md at a time**. Don't start the next phase unless asked.
- After every change, run `./gradlew assembleDebug` and fix all errors before saying you're done. Run `./gradlew test` when gesture code changes.
- Write unit tests for every detector and for `GestureEngine` cooldown/hysteresis.
- Log with tag `FaceFlow` (`Log.d("FaceFlow", ...)`), including live blendshape/yaw values in a debug mode — these are needed to tune thresholds.
- Ask before adding a new dependency or doing a large refactor.
- When a phase is done, tick its boxes in `SPEC.md` and summarise what to test on the phone.
- Keep code readable: the owner is a student learning Android, so add short comments on anything non-obvious (accessibility service, CameraX lifecycle, MediaPipe callbacks).
