package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsDuration
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.delay

/**
 * ناوبریِ پایینِ صفحه — جایگزینِ کشوی کناری برای کارِ تک‌دستی.
 *
 * چرا پایین: دکمهٔ همبرگری در بالای صفحه بود و روی گوشی‌های بلند با یک دست
 * عملاً دور از دسترس؛ ضمن اینکه هر جابه‌جایی سه حرکت می‌خواست
 * (رسیدن به بالا → باز کردن کشو → انتخاب). حالا یک تپ در ناحیهٔ شست کافی است.
 *
 * سه بخشِ پرکاربرد مستقیم اینجا هستند و بقیه در شیتِ «بیشتر»:
 * ایندکس‌ها عمداً با شاخه‌های `when(selectedTab)` در MainActivity یکی است
 * (۰ داشبورد، ۱ کاربران، ۲ آمار، ۳ گروه‌ها، ۴ تمپلت‌ها، ۵ مدیریتِ پنل) و با `TAB_COUNT`
 * به پیجر می‌رود و اسکرولِ خودکار مستقیم با همان ایندکسِ تب جلو می‌رود.
 */
const val TAB_DASHBOARD = 0
const val TAB_USERS = 1
const val TAB_STATISTICS = 2
const val TAB_GROUPS = 3
const val TAB_TEMPLATES = 4
const val TAB_PANEL = 5

/** بخش‌های روی کپسول، به همان ترتیبِ صفحه‌های Pager. */
private val NAV_ITEMS = listOf(
    TAB_DASHBOARD to AppIcon.Gauge,
    TAB_USERS to AppIcon.Users,
    TAB_STATISTICS to AppIcon.Timer,
    TAB_GROUPS to AppIcon.Folder,
    TAB_TEMPLATES to AppIcon.Template,
    TAB_PANEL to AppIcon.Storage
)

/** تعداد کل تب‌ها — `pageCount` پیجر در MainActivity از همین‌جا می‌خواند. */
val TAB_COUNT = NAV_ITEMS.size

/** Chip icon size; also feeds the expanded-width prediction below. */
private val NavChipIconSize = 18.dp

/** Cap on the active label's width (long labels ellipsize past it). */
private val NavLabelMaxWidth = 120.dp

/** Hide the floating nav only after this much accumulated upward scroll. */
internal val FloatingNavHideDistance = 56.dp

/** Show it again after this much accumulated downward scroll (or at the top). */
internal val FloatingNavShowDistance = 24.dp

/**
 * Pill indicator in the app's own default colour: the solid accent the
 * user chose, same in both themes, tracking the pager fraction 1:1.
 * Content is white, except on very light accents (gold, custom light
 * colours) where the theme's warm dark content keeps it readable —
 * exactly the [com.mrm.pgmanager.ui.theme.ThemeState.onPrimary] rule.
 */
internal fun navPillColor(accent: Color): Color = accent

/** Icon/label colour on the accent pill. */
internal fun navPillContentColor(accent: Color): Color {
    val bg = accent.toArgb()
    return if (WcagContrast.ratio(0xFFFFFFFF.toInt(), bg) >= 3.0) Color.White
    else Color(WcagContrast.contentOnAccent(bg, DsAccent.OnAccentInk.toArgb()))
}

/** How active a chip is for a fractional page position: 1 on its tab, 0 a page away. */
internal fun navChipActivation(pageFraction: Float, tab: Int): Float =
    (1f - abs(pageFraction - tab)).coerceIn(0f, 1f)

/** Linear interpolation between two indicator positions (px). */
internal fun floatingNavLerp(from: Float, to: Float, fraction: Float): Float =
    from + (to - from) * fraction.coerceIn(0f, 1f)

