package com.mrm.pgmanager.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Animated colour for selection states (chip/segment/tab content and
 * surfaces). The app had no colour animation at all: every selected
 * state snapped in one frame while the pill (below) travelled, so the
 * label changed colour before the surface arrived under it. Quick
 * (120ms) keeps the crossfade inside the pill's travel; under
 * reduce-motion [DsAnim.quick] is a zero-duration tween, i.e. instant.
 * Endpoints are the same AA-checked colours as before — only the
 * transient blend between them is new.
 */
@Composable
fun dsAnimateColor(target: Color, label: String): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = DsAnim.quick(),
        label = label
    )
    return animated
}

/**
 * Pill rect for a fractional selection, interpolated between the
 * measured rects of the neighbouring items. Rects are PHYSICAL px
 * measured against the container (see [SlidingPillState]): a logical
 * offset is measured from the start edge, so in RTL drawing it as a
 * physical x would mirror the pill onto the wrong item — the exact
 * bug the floating nav's geometry map exists to avoid. Returns null
 * when neither neighbour is measured yet (first frame), so the pill
 * simply appears once layout lands instead of flashing at 0,0.
 */
internal fun slidingPillRect(fraction: Float, rects: Map<Int, Rect>): Rect? {
    if (rects.isEmpty()) return null
    val clamped = fraction.coerceIn(
        rects.keys.min().toFloat(),
        rects.keys.max().toFloat()
    )
    val lower = kotlin.math.floor(clamped).toInt()
    val upper = kotlin.math.ceil(clamped).toInt()
    val lo = rects[lower] ?: rects[upper] ?: return null
    val hi = rects[upper] ?: lo
    val f = clamped - lower
    fun lerp(a: Float, b: Float) = a + (b - a) * f
    return Rect(
        left = lerp(lo.left, hi.left),
        top = lerp(lo.top, hi.top),
        right = lerp(lo.right, hi.right),
        bottom = lerp(lo.bottom, hi.bottom)
    )
}

/**
 * Sliding selection pill for tab bars, segmented controls and the
 * view-mode selector: one accent surface that travels between items
 * instead of each item painting its own selected background in the
 * frame the selection changes.
 *
 * Geometry is measured, never derived from index arithmetic: items
 * report their physical bounds against the container via
 * [itemModifier], so variable label widths, wrapped rows, horizontal
 * scrolling (the callbacks refire as scroll moves items) and RTL all
 * land the pill on the real item. The fraction and the geometry map
 * are read only in the container's draw phase, so travel — tap
 * animation or pager swipe — recomposes nothing.
 */
class SlidingPillState internal constructor() {
    // Snapshot state read only in draw: geometry updates redraw the
    // pill layer and recompose nothing (same pattern as the nav).
    private val rects = mutableStateMapOf<Int, Rect>()
    private var containerCoords: LayoutCoordinates? = null
    private val itemCoords = mutableMapOf<Int, LayoutCoordinates>()

    private fun refresh() {
        val container = containerCoords ?: return
        if (!container.isAttached) return
        for ((index, coords) in itemCoords) {
            if (!coords.isAttached) continue
            val topLeft = container.localPositionOf(coords, Offset.Zero)
            val rect = Rect(topLeft, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
            if (rects[index] != rect) rects[index] = rect
        }
    }

    /**
     * Container side: records the container's coordinates and draws
     * the pill behind the items. Place it in the modifier chain after
     * the container's background/border (so the pill paints over the
     * track) and before scroll/padding (the measured item rects
     * already include those offsets, and an outer clip keeps a pill
     * whose item is scrolled out of view inside the track).
     *
     * [fraction] is the fractional selection: the animated index for
     * tap-driven controls, or the pager's currentPage + offset for
     * pager-backed tabs, so mid-swipe the pill tracks the content
     * 1:1 instead of detaching until the page settles.
     */
    fun containerModifier(
        color: Color,
        edgeColor: Color,
        cornerRadius: Dp,
        fraction: () -> Float
    ): Modifier = Modifier
        .onGloballyPositioned { coords ->
            containerCoords = coords
            refresh()
        }
        .drawBehind {
            val rect = slidingPillRect(fraction(), rects) ?: return@drawBehind
            if (rect.width <= 0f || rect.height <= 0f) return@drawBehind
            val radius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
            drawRoundRect(
                color = color,
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = radius
            )
            // The 1dp edge the old per-item primarySurface border drew,
            // inset by half its width so it stays inside the pill rect
            // exactly like Modifier.border did.
            val edge = 1.dp.toPx()
            drawRoundRect(
                color = edgeColor,
                topLeft = Offset(rect.left + edge / 2f, rect.top + edge / 2f),
                size = Size(
                    (rect.width - edge).coerceAtLeast(0f),
                    (rect.height - edge).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(
                    (cornerRadius.toPx() - edge / 2f).coerceAtLeast(0f),
                    (cornerRadius.toPx() - edge / 2f).coerceAtLeast(0f)
                ),
                style = Stroke(width = edge)
            )
        }

    /** Item side: reports this item's visual bounds (the pill rect). */
    fun itemModifier(index: Int): Modifier = Modifier.onGloballyPositioned { coords ->
        itemCoords[index] = coords
        refresh()
    }
}

/**
 * Remembers a [SlidingPillState] plus the fraction provider to hand
 * its container. Without [pagerFraction] the fraction animates
 * between indices on the system fast spec (zero duration under
 * reduce-motion, so the pill snaps). With [pagerFraction] the pill
 * follows the pager exactly — tap travel is then the pager's own
 * animateScrollToPage, and a swipe drags the pill with the content.
 * The animated value is read through the provider in the draw phase
 * only; reading it here would recompose the control every frame.
 */
@Composable
fun rememberSlidingPill(
    selectedIndex: Int,
    itemCount: Int,
    pagerFraction: (() -> Float)? = null
): Pair<SlidingPillState, () -> Float> {
    val state = remember { SlidingPillState() }
    val animated = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = DsAnim.fast(),
        label = "slidingPill"
    )
    val maxIndex = (itemCount - 1).coerceAtLeast(0).toFloat()
    val fraction: () -> Float = {
        (pagerFraction?.invoke() ?: animated.value).coerceIn(0f, maxIndex)
    }
    return state to fraction
}
