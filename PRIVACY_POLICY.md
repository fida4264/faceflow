---
title: FaceFlow Privacy Policy
---

# FaceFlow Privacy Policy

**Effective date:** December 2, 2026

FaceFlow is a hands-free accessibility app that lets you control other apps with face and head gestures. This policy explains exactly what FaceFlow does with your data. The short version: **everything stays on your device.**

## 1. Camera and facial landmark data

FaceFlow uses the front camera only while you turn tracking ON.

- Camera frames and the 478 facial landmarks detected by the on-device MediaPipe Face Landmarker are processed **100% locally on your device**.
- Frames and landmarks are held in **volatile memory** only for as long as they are needed to recognise a gesture.
- Camera frames and landmarks are **never recorded, saved, or transmitted to any server**.
- FaceFlow does not request the Android `INTERNET` permission, so it cannot send camera data off the device.

## 2. Face profiles and calibration data

Face-lock is optional. If you choose to enrol a face:

- FaceFlow stores a compact mathematical face signature and your personal gesture calibration values in the app's **private on-device storage**.
- These values are used only to recognise an enrolled user and personalise gesture thresholds.
- They are never uploaded, shared, or sold.
- You can delete enrolled profiles at any time from the **Security** tab, or remove all data by clearing FaceFlow's app storage or uninstalling the app.

## 3. AccessibilityService disclosure

FaceFlow uses Android's `AccessibilityService` solely to provide hands-free control:

- Show the small floating control bubble over other apps.
- Perform **user-initiated scroll and swipe gestures** with `dispatchGesture()` so you can navigate apps without touching the screen.
- Use `performGlobalAction()` only for the BACK, HOME, or RECENTS actions that you explicitly map to a face gesture.

FaceFlow **does not** inspect, collect, store, or transmit screen content, text, passwords, messages, keystrokes, or any other app data. The accessibility service is not used to monitor your activity, and no accessibility event data leaves your device.

You can disable FaceFlow at any time in Android Settings → Accessibility, or by turning FaceFlow OFF inside the app.

## 4. Permissions FaceFlow requests

| Permission | Why it is needed |
| --- | --- |
| `CAMERA` | To detect face and head gestures in real time. |
| `BIND_ACCESSIBILITY_SERVICE` | To show the floating bubble and perform the gestures you choose. |

FaceFlow does **not** request internet, location, contacts, microphone, storage, or advertising permissions.

## 5. Analytics, advertising, and third parties

FaceFlow contains:

- No advertising SDKs.
- No analytics or crash-reporting SDKs.
- No cloud processing or remote APIs.
- No tracking pixels, cookies, or user accounts.

The face-tracking model runs entirely on-device through Google MediaPipe Tasks Vision. MediaPipe processes the local camera feed on your phone; FaceFlow does not send that feed to Google or anyone else.

## 6. Data retention and deletion

- Live camera frames and landmarks are discarded immediately after each frame is processed.
- Enrolled face signatures and calibration values remain on your device until you delete them.
- Uninstalling FaceFlow removes all locally stored app data, subject to Android's normal backup settings.

## 7. Children

FaceFlow is not directed at children under 13 and does not knowingly collect personal information from children. Because the app does not transmit data off the device, no personal information is collected by the developer through the app.

## 8. Changes to this policy

If FaceFlow's data practices change, this policy will be updated and the effective date above will be revised. Material changes will be reflected in the app or on the app's Google Play listing.

## 9. Contact

For privacy questions, contact the developer through the **FaceFlow listing on Google Play**.

---

FaceFlow is designed to be private by architecture: no internet permission, no cloud dependency, and no camera data leaving your phone.