/**
 * Indicator x/width for a fractional page position, from measured chip
 * offsets/widths keyed by tab index. Returns null when neither
 * neighbouring chip is measured. Offsets must be PHYSICAL px measured
 * against the capsule (see the chip geometry map in [MrmFloatingNav]):
 * LazyListItemInfo.offset is logical — in RTL it is measured from the
 * right (start) edge, so drawing it as a physical x mirrors the pill
 * onto the wrong chip.
 */
internal fun floatingNavIndicator(
    pageFraction: Float,
    offsetsPx: Map<Int, Float>,
    widthsPx: Map<Int, Float>
): Pair<Float, Float>? {
    if (offsetsPx.isEmpty()) return null
    val clamped = pageFraction.coerceIn(
        offsetsPx.keys.min().toFloat(), offsetsPx.keys.max().toFloat()
    )
    val lower = kotlin.math.floor(clamped).toInt()
    val upper = kotlin.math.ceil(clamped).toInt()
    val lowerOffset = offsetsPx[lower] ?: offsetsPx[upper] ?: return null
    val upperOffset = offsetsPx[upper] ?: lowerOffset
    val lowerWidth = widthsPx[lower] ?: widthsPx[upper] ?: return null
    val upperWidth = widthsPx[upper] ?: lowerWidth
    val f = clamped - lower
    return floatingNavLerp(lowerOffset, upperOffset, f) to
        floatingNavLerp(lowerWidth, upperWidth, f)
}

/**
 * Logical scroll delta (px, positive towards the list end) that brings
 * a chip fully inside the capsule viewport once its label expansion
 * settles; 0 when it already fits. [itemOffsetPx]/[itemSizePx] are the
 * chip's current PHYSICAL bounds measured against the capsule (never
 * LazyListItemInfo.offset, which is logical and mirrors in RTL);
 * [growthPx] is how much wider the chip
 * will still get as its label expands towards the end edge, and
 * [shiftTowardStartPx] how much a shrinking chip before it pulls it
 * towards the start edge. RTL mirrors both: the start edge is the
 * physical right, growth extends the physical left, and a positive
 * delta moves content physically right instead of left.
 *
 * This exists because checking the pre-expansion icon width saw the
 * last chip "fully visible" and never scrolled, leaving the expanded
 * «Manage panel» label clipped by the capsule edge.
 */
internal fun navChipRevealDeltaPx(
    itemOffsetPx: Float,
    itemSizePx: Float,
    growthPx: Float,
    shiftTowardStartPx: Float,
    viewportStartPx: Float,
    viewportEndPx: Float,
    isRtl: Boolean,
    edgeMarginPx: Float
): Float {
    val finalSizePx = itemSizePx + growthPx.coerceAtLeast(0f)
    val shiftPx = shiftTowardStartPx.coerceAtLeast(0f)
    val finalLeftPx: Float
    val finalRightPx: Float
    if (isRtl) {
        finalRightPx = itemOffsetPx + itemSizePx + shiftPx
        finalLeftPx = finalRightPx - finalSizePx
    } else {
        finalLeftPx = itemOffsetPx - shiftPx
        finalRightPx = finalLeftPx + finalSizePx
    }
    val minLeftPx = viewportStartPx + edgeMarginPx
    val maxRightPx = viewportEndPx - edgeMarginPx
    // Physical displacement that un-clips the chip. The start edge
    // wins when the chip is wider than the viewport (cannot happen
    // with the label cap, but keeps the result deterministic).
    val startClipped = if (isRtl) finalRightPx > maxRightPx else finalLeftPx < minLeftPx
    val displacementPx = when {
        startClipped && isRtl -> maxRightPx - finalRightPx
        startClipped -> minLeftPx - finalLeftPx
        finalLeftPx < minLeftPx -> minLeftPx - finalLeftPx
        finalRightPx > maxRightPx -> maxRightPx - finalRightPx
        else -> 0f
    }
    return if (isRtl) displacementPx else -displacementPx
}

