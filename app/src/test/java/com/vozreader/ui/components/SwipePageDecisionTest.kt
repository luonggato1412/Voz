package com.vozreader.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipePageDecisionTest {

    private val trigger = 200f
    private val flickDistance = 110f
    private val flickVelocity = 1600f

    private fun resolve(dx: Float, velocity: Float = 0f, hasPrev: Boolean = true, hasNext: Boolean = true) =
        SwipePageDecision.resolveAction(
            totalDx = dx,
            velocityPxPerSec = velocity,
            triggerDistancePx = trigger,
            quickFlickDistancePx = flickDistance,
            quickFlickVelocityPxPerSec = flickVelocity,
            hasPrev = hasPrev,
            hasNext = hasNext,
        )

    @Test
    fun swipeLeftPastThreshold_goesToNextPage() {
        assertEquals(SwipePageAction.NEXT_PAGE, resolve(dx = -250f))
    }

    @Test
    fun swipeRightPastThreshold_goesToPreviousPage() {
        assertEquals(SwipePageAction.PREV_PAGE, resolve(dx = 250f))
    }

    @Test
    fun shortSlowSwipe_doesNothing() {
        assertEquals(SwipePageAction.NONE, resolve(dx = -120f, velocity = -300f))
    }

    @Test
    fun quickFlick_turnsPageEvenBelowDistanceThreshold() {
        assertEquals(SwipePageAction.NEXT_PAGE, resolve(dx = -130f, velocity = -2200f))
        assertEquals(SwipePageAction.PREV_PAGE, resolve(dx = 130f, velocity = 2200f))
    }

    @Test
    fun flickAgainstDragDirection_isIgnored() {
        assertEquals(SwipePageAction.NONE, resolve(dx = -130f, velocity = 2200f))
        assertEquals(SwipePageAction.NONE, resolve(dx = -260f, velocity = 1200f))
        assertEquals(SwipePageAction.NONE, resolve(dx = 260f, velocity = -1200f))
    }

    @Test
    fun boundaries_blockSwipeOnFirstAndLastPage() {
        assertEquals(SwipePageAction.NONE, resolve(dx = 300f, hasPrev = false))
        assertEquals(SwipePageAction.NONE, resolve(dx = -300f, hasNext = false))
    }

    @Test
    fun directionLock_prefersVerticalScrollWhenDiagonal() {
        val slop = 20f
        assertTrue(SwipePageDecision.shouldLockHorizontal(totalDx = 60f, totalDy = 10f, touchSlopPx = slop))
        assertFalse(SwipePageDecision.shouldLockHorizontal(totalDx = 60f, totalDy = 55f, touchSlopPx = slop))
        assertTrue(SwipePageDecision.shouldAbortForVertical(totalDx = 15f, totalDy = 40f, touchSlopPx = slop))
        assertFalse(SwipePageDecision.shouldAbortForVertical(totalDx = 60f, totalDy = 10f, touchSlopPx = slop))
    }

    @Test
    fun edgeExclusion_preservesSystemBackGesture() {
        assertTrue(SwipePageDecision.isInsideEdgeExclusion(startX = 10f, containerWidth = 1080f, edgeExclusionPx = 60f))
        assertTrue(SwipePageDecision.isInsideEdgeExclusion(startX = 1050f, containerWidth = 1080f, edgeExclusionPx = 60f))
        assertFalse(SwipePageDecision.isInsideEdgeExclusion(startX = 540f, containerWidth = 1080f, edgeExclusionPx = 60f))
    }
}
