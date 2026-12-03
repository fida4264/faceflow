package com.example.faceflow.gestures

import com.example.faceflow.vision.FaceSignals

interface GestureDetector {
    fun detect(signals: FaceSignals): GestureType?
    fun reset()

    /** Relative overshoot above this detector's threshold, used to pick one winner. */
    fun normalizedMargin(signals: FaceSignals): Float = 0f

    /** True when the signal is fully released (hysteresis level), not just below trigger. */
    fun isNeutral(signals: FaceSignals): Boolean = true

    /** True while the raw gesture signal is below a fraction of its trigger threshold. */
    fun isBelowTriggerFraction(signals: FaceSignals, fraction: Float): Boolean = true
}
