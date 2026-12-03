package com.example.faceflow.actions

/**
 * Pure description of a directional drag. Keeping this free of Android imports
 * lets us unit-test the exact swipe geometry without an AccessibilityService.
 */
data class ActionSwipePlan(
    val action: ActionType,
    val startXFraction: Float,
    val startYFraction: Float,
    val endXFraction: Float,
    val endYFraction: Float,
    val durationMs: Long
) {
    fun startX(width: Int): Float = width * startXFraction
    fun startY(height: Int): Float = height * startYFraction
    fun endX(width: Int): Float = width * endXFraction
    fun endY(height: Int): Float = height * endYFraction
}

/**
 * Pure description of the intentional double tap used only by LIKE_REEL.
 * Keeping it separate from [ActionSwipePlan] guarantees no other gesture can
 * accidentally produce a tap.
 */
data class ActionTapPlan(
    val action: ActionType,
    val xFraction: Float = 0.50f,
    val yFraction: Float = 0.50f,
    val strokeDurationMs: Long = 45L,
    val strokeGapMs: Long = 95L,
    val tap2DelayAfterTap1CompleteMs: Long = strokeGapMs
) {
    fun startX(width: Int): Float = width * xFraction
    fun startY(height: Int): Float = height * yFraction
    fun secondStrokeStartMs(): Long = strokeDurationMs + strokeGapMs
}

object ActionTapPlans {
    val LIKE_REEL = ActionTapPlan(ActionType.LIKE_REEL)

    fun forAction(action: ActionType): ActionTapPlan? =
        if (action == ActionType.LIKE_REEL) LIKE_REEL else null
}

object ActionSwipePlans {
    const val DURATION_MS = 240L

    private val plans = listOf(
        ActionSwipePlan(
            action = ActionType.SCROLL_DOWN,
            startXFraction = 0.50f,
            startYFraction = 0.78f,
            endXFraction = 0.50f,
            endYFraction = 0.22f,
            durationMs = DURATION_MS
        ),
        ActionSwipePlan(
            action = ActionType.SCROLL_UP,
            startXFraction = 0.50f,
            startYFraction = 0.22f,
            endXFraction = 0.50f,
            endYFraction = 0.78f,
            durationMs = DURATION_MS
        ),
        ActionSwipePlan(
            action = ActionType.SWIPE_LEFT,
            startXFraction = 0.82f,
            startYFraction = 0.50f,
            endXFraction = 0.18f,
            endYFraction = 0.50f,
            durationMs = DURATION_MS
        ),
        ActionSwipePlan(
            action = ActionType.SWIPE_RIGHT,
            startXFraction = 0.24f,
            startYFraction = 0.50f,
            endXFraction = 0.84f,
            endYFraction = 0.50f,
            durationMs = 220L
        )
    ).associateBy { it.action }

    fun forAction(action: ActionType): ActionSwipePlan? = plans[action]

    fun isSafeAction(action: ActionType): Boolean =
        action == ActionType.TOGGLE_PLAY_PAUSE ||
            ActionTapPlans.forAction(action) != null ||
            plans.containsKey(action)
}
