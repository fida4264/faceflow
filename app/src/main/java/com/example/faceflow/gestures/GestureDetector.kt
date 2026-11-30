package com.example.faceflow.gestures

import com.example.faceflow.vision.FaceSignals

interface GestureDetector {
    fun detect(signals: FaceSignals): GestureType?
    fun reset()
}
