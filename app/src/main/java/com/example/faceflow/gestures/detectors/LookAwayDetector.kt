package com.example.faceflow.gestures.detectors

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureDetector
import com.example.faceflow.gestures.GestureType
import com.example.faceflow.vision.FaceSignals

class LookAwayDetector(
    private val calibration: Calibration = Calibration()
) : GestureDetector {

    private enum class State {
        WAITING_FOR_TRACKED_FACE,
        TRACKING,
        FACE_LOST,
        AUTO_PAUSED,
        FACE_RETURNED
    }

    private var state: State = State.WAITING_FOR_TRACKED_FACE
    private var faceLostStartMs: Long = 0L
    private var faceReturnStartMs: Long = 0L

    override fun detect(signals: FaceSignals): GestureType? {
        if (!signals.faceFound) {
            return when (state) {
                State.TRACKING -> {
                    state = State.FACE_LOST
                    faceLostStartMs = signals.timestampMs
                    null
                }

                State.FACE_LOST -> {
                    if (signals.timestampMs - faceLostStartMs >= calibration.lookAwayPauseMs) {
                        state = State.AUTO_PAUSED
                        GestureType.LOOK_AWAY_PAUSE
                    } else {
                        null
                    }
                }

                State.FACE_RETURNED -> {
                    state = State.AUTO_PAUSED
                    null
                }

                State.WAITING_FOR_TRACKED_FACE,
                State.AUTO_PAUSED -> null
            }
        }

        return when (state) {
            State.WAITING_FOR_TRACKED_FACE,
            State.FACE_LOST -> {
                state = State.TRACKING
                null
            }

            State.AUTO_PAUSED -> {
                state = State.FACE_RETURNED
                faceReturnStartMs = signals.timestampMs
                null
            }

            State.FACE_RETURNED -> {
                if (signals.timestampMs - faceReturnStartMs >= calibration.lookBackResumeMs) {
                    state = State.TRACKING
                    GestureType.LOOK_AWAY_RESUME
                } else {
                    null
                }
            }

            State.TRACKING -> null
        }
    }

    override fun reset() {
        state = State.WAITING_FOR_TRACKED_FACE
        faceLostStartMs = 0L
        faceReturnStartMs = 0L
    }
}
