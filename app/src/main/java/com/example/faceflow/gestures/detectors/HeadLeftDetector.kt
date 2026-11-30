package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureType

/**
 * Detects a physical head turn to the user's left (negative front-camera yaw).
 */
class HeadLeftDetector(
    calibration: Calibration = Calibration()
) : HeadTurnDetector(
    gesture = GestureType.HEAD_LEFT,
    directionSign = -1f,
    calibration = calibration
)