/**
 * Accumulated-distance hysteresis for the floating nav.
 *
 * The old rule reacted to a single scroll event larger than 6px, so the
 * smallest touch hid the capsule. Here scroll travel accumulates in one
 * direction and resets on reversal: small touches and finger jitter never
 * reach [hideThresholdPx], a sustained scroll hides, and a shorter reverse
 * travel brings the capsule back. Only distance the content actually
 * consumed is fed in, so dragging non-scrollable content changes nothing.
 */
internal class FloatingNavScrollTracker(
    private val hideThresholdPx: Float,
    private val showThresholdPx: Float
) {
    var visible: Boolean = true
        private set

    // Signed travel: positive towards hiding, negative towards showing.
    private var accumulatedPx: Float = 0f

    /**
     * Feed one consumed scroll delta (negative = content scrolled up).
     * [atTop] forces the capsule visible immediately.
     * Returns the visibility after this delta.
     */
    fun onScroll(deltaYPx: Float, atTop: Boolean = false): Boolean {
        if (atTop) {
            forceShow()
            return visible
        }
        if (deltaYPx == 0f) return visible
        val travelPx = -deltaYPx
        accumulatedPx = if ((accumulatedPx > 0f) != (travelPx > 0f)) {
            // Direction reversal: forget the old travel, start from this delta.
            travelPx
        } else {
            accumulatedPx + travelPx
        }
        if (visible && accumulatedPx >= hideThresholdPx) {
            visible = false
            accumulatedPx = 0f
        } else if (!visible && accumulatedPx <= -showThresholdPx) {
            visible = true
            accumulatedPx = 0f
        }
        // Never pre-load more than one threshold of travel.
        accumulatedPx = accumulatedPx.coerceIn(-showThresholdPx, hideThresholdPx)
        return visible
    }

    fun forceShow() {
        visible = true
        accumulatedPx = 0f
    }
}

@Composable
private fun navLabel(tab: Int): String = when (tab) {
    TAB_DASHBOARD -> stringResource(R.string.dashboard)
    TAB_USERS -> stringResource(R.string.users)
    TAB_STATISTICS -> stringResource(R.string.statistics)
    TAB_GROUPS -> stringResource(R.string.groups_title)
    TAB_PANEL -> stringResource(R.string.acct_open_panel)
    else -> stringResource(R.string.templates_title)
}

/**
 * نوارِ ناوبریِ **شناور** — یک کپسول که روی محتوا می‌نشیند.
 *
 * همهٔ بخش‌ها اینجا هستند و چون در عرضِ گوشی جا نمی‌شوند، کپسول **اسکرولِ
 * افقی** دارد؛ عمداً اندازهٔ چیپ‌ها کوچک نشده تا با شست به‌راحتی زده شوند.
 * با عوض‌شدن بخش، لیست خودکار روی بخشِ فعال اسکرول می‌کند تا همیشه دیده شود.
 *
 * @param visible وقتی false شود، کپسول با محو‌شدن و سُر خوردن به پایین می‌رود.
 *   MainActivity این را از اسکرولِ صفحه‌ها می‌گیرد (nested scroll) با
 *   هیسترزیسِ فاصله‌ای ([FloatingNavScrollTracker]): لمس‌های کوچک پنهانش
 *   نمی‌کنند، اسکرولِ پیوسته پنهان و اسکرولِ برگشتیِ کوتاه ظاهرش می‌کند.
 */
