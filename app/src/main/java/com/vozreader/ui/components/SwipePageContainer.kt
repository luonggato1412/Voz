package com.vozreader.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vozreader.domain.model.Pagination
import com.vozreader.ui.theme.LocalVozColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

enum class SwipePageAction {
    NONE,
    PREV_PAGE,
    NEXT_PAGE,
}

/**
 * Pure gesture decision helpers for horizontal swipe pagination.
 * Kept platform-independent so gesture thresholds and boundary rules are unit-tested cleanly.
 */
object SwipePageDecision {

    const val HORIZONTAL_LOCK_RATIO = 1.4f

    fun isInsideEdgeExclusion(
        startX: Float,
        containerWidth: Float,
        edgeExclusionPx: Float,
    ): Boolean {
        if (containerWidth <= edgeExclusionPx * 2f) return false
        return startX < edgeExclusionPx || startX > (containerWidth - edgeExclusionPx)
    }

    fun shouldLockHorizontal(
        totalDx: Float,
        totalDy: Float,
        touchSlopPx: Float,
    ): Boolean {
        val absDx = abs(totalDx)
        val absDy = abs(totalDy)
        return absDx > touchSlopPx && absDx > absDy * HORIZONTAL_LOCK_RATIO
    }

    fun shouldAbortForVertical(
        totalDx: Float,
        totalDy: Float,
        touchSlopPx: Float,
    ): Boolean {
        val absDx = abs(totalDx)
        val absDy = abs(totalDy)
        return absDy > touchSlopPx && absDy >= absDx
    }

    /**
     * Resolves whether releasing a horizontal drag should switch pages.
     * - Swiping left (`totalDx < 0`) advances to the next page.
     * - Swiping right (`totalDx > 0`) returns to the previous page.
     * - Reverse flicking against the drag direction cancels the page turn.
     */
    fun resolveAction(
        totalDx: Float,
        velocityPxPerSec: Float,
        triggerDistancePx: Float,
        quickFlickDistancePx: Float,
        quickFlickVelocityPxPerSec: Float,
        hasPrev: Boolean,
        hasNext: Boolean,
    ): SwipePageAction {
        if (totalDx == 0f) return SwipePageAction.NONE

        // Cancel if user flicked back strongly in the opposite direction before lifting finger.
        val reverseFlickThreshold = quickFlickVelocityPxPerSec * 0.5f
        if (totalDx < 0f && velocityPxPerSec > reverseFlickThreshold) return SwipePageAction.NONE
        if (totalDx > 0f && velocityPxPerSec < -reverseFlickThreshold) return SwipePageAction.NONE

        val passedDistance = abs(totalDx) >= triggerDistancePx
        val passedFlick = abs(totalDx) >= quickFlickDistancePx &&
            abs(velocityPxPerSec) >= quickFlickVelocityPxPerSec &&
            sign(totalDx) == sign(velocityPxPerSec)

        if (!passedDistance && !passedFlick) return SwipePageAction.NONE

        return when {
            totalDx < 0f && hasNext -> SwipePageAction.NEXT_PAGE
            totalDx > 0f && hasPrev -> SwipePageAction.PREV_PAGE
            else -> SwipePageAction.NONE
        }
    }
}

/**
 * Wraps a scrollable screen body (Forum / Thread) to support horizontal swipe page turning:
 * - Swipe left (right-to-left) -> next page
 * - Swipe right (left-to-right) -> previous page
 *
 * Uses two-phase pointer interception:
 * 1. Pre-lock (`PointerEventPass.Main`): respects children (`LazyColumn`, `PullToRefreshBox`, horizontal `CodeBlock`)
 *    and preserves Android 24dp system edge-back gestures.
 * 2. Post-lock (`PointerEventPass.Initial`): intercepts events top-down so vertical lists cannot hijack mid-arc
 *    and row `clickable` handlers do not fire on finger release.
 */
