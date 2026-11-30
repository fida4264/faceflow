# SPEC.md — FaceFlow feature plan

Vision: control any Android app hands-free with face and head gestures, started from a floating bubble. Built in phases; each phase must work on a real phone before moving on.

---

## Phase 1 — MVP: eyebrow raise scrolls any app
- [x] Project setup: Kotlin, Compose, CameraX, MediaPipe tasks-vision, `face_landmarker.task` in assets
- [x] `FaceControlService` (AccessibilityService) + `accessibility_service_config.xml` with `canPerformGestures`
- [x] Simple MainActivity: camera permission request + button that opens Accessibility Settings
- [x] Floating bubble (accessibility overlay): tap = ACTIVE / PAUSED, draggable
- [x] Camera + FaceAnalyzer running inside the service, emitting `FaceSignals`
- [x] Eyebrow-raise detector with fixed threshold, hold time, hysteresis, 800 ms cooldown
- [x] Eyebrow raise → SCROLL_DOWN via `dispatchGesture`
- [x] Debug log of `browInnerUp` value every ~0.5 s

**Done when:** with Instagram Reels and YouTube Shorts open, raising eyebrows moves to the next video reliably, and normal talking/blinking does not trigger it.

## Phase 2 — Head gestures
- [ ] Head pose (yaw, pitch, roll) from transformation matrix
- [ ] HEAD_LEFT → SWIPE_LEFT, HEAD_RIGHT → SWIPE_RIGHT (fire on turn-and-return)
- [ ] NOD_UP → SCROLL_UP
- [ ] Unit tests for each detector

**Done when:** you can swipe between Instagram tabs/stories and go back up a feed using only head movements.

## Phase 3 — Customisation
- [ ] DataStore settings: gesture → action mapping, per-gesture sensitivity, cooldown
- [ ] Gesture mapping screen (pick action for each gesture, or NONE)
- [ ] Calibration screen: neutral face for 3 s, then "raise eyebrows 3 times", "turn head left/right" → saves baselines/thresholds
- [ ] Live preview screen showing current values + which gesture fired (for tuning)
- [ ] Extra actions: BACK, HOME, RECENTS, PLAY_PAUSE

**Done when:** a different person can calibrate and use it without code changes.

## Phase 4 — Polish & battery
- [ ] ~15 fps cap, GPU delegate with CPU fallback
- [ ] Auto-pause on screen off; NO_FACE bubble state after 3 s without a face
- [ ] Bubble snaps to screen edge, small/semi-transparent when idle, long-press = quick settings
- [ ] Optional per-app profiles (e.g. different mapping for YouTube vs a PDF reader)
- [ ] Onboarding flow with clear camera + accessibility disclosure

**Done when:** 30 minutes of reels use is smooth and battery drain is acceptable.

## Phase 5 — Release
- [ ] App icon, name, privacy policy (camera data processed on-device, never stored or sent)
- [ ] Play Store Accessibility API declaration + demo video
- [ ] Signed release build, internal testing track

---

## Future ideas (backlog — add freely)
- Wink left/right, smile, open mouth as extra gestures
- Gesture combos (e.g. hold eyebrows 1 s = pause app)
- Auto-scroll speed control for reading mode
- Usage stats ("scrolled 340 reels hands-free today")