@Composable
fun MrmFloatingNav(
    selectedTab: Int,
    visible: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // Fractional pager position as a provider (currentPage +
    // offsetFraction): read only in the draw phase, so a swipe never
    // recomposes the chips. The pill tracks it 1:1, no lag.
    pageFraction: () -> Float = { selectedTab.toFloat() },
    // Test seam: reports the pill's physical x/width inside the capsule
    // from the layout callbacks below, so a Compose test can assert the
    // pill sits on the active chip in RTL (the pill itself is draw-only,
    // no semantics). Layout, not draw: Robolectric settles composition
    // and layout without guaranteeing a draw pass, so a seam inside
    // drawBehind never fires there.
    onPillGeometry: ((Float, Float) -> Unit)? = null
) {
    val theme = LocalThemeState.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Labels in NAV_ITEMS order, measured once per locale/density so
    // the reveal scroll can predict each chip's expanded width before
    // its label animation runs (same size/weight/cap as NavChipContent).
    val labels = ArrayList<String>(NAV_ITEMS.size)
    for ((tab, _) in NAV_ITEMS) labels += navLabel(tab)
    val textMeasurer = rememberTextMeasurer()
    val labelWidthsPx = remember(labels, density) {
        val capPx = with(density) { NavLabelMaxWidth.toPx() }
        labels.map { label ->
            textMeasurer.measure(
                text = label,
                style = TextStyle(fontSize = DsFont.Body, fontWeight = FontWeight.Bold),
                maxLines = 1
            ).size.width.toFloat().coerceAtMost(capPx)
        }
    }
    // Chip widths from NavChip's padding: expanded = start padding +
    // icon + row spacing + label + end padding; icon-only is clamped
    // by the 48dp minimum touch target.
    val expandedChipWidthPx = { labelWidthPx: Float ->
        with(density) {
            (DsSpacing.Screen + NavChipIconSize + DsSpacing.Sm + DsSpacing.Lg).toPx()
        } + labelWidthPx
    }
    val iconChipWidthPx = with(density) {
        maxOf(48.dp, DsSpacing.Screen + NavChipIconSize + DsSpacing.Screen).toPx()
    }
    val previousTab = remember { mutableStateOf(selectedTab) }
    // Physical chip bounds (x, width) inside the capsule, measured with
    // onGloballyPositioned. LazyListItemInfo.offset is logical (from the
    // start edge), so in RTL it mirrors the pill onto the wrong chip;
    // measured coordinates are physical in both directions. The map is
    // snapshot state read only in the pill's draw phase, so geometry
    // updates redraw the pill layer and recompose nothing.
    val chipGeometry = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val capsuleCoords = remember { object { var coords: LayoutCoordinates? = null } }
    // Raw chip coordinates, kept so geometry can be (re)derived from
    // whichever callback fires last: a chip measured before the capsule
    // has coordinates would otherwise never enter chipGeometry until
    // some unrelated relayout.
    val chipCoords = remember { mutableMapOf<Int, LayoutCoordinates>() }
    // Last pill geometry, kept when the active chip scrolls out of the
    // capsule's visible window mid-gesture.
    val lastGeometry = remember { floatArrayOf(0f, 0f) }

    fun reportPillGeometry() {
        val report = onPillGeometry ?: return
        if (chipGeometry.isEmpty()) return
        val clamped = pageFraction().coerceIn(
            chipGeometry.keys.min().toFloat(),
            chipGeometry.keys.max().toFloat()
        )
        val lowerIndex = kotlin.math.floor(clamped).toInt()
        val upperIndex = kotlin.math.ceil(clamped).toInt()
        val lo = chipGeometry[lowerIndex] ?: chipGeometry[upperIndex]
        val hi = chipGeometry[upperIndex] ?: lo
        if (lo == null || hi == null) return
        val f = clamped - lowerIndex
        val x = floatingNavLerp(lo.first, hi.first, f)
        val width = floatingNavLerp(lo.second, hi.second, f)
        if (width <= 0f) return
        lastGeometry[0] = x
        lastGeometry[1] = width
        report(x, width)
    }

    fun refreshChipGeometry() {
        val capsule = capsuleCoords.coords ?: return
        if (!capsule.isAttached) return
        for ((tab, coords) in chipCoords) {
            if (!coords.isAttached) continue
            val x = capsule.localPositionOf(coords, Offset.Zero).x
            val measured = x to coords.size.width.toFloat()
            if (chipGeometry[tab] != measured) chipGeometry[tab] = measured
        }
        reportPillGeometry()
    }
    LaunchedEffect(selectedTab) {
        // بخشِ فعال را کامل در دید بیاور — فقط اگر بعد از بازشدنِ برچسبش
        // کامل دیده نمی‌شود؛ اسکرولِ بی‌دلیلِ کپسول هم‌زمان با پیجر،
        // حرکتِ نشانگر را کند و ناهموار می‌کرد.
        val index = selectedTab.coerceIn(0, TAB_COUNT - 1)
        val previous = previousTab.value
        previousTab.value = selectedTab
        val edgeMarginPx = with(density) { DsSpacing.Sm.toPx() }

        suspend fun reveal(settled: Boolean) {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == index }
            // Physical bounds measured against the capsule; the lazy
            // item's own offset is logical and mirrors in RTL.
            val geometry = chipGeometry[index]
            val capsuleWidthPx = capsuleCoords.coords?.size?.width?.toFloat() ?: 0f
            if (item == null || geometry == null || capsuleWidthPx <= 0f) {
                if (item != null) {
                    // Visible but not measured yet (first frame): the
                    // corrective pass below re-checks with real bounds.
                    return
                }
                // Chip completely off-screen (or capsule not laid out
                // yet): bring its start edge in; the expanded width
                // always fits the capsule, so the label end follows.
                if (MotionPrefs.reduceMotion) {
                    listState.scrollToItem(index, scrollOffset = -80)
                } else {
                    listState.animateScrollToItem(index, scrollOffset = -80)
                }
                return
            }
            // Before the label animation settles, predict the final
            // bounds: this chip grows by its label, and the previous
            // chip shrinking before it pulls it towards the start.
            // On first composition previous == selectedTab and the
            // chip is already expanded, so no growth is predicted.
            val growthPx = if (settled || previous == selectedTab) 0f else
                (expandedChipWidthPx(labelWidthsPx[index]) - geometry.second)
                    .coerceAtLeast(0f)
            val shiftPx = if (settled || previous !in 0 until index) 0f else
                (expandedChipWidthPx(labelWidthsPx[previous]) - iconChipWidthPx)
                    .coerceAtLeast(0f)
            val deltaPx = navChipRevealDeltaPx(
                itemOffsetPx = geometry.first,
                itemSizePx = geometry.second,
                growthPx = growthPx,
                shiftTowardStartPx = shiftPx,
                viewportStartPx = 0f,
                viewportEndPx = capsuleWidthPx,
                isRtl = isRtl,
                edgeMarginPx = edgeMarginPx
            )
            if (deltaPx == 0f) return
            if (MotionPrefs.reduceMotion) listState.scrollBy(deltaPx)
            // Same duration as the label expansion, so the capsule
            // tracks the growing chip instead of catching up after it.
            else listState.animateScrollBy(deltaPx, DsAnim.fast())
        }

        reveal(settled = false)
        // Corrective pass once expansion/shrink finish: the prediction
        // can be off (text measurement, LazyList anchor behaviour when
        // the shrinking chip sits before the first visible item, rapid
        // re-taps), so verify against real layout and scroll any
        // remainder. This guarantees the settled chip is fully inside
        // the capsule even if the first pass under-scrolled.
        delay(MotionPrefs.ms(DsDuration.Fast) + 60L)
        if (listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
            reveal(settled = true)
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        // ورود: از پایین سُر می‌خورد و نرم می‌ایستد. خروج: کوتاه‌تر و تندشونده،
        // چون منتظرِ رفتنِ نوار ماندن آزاردهنده است.
        enter = androidx.compose.animation.fadeIn(DsAnim.enter()) +
            androidx.compose.animation.slideInVertically(DsAnim.enter()) { it / 2 },
        exit = androidx.compose.animation.fadeOut(DsAnim.exit()) +
            androidx.compose.animation.slideOutVertically(DsAnim.exit()) { it / 2 }
    ) {
        // Solid capsule; the accent pill is drawn behind the
        // chips on its own layer (below).
        val accent = theme.primaryFill
        val pillColor = remember(accent) { navPillColor(accent) }
        val pillContentColor = remember(accent) { navPillContentColor(accent) }
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Mid)
                .onGloballyPositioned {
                    capsuleCoords.coords = it
                    refreshChipGeometry()
                }
                .testTag("nav_capsule")
                .shadow(4.dp, DsRadius.Full, clip = false)
                .clip(DsRadius.Full)
                .background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full)
        ) {
            // Pill on its own offscreen layer behind the chips: during a
            // swipe only this layer re-records (one shadow + one round
            // rect), the capsule and chips stay cached. Reading the
            // pager fraction here invalidates nothing else.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawBehind {
                        val fraction = pageFraction()
                        if (chipGeometry.isNotEmpty()) {
                            val clamped = fraction.coerceIn(
                                chipGeometry.keys.min().toFloat(),
                                chipGeometry.keys.max().toFloat()
                            )
                            val lowerIndex = kotlin.math.floor(clamped).toInt()
                            val upperIndex = kotlin.math.ceil(clamped).toInt()
                            val lo = chipGeometry[lowerIndex] ?: chipGeometry[upperIndex]
                            val hi = chipGeometry[upperIndex] ?: lo
                            if (lo != null && hi != null) {
                                val f = clamped - lowerIndex
                                lastGeometry[0] = floatingNavLerp(lo.first, hi.first, f)
                                lastGeometry[1] = floatingNavLerp(lo.second, hi.second, f)
                            }
                        }
                        val baseX = lastGeometry[0]
                        val baseWidth = lastGeometry[1]
                        val height = size.height - DsSpacing.Sm.toPx() * 2f
                        if (baseWidth <= 0f || height <= 0f) return@drawBehind
                        val top = (size.height - height) / 2f
                        val grow = 1.0.dp.toPx()
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.10f),
                            topLeft = Offset(baseX - grow, top - grow + 1.5.dp.toPx()),
                            size = Size(baseWidth + grow * 2f, height + grow * 2f),
                            cornerRadius = CornerRadius(
                                (height + grow * 2f) / 2f, (height + grow * 2f) / 2f
                            )
                        )
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(baseX, top),
                            size = Size(baseWidth, height),
                            cornerRadius = CornerRadius(height / 2f, height / 2f)
                        )
                    }
            )
            androidx.compose.foundation.lazy.LazyRow(
                state = listState,
                modifier = Modifier.selectableGroup(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(DsSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(NAV_ITEMS.size) { index ->
                    val (tab, icon) = NAV_ITEMS[index]
                    NavChip(
                        icon = icon,
                        label = labels[index],
                        selected = selectedTab == tab,
                        tab = tab,
                        pageFraction = pageFraction,
                        pillContentColor = pillContentColor,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                chipCoords[tab] = coords
                                refreshChipGeometry()
                            }
                            .testTag("nav_chip_$tab")
                    ) { onSelect(tab) }
                }
            }
        }
    }
}