@Composable
fun SwipePageContainer(
    pagination: Pagination,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val vozColors = LocalVozColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val currentPagination by rememberUpdatedState(pagination)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPrev by rememberUpdatedState(onPrevPage)
    val currentOnNext by rememberUpdatedState(onNextPage)

    val edgeExclusionPx = with(density) { 24.dp.toPx() }
    val triggerDistancePx = with(density) { 78.dp.toPx() }
    val quickFlickDistancePx = with(density) { 40.dp.toPx() }
    val quickFlickVelocityPxPerSec = with(density) { 750.dp.toPx() }
    val maxVisualDragPx = with(density) { 112.dp.toPx() }
    val boundaryMaxDragPx = with(density) { 44.dp.toPx() }
    val showIndicatorThresholdPx = with(density) { 14.dp.toPx() }

    val dragOffset = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val touchSlop = viewConfiguration.touchSlop
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    if (!currentEnabled) return@awaitEachGesture
                    if (SwipePageDecision.isInsideEdgeExclusion(
                            startX = down.position.x,
                            containerWidth = size.width.toFloat(),
                            edgeExclusionPx = edgeExclusionPx,
                        )
                    ) {
                        return@awaitEachGesture
                    }

                    val pointerId = down.id
                    val startPos = down.position
                    var lockedHorizontal = false
                    var lockOriginX = startPos.x

                    // Phase 1: Observe in Main pass so child scrollers get priority.
                    while (!lockedHorizontal) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.count { it.pressed } > 1) return@awaitEachGesture
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: return@awaitEachGesture
                        if (!change.pressed || change.isConsumed) return@awaitEachGesture

                        val totalDx = change.position.x - startPos.x
                        val totalDy = change.position.y - startPos.y

                        if (SwipePageDecision.shouldAbortForVertical(totalDx, totalDy, touchSlop)) {
                            return@awaitEachGesture
                        }
                        if (SwipePageDecision.shouldLockHorizontal(totalDx, totalDy, touchSlop)) {
                            if (!currentEnabled) return@awaitEachGesture
                            lockedHorizontal = true
                            lockOriginX = change.position.x
                            change.consume()
                        }
                    }

                    // Phase 2: Locked horizontal swipe in Initial pass + VelocityTracker.
                    val velocityTracker = VelocityTracker()
                    var lastRawDx = 0f
                    var crossedThresholdHaptic = false
                    var releasedNormally = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) {
                                releasedNormally = false
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                releasedNormally = false
                                break
                            }

                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (!change.pressed) {
                                change.consume()
                                releasedNormally = true
                                break
                            }

                            val rawDx = change.position.x - lockOriginX
                            lastRawDx = rawDx
                            change.consume()

                            val pageState = currentPagination
                            val canSwipeDir = (rawDx < 0f && pageState.hasNext) ||
                                (rawDx > 0f && pageState.hasPrev)

                            val damped = if (canSwipeDir) {
                                val absDx = abs(rawDx)
                                val effective = if (absDx <= triggerDistancePx) {
                                    absDx
                                } else {
                                    triggerDistancePx + (absDx - triggerDistancePx) * 0.35f
                                }
                                sign(rawDx) * effective.coerceAtMost(maxVisualDragPx)
                            } else {
                                sign(rawDx) * (abs(rawDx) * 0.32f).coerceAtMost(boundaryMaxDragPx)
                            }

                            if (canSwipeDir && abs(rawDx) >= triggerDistancePx && !crossedThresholdHaptic) {
                                crossedThresholdHaptic = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (abs(rawDx) < triggerDistancePx * 0.85f) {
                                crossedThresholdHaptic = false
                            }

                            scope.launch {
                                dragOffset.snapTo(damped)
                            }
                        }

                        if (releasedNormally && currentEnabled) {
                            val velocityX = velocityTracker.calculateVelocity().x
                            val pageState = currentPagination
                            val action = SwipePageDecision.resolveAction(
                                totalDx = lastRawDx,
                                velocityPxPerSec = velocityX,
                                triggerDistancePx = triggerDistancePx,
                                quickFlickDistancePx = quickFlickDistancePx,
                                quickFlickVelocityPxPerSec = quickFlickVelocityPxPerSec,
                                hasPrev = pageState.hasPrev,
                                hasNext = pageState.hasNext,
                            )
                            when (action) {
                                SwipePageAction.NEXT_PAGE -> currentOnNext()
                                SwipePageAction.PREV_PAGE -> currentOnPrev()
                                SwipePageAction.NONE -> Unit
                            }
                        }
                    } finally {
                        scope.launch {
                            dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    }
                }
            },
    ) {
        val currentOffset = dragOffset.value

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = currentOffset * 0.22f
                },
            content = content,
        )

        if (abs(currentOffset) > showIndicatorThresholdPx) {
            val swipingToNext = currentOffset < 0f
            val canTurn = if (swipingToNext) pagination.hasNext else pagination.hasPrev
            val progress = (abs(currentOffset) / triggerDistancePx).coerceIn(0f, 1f)
            val isReady = canTurn && abs(currentOffset) >= triggerDistancePx

            val containerColor = when {
                isReady -> vozColors.headerBg
                canTurn -> vozColors.headerBg.copy(alpha = 0.78f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
            }
            val contentColor = if (canTurn) {
                vozColors.onHeader
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            val label = when {
                swipingToNext && pagination.hasNext -> "Trang ${pagination.currentPage + 1}"
                swipingToNext -> "Trang cuối"
                pagination.hasPrev -> "Trang ${pagination.currentPage - 1}"
                else -> "Trang đầu"
            }

            Surface(
                color = containerColor,
                contentColor = contentColor,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = if (isReady) 6.dp else 2.dp,
                modifier = Modifier
                    .align(if (swipingToNext) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 14.dp)
                    .graphicsLayer {
                        alpha = (0.35f + progress * 0.65f).coerceIn(0f, 1f)
                        scaleX = 0.9f + progress * 0.1f
                        scaleY = 0.9f + progress * 0.1f
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!swipingToNext) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isReady) FontWeight.Bold else FontWeight.Medium,
                    )
                    if (swipingToNext) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
