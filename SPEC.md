# SPEC.md — FaceFlow feature plan

Vision: control any Android app hands-free with face and head gestures, started from a floating bubble. Built in phases; each phase must work on a real phone before moving on.

---

## Phase 1 — MVP: eyebrow raise scrolls any app
- [x] Project setup: Kotlin, Compose, CameraX, MediaPipe tasks-vision, `face_landmarker.task` in assets
- [x] `FaceControlService` (AccessibilityService) + `accessibility_service_config.xml` with `canPerformGestures`
- [x] Simple MainActivity: camera permission request + button that opens Accessibility Settings
- [x] Floating bubble (accessibility overlay): tap = ACTIVE / PAUSED, draggable
- [x] Camera + FaceAnalyzer running inside the service, emitting `FaceSignals`
- [x] Eyebrow-raise detector using `browInnerUp >= 0.45` for 80 ms, re-arm below `0.25`, 550 ms cooldown
- [x] Eyebrow raise → SCROLL_DOWN via `dispatchGesture`
- [x] Debug log of `browInnerUp` value every ~0.5 s

**Done when:** with Instagram Reels and YouTube Shorts open, raising eyebrows moves to the next video reliably, and normal talking/blinking does not trigger it.

## Phase 2 — Head gestures
- [x] Head pose (yaw, pitch, roll) from transformation matrix
- [x] HEAD_LEFT → SWIPE_LEFT, HEAD_RIGHT → SWIPE_RIGHT (fire immediately after 80 ms hold, no return required)
- [x] CHEEK_PUFF → SCROLL_UP (previous reel; posture-immune, `cheekPuff ≥ 0.55` for 80 ms, re-arm below 0.25; head pitch ignored)
- [x] Bubble lifecycle control: stay hidden when Accessibility Service is first enabled, show only when turned ON inside MainActivity, and auto-hide + stop camera on `onTaskRemoved`
- [x] Unit tests for each detector

**Done when:** you can swipe between Instagram tabs/stories and go back up a feed using only head movements, and the floating bubble only appears when explicitly turned ON inside the app and cleans up if the app is swiped away from Recent Apps.

## Phase 2.5 — Look-away auto-pause
- [x] `TOGGLE_PLAY_PAUSE` action: 50 ms tap at screen centre for Reels, Shorts and standard video players
- [x] `LookAwayDetector` emits pause after 1200 ms without a face and resume after 250 ms with a face
- [x] Look-away state resets whenever tracking is paused or turned OFF
- [x] Unit tests for look-away pause/resume, thresholds, hysteresis and cooldown

**Done when:** looking away pauses the current video and looking back at the camera resumes it, without triggering repeated toggles.

## Phase 3 — Customisation
- [x] DataStore settings: gesture → action mapping, per-gesture sensitivity, cooldown
- [x] Gesture mapping screen (pick action for each gesture, or NONE)
- [x] Calibration screen: guided neutral / eyebrows / nod / left / right sampling → saves personalized thresholds
- [x] Live preview screen showing current values + which gesture fired (for tuning)
- [x] Extra user-configurable actions: BACK, HOME, RECENTS, TOGGLE_PLAY_PAUSE (play/pause)
- [x] Per-app profiles: foreground package detection, enabled/excluded app rules, automatic pause/resume

**Done when:** a different person can calibrate and use it without code changes.

## Phase 3.5 — Face authentication
- [x] On-device face enrollment for specific authorized users (stored locally, never sent off-device)
- [x] Gate gesture recognition/dispatch on matching an enrolled face so gestures only trigger for registered users
- [x] Manage enrolled faces in Settings (enroll, add, remove authorized profiles)

**Done when:** gestures only trigger when an enrolled user's face is recognized, and unrecognized faces are ignored.

## Phase 4 — Adaptive Material 3 UI/UX redesign
- [x] Light/Dark/System theme toggle in the header, persisted in SharedPreferences
- [x] Exact DESIGN.md colour + typography tokens with 24–28dp squircle cards and 1px borders
- [x] Three-tab floating pill navigation with animated sliding active indicator
- [x] Critically damped spring animations for tab transitions, accordions and power scaling
- [x] Bubble state visuals: Emerald ON, Slate PAUSE, Amber LOCKED/NO_FACE
- [x] Control / Gestures / Security screens wired to existing repositories and service status
- [ ] Optional per-app profiles (e.g. different mapping for YouTube vs a PDF reader)
- [x] Onboarding flow with clear camera + accessibility disclosure

**Done when:** the app has a polished adaptive Material 3 UI with persistent theme selection and fluid, non-bouncy transitions.

## Phase 4.5 — Battery & overlay polish
- [x] ~15 fps cap, GPU delegate with CPU fallback
- [x] Auto-pause on screen off; NO_FACE bubble state after 3 s without a face
- [x] Bubble snaps to screen edge, small/semi-transparent when idle, long-press = quick settings

**Done when:** 30 minutes of reels use is smooth and battery drain is acceptable.

## Phase 5 — Release
- [x] App icon, name, privacy policy (camera data processed on-device, never stored or sent)
- [ ] Play Store Accessibility API declaration + demo video
- [ ] Signed release build, internal testing track

---

## Future ideas (backlog — add freely)
- Wink left/right, smile, open mouth as extra gestures
- Gesture combos (e.g. hold eyebrows 1 s = pause app)
- Auto-scroll speed control for reading mode
- Usage stats ("scrolled 340 reels hands-free today")
