package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.theme.LocalThemeState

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

/** Hide the floating nav only after this much accumulated upward scroll. */
internal val FloatingNavHideDistance = 56.dp

/** Show it again after this much accumulated downward scroll (or at the top). */
internal val FloatingNavShowDistance = 24.dp

/**
 * Water-droplet indicator physics (pure, unit-tested).
 *
 * The droplet tracks the pager fraction 1:1 — no spring on position, the
 * old spring was the lag the user felt. Life comes from deformation:
 * horizontal stretch grows with pager velocity (tabs/sec), height squashes
 * volume-preservingly, the specular highlight slides toward the leading
 * edge, and on arrival an underdamped wobble (scale only) decays fast.
 * Reduce-motion zeroes every deformation; position still tracks.
 */
internal fun dropletStretch(velocityTabsPerSec: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 0f else (abs(velocityTabsPerSec) * 0.08f).coerceIn(0f, 0.22f)

/** Height scale for a stretch: (1+s)^-0.6, near volume-preserving. */
internal fun dropletScaleY(stretch: Float, wobble: Float, reduceMotion: Boolean): Float {
    if (reduceMotion) return 1f
    val squash = (1f + stretch.coerceAtLeast(0f)).pow(-0.6f)
    return (squash * (1f - wobble * 0.7f)).coerceIn(0.80f, 1.12f)
}

/** Width scale including the settle wobble (positive = elongated). */
internal fun dropletScaleX(stretch: Float, wobble: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 1f else (1f + stretch + wobble).coerceIn(0.86f, 1.30f)

/** Highlight centre shift as a fraction of droplet width, toward travel. */
internal fun dropletHighlightShift(velocityTabsPerSec: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 0f else (velocityTabsPerSec * 0.03f).coerceIn(-0.14f, 0.14f)

/** Wobble amplitude seeded on arrival from the stretch just before stop. */
internal fun dropletSettleInitial(peakStretch: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 0f else (peakStretch * 0.45f).coerceIn(0f, 0.10f)

/** Arrival: fraction essentially on a tab after real travel. */
internal fun dropletShouldSettle(pageFraction: Float, wasMoving: Boolean): Boolean =
    wasMoving && abs(pageFraction - round(pageFraction)) < 0.02f

/** Linear interpolation between two indicator positions (px). */
internal fun floatingNavLerp(from: Float, to: Float, fraction: Float): Float =
    from + (to - from) * fraction.coerceIn(0f, 1f)

/**
 * Indicator x/width for a fractional page position, from measured chip
 * offsets/widths keyed by tab index. During a pager swipe the fraction
 * moves continuously, so the pill slides with the page; on a tap the
 * pager's own scroll animation drives the same path. Returns null when
 * neither neighbouring chip is measured (off-screen in the capsule's
 * horizontal scroll) — the caller keeps the last position instead of
 * jumping. RTL needs no special case: offsets are physical px.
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
    // offsetFraction): read only in the draw phase and a snapshotFlow, so
    // a swipe never recomposes the chips. The droplet tracks it 1:1.
    pageFraction: () -> Float = { selectedTab.toFloat() }
) {
    val theme = LocalThemeState.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selectedTab) {
        // بخشِ فعال را وسطِ دید بیاور — فقط اگر کامل دیده نمی‌شود؛ اسکرولِ
        // بی‌دلیلِ کپسول هم‌زمان با پیجر، حرکتِ قطره را کند و ناهموار می‌کرد.
        val index = selectedTab.coerceIn(0, TAB_COUNT - 1)
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        if (item != null && item.offset >= info.viewportStartOffset &&
            item.offset + item.size <= info.viewportEndOffset
        ) return@LaunchedEffect
        if (com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion) listState.scrollToItem(index, scrollOffset = -80)
        else listState.animateScrollToItem(index, scrollOffset = -80)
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
        // Solid capsule (the frosted-glass capsule read as clutter over
        // busy content and was reverted at the user's word); the water
        // lives only in the droplet indicator drawn behind the chips.
        val reduceMotion = com.mrm.pgmanager.ui.designsystem.MotionPrefs.reduceMotion
        val velocityState = remember { mutableFloatStateOf(0f) }
        val wobble = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val currentFraction by rememberUpdatedState(pageFraction)
        LaunchedEffect(reduceMotion) {
            var lastFraction = currentFraction()
            var lastNanos = System.nanoTime()
            var velocity = 0f
            var peakStretch = 0f
            var wasMoving = false
            snapshotFlow { currentFraction() }.collectLatest { fraction ->
                val now = System.nanoTime()
                val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                val instant = (fraction - lastFraction) / dtSec
                // EMA: finger jitter must not make the droplet tremble.
                velocity = velocity * 0.25f + instant * 0.75f
                if (abs(velocity) > 0.4f) wasMoving = true
                peakStretch = maxOf(
                    dropletStretch(velocity, reduceMotion), peakStretch * 0.80f
                )
                velocityState.floatValue = velocity
                if (dropletShouldSettle(fraction, wasMoving)) {
                    wasMoving = false
                    val initial = dropletSettleInitial(peakStretch, reduceMotion)
                    peakStretch = 0f
                    velocity = 0f
                    velocityState.floatValue = 0f
                    if (initial > 0.01f) {
                        scope.launch {
                            wobble.snapTo(initial)
                            wobble.animateTo(
                                0f,
                                spring(dampingRatio = 0.70f, stiffness = 650f)
                            )
                        }
                    }
                }
                lastFraction = fraction
                lastNanos = now
            }
        }
        val accent = theme.primaryFill
        val dropletLight = lerp(accent, Color.White, 0.28f)
        val dropletDeep = lerp(accent, Color(0xFF10233F), 0.52f)
        val isDark = theme.isDark
        // Last measured geometry, kept when the active chip scrolls out
        // of the capsule's visible window mid-gesture.
        val lastGeometry = remember { floatArrayOf(0f, 0f) }
        // Reused every frame: no Path/list allocation in the draw phase.
        val dropletClipPath = remember { Path() }
        val bodyColors = remember(accent, isDark) {
            listOf(
                dropletLight.copy(alpha = if (isDark) 0.62f else 0.78f),
                accent.copy(alpha = if (isDark) 0.52f else 0.68f),
                dropletDeep.copy(alpha = if (isDark) 0.60f else 0.74f)
            )
        }
        val innerLightColors = remember {
            listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)
        }
        val refractionColors = remember(dropletDeep) {
            listOf(Color.Transparent, dropletDeep.copy(alpha = 0.32f))
        }
        val rimColors = remember(dropletLight, dropletDeep) {
            listOf(
                Color.White.copy(alpha = 0.32f),
                dropletLight.copy(alpha = 0.18f),
                dropletDeep.copy(alpha = 0.35f)
            )
        }
        val specularColors = remember {
            listOf(
                Color.White.copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.10f),
                Color.Transparent
            )
        }
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Mid)
                .shadow(4.dp, DsRadius.Full, clip = false)
                .clip(DsRadius.Full)
                .background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Full)
        ) {
            androidx.compose.foundation.lazy.LazyRow(
                state = listState,
                modifier = Modifier
                    .drawBehind {
                        // Everything per-frame lives here (draw phase):
                        // pager fraction, velocity, wobble. Chips never
                        // recompose during a swipe.
                        // Scan visible chips directly — building two maps
                        // per frame was allocation churn during swipes.
                        val fraction = pageFraction()
                        var lowerItem: androidx.compose.foundation.lazy.LazyListItemInfo? = null
                        var upperItem: androidx.compose.foundation.lazy.LazyListItemInfo? = null
                        var minIndex = Int.MAX_VALUE
                        var maxIndex = Int.MIN_VALUE
                        for (item in listState.layoutInfo.visibleItemsInfo) {
                            if (item.index < minIndex) minIndex = item.index
                            if (item.index > maxIndex) maxIndex = item.index
                        }
                        val clamped = if (minIndex == Int.MAX_VALUE) fraction else
                            fraction.coerceIn(minIndex.toFloat(), maxIndex.toFloat())
                        val lowerIndex = kotlin.math.floor(clamped).toInt()
                        val upperIndex = kotlin.math.ceil(clamped).toInt()
                        for (item in listState.layoutInfo.visibleItemsInfo) {
                            if (item.index == lowerIndex) lowerItem = item
                            if (item.index == upperIndex) upperItem = item
                        }
                        val geometry = if (lowerItem == null && upperItem == null) null else {
                            val lo = lowerItem ?: upperItem!!
                            val hi = upperItem ?: lo
                            val f = clamped - lowerIndex
                            floatingNavLerp(
                                lo.offset.toFloat(), hi.offset.toFloat(), f
                            ) to floatingNavLerp(
                                lo.size.toFloat(), hi.size.toFloat(), f
                            )
                        }
                        if (geometry != null) {
                            lastGeometry[0] = geometry.first
                            lastGeometry[1] = geometry.second
                        }
                        val baseX = lastGeometry[0]
                        val baseWidth = lastGeometry[1]
                        val chipHeightPx = size.height - DsSpacing.Sm.toPx() * 2f
                        if (baseWidth <= 0f || chipHeightPx <= 0f) return@drawBehind
                        val velocity = velocityState.floatValue
                        val stretch = dropletStretch(velocity, reduceMotion)
                        val wobbleValue = if (reduceMotion) 0f else wobble.value
                        val scaleX = dropletScaleX(stretch, wobbleValue, reduceMotion)
                        val scaleY = dropletScaleY(stretch, wobbleValue, reduceMotion)
                        val width = baseWidth * scaleX
                        val height = chipHeightPx * scaleY
                        // Leading edge runs ahead of the centre while
                        // travelling, like a droplet pulled by surface
                        // tension; at rest it sits exactly on the chip.
                        val leadShift = dropletHighlightShift(velocity, reduceMotion) *
                            baseWidth * 0.55f
                        val centreX = baseX + baseWidth / 2f + leadShift
                        val left = centreX - width / 2f
                        val top = (size.height - height) / 2f
                        val radius = CornerRadius(height / 2f, height / 2f)
                        val dropletSize = Size(width, height)
                        val dropletTopLeft = Offset(left, top)
                        // 1. Outer glow: layered soft blue halo.
                        for (layer in 2 downTo 1) {
                            val grow = layer * 2.2.dp.toPx()
                            drawRoundRect(
                                color = accent.copy(alpha = 0.025f),
                                topLeft = Offset(left - grow, top - grow),
                                size = Size(width + grow * 2f, height + grow * 2f),
                                cornerRadius = CornerRadius(
                                    (height + grow * 2f) / 2f, (height + grow * 2f) / 2f
                                )
                            )
                        }
                        // 2. Water body: radial gradient, bright toward
                        // the highlight, deep blue at the far rim.
                        val highlightShift = dropletHighlightShift(velocity, reduceMotion)
                        val bodyBrush = Brush.radialGradient(
                            colors = bodyColors,
                            center = Offset(
                                centreX + (highlightShift - 0.18f) * width,
                                top - height * 0.25f
                            ),
                            radius = width * 0.92f
                        )
                        drawRoundRect(
                            brush = bodyBrush,
                            topLeft = dropletTopLeft,
                            size = dropletSize,
                            cornerRadius = radius
                        )
                        // 3. Inner light from above + refraction shadow
                        // pooling at the bottom, clipped to the droplet.
                        dropletClipPath.reset()
                        dropletClipPath.addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left, top, left + width, top + height, radius
                            )
                        )
                        clipPath(dropletClipPath) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    innerLightColors,
                                    startY = top, endY = top + height * 0.55f
                                ),
                                topLeft = dropletTopLeft, size = dropletSize
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    refractionColors,
                                    startY = top + height * 0.45f, endY = top + height
                                ),
                                topLeft = dropletTopLeft, size = dropletSize
                            )
                        }
                        // 4. Rim: bright hairline on top, softer sides,
                        // deeper at the bottom edge.
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                rimColors,
                                startY = top, endY = top + height
                            ),
                            topLeft = dropletTopLeft,
                            size = dropletSize,
                            cornerRadius = radius,
                            style = Stroke(width = 1.0.dp.toPx())
                        )
                        // 5. Specular highlight: soft elongated ellipse
                        // on the upper surface, stretching and sliding
                        // toward the leading edge with velocity.
                        val highlightWidth = width * (0.24f + stretch * 0.35f)
                        val highlightHeight = height * 0.16f
                        val highlightCentre = Offset(
                            centreX + (highlightShift - 0.14f) * width,
                            top + height * 0.18f
                        )
                        rotate(
                            degrees = -highlightShift * 10f,
                            pivot = highlightCentre
                        ) {
                            drawOval(
                                brush = Brush.radialGradient(
                                    colors = specularColors,
                                    center = highlightCentre,
                                    radius = highlightWidth / 2f
                                ),
                                topLeft = Offset(
                                    highlightCentre.x - highlightWidth / 2f,
                                    highlightCentre.y - highlightHeight / 2f
                                ),
                                size = Size(highlightWidth, highlightHeight)
                            )
                        }
                        // 6. Tiny secondary sparkle, lower right rim.
                        drawCircle(
                            color = Color.White.copy(alpha = 0.15f),
                            radius = 1.0.dp.toPx(),
                            center = Offset(
                                centreX + width * 0.34f, top + height * 0.72f
                            )
                        )
                    }
                    .selectableGroup(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(DsSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(NAV_ITEMS.size) { index ->
                    val (tab, icon) = NAV_ITEMS[index]
                    NavChip(
                        icon = icon,
                        label = navLabel(tab),
                        selected = selectedTab == tab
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    // پس‌زمینهٔ حالتِ فعال را قرصِ لغزانِ کپسول می‌کشد (پشتِ چیپ‌ها)؛
    // اینجا فقط رنگِ آیکون و متن می‌لغزد.
    val tint by animateColorAsState(
        if (selected) theme.onPrimary else theme.mutedColor,
        animationSpec = DsAnim.fast(), label = "navChipTint"
    )
    Row(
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
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(icon, tint = tint, size = 18.dp)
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
                modifier = Modifier.widthIn(max = 120.dp),
                fontSize = DsFont.Body,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
