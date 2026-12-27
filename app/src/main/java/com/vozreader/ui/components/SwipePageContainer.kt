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

    const val HORIZONTAL_LOCK_RATIO = 1.3f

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
 * Preserves Android system edge-back gestures (24dp edge exclusion), vertical LazyColumn scrolling,
 * PullToRefresh, and horizontally scrollable children (such as CodeBlock) by checking consumption
 * on the Main pointer pass.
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
    val triggerDistancePx = with(density) { 76.dp.toPx() }
    val quickFlickDistancePx = with(density) { 42.dp.toPx() }
    val quickFlickVelocityPxPerSec = with(density) { 620.dp.toPx() }
    val maxVisualDragPx = with(density) { 112.dp.toPx() }
    val boundaryMaxDragPx = with(density) { 44.dp.toPx() }
    val showIndicatorThresholdPx = with(density) { 14.dp.toPx() }

    val dragOffset = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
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
                    val startTimeMs = down.uptimeMillis
                    var lockedHorizontal = false
                    var lastRawDx = 0f
                    var lastTimeMs = startTimeMs
                    var crossedThresholdHaptic = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                        if (!change.pressed) {
                            if (lockedHorizontal) {
                                val elapsedSec = ((change.uptimeMillis - startTimeMs).coerceAtLeast(1L)) / 1000f
                                val velocity = lastRawDx / elapsedSec
                                val pageState = currentPagination
                                val action = SwipePageDecision.resolveAction(
                                    totalDx = lastRawDx,
                                    velocityPxPerSec = velocity,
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
                            break
                        }

                        // Respect children that already consumed the gesture (e.g. vertical scroll or horizontal code blocks).
                        if (!lockedHorizontal && change.isConsumed) {
                            break
                        }

                        val totalDx = change.position.x - startPos.x
                        val totalDy = change.position.y - startPos.y

                        if (!lockedHorizontal) {
                            if (SwipePageDecision.shouldAbortForVertical(totalDx, totalDy, touchSlop)) {
                                break
                            }
                            if (SwipePageDecision.shouldLockHorizontal(totalDx, totalDy, touchSlop)) {
                                lockedHorizontal = true
                            }
                        }

                        if (lockedHorizontal) {
                            change.consume()
                            lastRawDx = totalDx
                            lastTimeMs = change.uptimeMillis

                            val pageState = currentPagination
                            val canSwipeDir = (totalDx < 0f && pageState.hasNext) ||
                                (totalDx > 0f && pageState.hasPrev)

                            val damped = if (canSwipeDir) {
                                val absDx = abs(totalDx)
                                val effective = if (absDx <= triggerDistancePx) {
                                    absDx
                                } else {
                                    triggerDistancePx + (absDx - triggerDistancePx) * 0.35f
                                }
                                sign(totalDx) * effective.coerceAtMost(maxVisualDragPx)
                            } else {
                                sign(totalDx) * (abs(totalDx) * 0.32f).coerceAtMost(boundaryMaxDragPx)
                            }

                            if (canSwipeDir && abs(totalDx) >= triggerDistancePx && !crossedThresholdHaptic) {
                                crossedThresholdHaptic = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (abs(totalDx) < triggerDistancePx * 0.85f) {
                                crossedThresholdHaptic = false
                            }

                            scope.launch {
                                dragOffset.snapTo(damped)
                            }
                        }
                    }

                    // Ensure we always settle back if gesture was cancelled unexpectedly.
                    if (lockedHorizontal && dragOffset.value != 0f && lastTimeMs >= startTimeMs) {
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

        // Content shifts subtly with the finger for tactile page-turn feedback.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = currentOffset * 0.18f
                },
            content = content,
        )

        // Floating edge pill indicator during horizontal swipe.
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
