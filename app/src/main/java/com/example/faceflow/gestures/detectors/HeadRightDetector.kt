package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType

/**
 * Detects a physical head turn to the user's right (positive front-camera yaw).
 */
class HeadRightDetector(
    calibration: Calibration = Calibration()
) : HeadTurnDetector(
    gesture = GestureType.HEAD_RIGHT,
    directionSign = 1f,
    calibration = calibration
)