/**
 * یک چیپِ داخلِ کپسول — تصمیمِ فاز ۸.۲.
 *
 * **فقط بخشِ فعال برچسب دارد؛ بقیه آیکون‌محورند.** دلیلش سنجش است، نه سلیقه:
 * پنج چیپِ برچسب‌دار ≈۶۲۰dp پهنا می‌خواهند در حالی که عرضِ گوشی ۳۶۰–۴۱۱dp است؛
 * یعنی «گروه‌ها» و «تمپلیت‌ها» همیشه بیرونِ کادر می‌ماندند و کاربر وجودشان را
 * نمی‌دید (اسکرولِ خودکار فقط بعد از انتخابِ همان تب کار می‌کند — دورِ باطل).
 * با آیکون‌محور شدن، همهٔ بخش‌ها در ≈۳۳۰–۳۸۰dp جا می‌شوند.
 *
 * چه چیزی از دست نمی‌رود: برچسبِ بخشِ فعال (تنها چیزی که کاربر در نگاهِ معمول
 * لازم دارد) با انیمیشنِ باز/بسته شدن می‌ماند، و `contentDescription` روی چیپِ
 * غیرفعال صدا زده می‌شود تا TalkBack همچنان نامِ بخش را بخواند.
 */
@Composable
private fun NavChip(
    icon: AppIcon,
    label: String,
    selected: Boolean,
    tab: Int,
    pageFraction: () -> Float,
    pillContentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val mutedColor = theme.mutedColor
    // Tint crossfade without an offscreen layer per chip: the content
    // is drawn muted underneath and again in the pill content colour on
    // top, with the top copy's layer alpha following the pager
    // fraction. Alpha is a render-node property read in the layer
    // block, so a swipe changes two alphas and redraws nothing. The
    // old saveLayer + SrcIn recolour forced six offscreen layers and a
    // full capsule redraw every frame — that was the low FPS.
    Box(
        modifier
            // ۴۶dp ارتفاع + padding کپسول ⇒ هدفِ لمس بالای ۴۸dpِ توصیه‌شده.
            // «حداقل» است نه «ثابت»: با fontScale = ۲ برچسبِ تب نباید بُرده شود
            // (فاز ۷.۴ — همان علتی که در QA دستی به‌عنوان ریسک ثبت شده بود).
            // ۴۸dpِ کفِ لمس (فاز ۷ + ۸): چیپِ آیکون‌محور هم به‌تنهایی لمس‌پذیر می‌ماند.
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(DsRadius.Full)
            // وقتی برچسب دیده می‌شود، خودِ متن نامِ بخش را می‌خواند؛ فقط در حالتِ
            // آیکون‌محور به contentDescription نیاز داریم (وگرنه TalkBack دوبار می‌خواند).
            .semantics { if (!selected) contentDescription = label }
            .pressScale(0.94f)
            .selectable(selected = selected, role = Role.Tab, onClick = { com.mrm.pgmanager.utils.Haptics.tick(context); onClick() })
            .padding(
                start = DsSpacing.Screen,
                end = if (selected) DsSpacing.Lg else DsSpacing.Screen
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        NavChipContent(icon, label, selected, mutedColor)
        NavChipContent(
            icon, label, selected, pillContentColor,
            Modifier
                .clearAndSetSemantics { }
                .graphicsLayer {
                    alpha = navChipActivation(pageFraction(), tab)
                }
        )
    }
}

@Composable
private fun NavChipContent(
    icon: AppIcon,
    label: String,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(icon, tint = tint, size = NavChipIconSize)
        // برچسب فقط برای بخشِ فعال — با باز/بسته شدنِ افقی تا پهنای کپسول نپرد.
        androidx.compose.animation.AnimatedVisibility(
            visible = selected,
            enter = androidx.compose.animation.fadeIn(DsAnim.fast()) +
                androidx.compose.animation.expandHorizontally(DsAnim.fast()),
            exit = androidx.compose.animation.fadeOut(DsAnim.fast()) +
                androidx.compose.animation.shrinkHorizontally(DsAnim.fast())
        ) {
            Text(
                label,
                // سقفِ پهنای برچسبِ تبِ فعال: بدون آن، برچسبِ بلند
                // («مدیریت پنل») روی صفحه‌های باریک کپسول را آن‌قدر پهن
                // می‌کند که تب‌های کناری کامل از کادر بیرون می‌مانند؛
                // با سقف، برچسب سه‌نقطه می‌شود و چیدمان جمع‌وجور می‌ماند.
                modifier = Modifier.widthIn(max = NavLabelMaxWidth),
                fontSize = DsFont.Body,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
