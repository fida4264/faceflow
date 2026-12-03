package com.example.faceflow.actions

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionExecutorTest {

    @Test
    fun `only directional swipes, like reel and media play pause are safe actions`() {
        val safe = listOf(
            ActionType.SCROLL_DOWN,
            ActionType.SCROLL_UP,
            ActionType.SWIPE_LEFT,
            ActionType.SWIPE_RIGHT,
            ActionType.LIKE_REEL,
            ActionType.TOGGLE_PLAY_PAUSE
        )
        val blocked = listOf(
            ActionType.BACK,
            ActionType.HOME,
            ActionType.RECENTS,
            ActionType.NONE
        )

        safe.forEach { assertTrue("${it.name} should be allowed", ActionSwipePlans.isSafeAction(it)) }
        blocked.forEach { assertFalse("${it.name} should be blocked", ActionSwipePlans.isSafeAction(it)) }
    }

    @Test
    fun `vertical scrolls are long constant-x 240 ms drags`() {
        val down = ActionSwipePlans.forAction(ActionType.SCROLL_DOWN)!!
        assertEquals(0.50f, down.startXFraction, 0.0001f)
        assertEquals(0.78f, down.startYFraction, 0.0001f)
        assertEquals(0.50f, down.endXFraction, 0.0001f)
        assertEquals(0.22f, down.endYFraction, 0.0001f)
        assertEquals(240L, down.durationMs)

        val up = ActionSwipePlans.forAction(ActionType.SCROLL_UP)!!
        assertEquals(0.50f, up.startXFraction, 0.0001f)
        assertEquals(0.22f, up.startYFraction, 0.0001f)
        assertEquals(0.50f, up.endXFraction, 0.0001f)
        assertEquals(0.78f, up.endYFraction, 0.0001f)
        assertEquals(240L, up.durationMs)
    }

    @Test
    fun `horizontal swipes are long constant-y drags and right swipe clears left edge`() {
        val left = ActionSwipePlans.forAction(ActionType.SWIPE_LEFT)!!
        assertEquals(0.82f, left.startXFraction, 0.0001f)
        assertEquals(0.50f, left.startYFraction, 0.0001f)
        assertEquals(0.18f, left.endXFraction, 0.0001f)
        assertEquals(0.50f, left.endYFraction, 0.0001f)
        assertEquals(240L, left.durationMs)

        val right = ActionSwipePlans.forAction(ActionType.SWIPE_RIGHT)!!
        assertEquals(0.24f, right.startXFraction, 0.0001f)
        assertEquals(0.50f, right.startYFraction, 0.0001f)
        assertEquals(0.84f, right.endXFraction, 0.0001f)
        assertEquals(0.50f, right.endYFraction, 0.0001f)
        assertEquals(220L, right.durationMs)
    }

    @Test
    fun `every directional drag travels far beyond touch slop`() {
        val width = 1080
        val height = 2400

        ActionType.entries.forEach { action ->
            val plan = ActionSwipePlans.forAction(action) ?: return@forEach
            val travel = abs(plan.endX(width) - plan.startX(width)) +
                abs(plan.endY(height) - plan.startY(height))
            assertTrue("${action.name} travel was only $travel px", travel > 100f)
        }
    }

    @Test
    fun `play pause has no screen gesture and unsupported actions have no tap plan`() {
        assertNull(ActionSwipePlans.forAction(ActionType.TOGGLE_PLAY_PAUSE))
        assertNull(ActionSwipePlans.forAction(ActionType.BACK))
        assertNull(ActionSwipePlans.forAction(ActionType.HOME))
        assertNull(ActionSwipePlans.forAction(ActionType.RECENTS))
        assertNull(ActionSwipePlans.forAction(ActionType.NONE))
    }

    @Test
    fun `only like reel uses a centered double tap of two 45 ms strokes 95 ms apart`() {
        val tap = ActionTapPlans.forAction(ActionType.LIKE_REEL)!!
        assertEquals(0.50f, tap.xFraction, 0.0001f)
        assertEquals(0.50f, tap.yFraction, 0.0001f)
        assertEquals(45L, tap.strokeDurationMs)
        assertEquals(95L, tap.tap2DelayAfterTap1CompleteMs)

        ActionType.entries
            .filter { it != ActionType.LIKE_REEL }
            .forEach { assertNull("${it.name} must not dispatch a tap", ActionTapPlans.forAction(it)) }
    }
}
