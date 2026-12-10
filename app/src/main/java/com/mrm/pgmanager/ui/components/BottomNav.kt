package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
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
 * Clean pill indicator (design 5): near-white with a very subtle tint of
 * the user's chosen accent on the dark capsule, inverted on light theme.
 * No gloss, glow, stretch or wobble — the pill simply tracks the pager
 * fraction 1:1 and its width interpolates between chip widths.
 *
 * Tint math: dark pill = white blended 15% toward the accent; light pill
 * = deep navy blended 18% toward the accent. Either way the tint is a
 * whisper, so changing the accent never breaks the nav, and the content
 * colour (dark navy on dark theme, white on light) stays readable for
 * every accent choice.
 */
internal fun navPillColor(accent: Color, isDark: Boolean): Color =
    if (isDark) lerp(Color.White, accent, 0.15f)
    else lerp(Color(0xFF0D1526), accent, 0.18f)

/** Icon/label colour on the pill. */
internal fun navPillContentColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF0D1526) else Color.White

/** How active a chip is for a fractional page position: 1 on its tab, 0 a page away. */
internal fun navChipActivation(pageFraction: Float, tab: Int): Float =
    (1f - abs(pageFraction - tab)).coerceIn(0f, 1f)

/** Chip tint crossfaded by activation between muted and pill content. */
internal fun navChipTint(muted: Color, pillContent: Color, activation: Float): Color =
    lerp(muted, pillContent, activation.coerceIn(0f, 1f))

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
    // offsetFraction): read only in the draw phase, so a swipe never
    // recomposes the chips. The pill tracks it 1:1, no lag.
    pageFraction: () -> Float = { selectedTab.toFloat() }
) {
    val theme = LocalThemeState.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selectedTab) {
        // بخشِ فعال را وسطِ دید بیاور — فقط اگر کامل دیده نمی‌شود؛ اسکرولِ
        // بی‌دلیلِ کپسول هم‌زمان با پیجر، حرکتِ نشانگر را کند و ناهموار می‌کرد.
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
        // Solid capsule; the clean pill (design 5) is drawn behind the
        // chips. Tint recomputed only when accent/theme changes.
        val accent = theme.primaryFill
        val isDark = theme.isDark
        val pillColor = remember(accent, isDark) { navPillColor(accent, isDark) }
        val pillContentColor = remember(isDark) { navPillContentColor(isDark) }
        // Last measured geometry, kept when the active chip scrolls out
        // of the capsule's visible window mid-gesture.
        val lastGeometry = remember { floatArrayOf(0f, 0f) }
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
                        // the pager fraction drives pill x/width 1:1.
                        // Chips never recompose during a swipe.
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
                        // Clean pill: exact chip geometry, soft shadow
                        // only — no gloss, glow, stretch or wobble.
                        val height = chipHeightPx
                        val top = (size.height - height) / 2f
                        val radius = CornerRadius(height / 2f, height / 2f)
                        for (layer in 3 downTo 1) {
                            val grow = layer * 1.0.dp.toPx()
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.05f),
                                topLeft = Offset(baseX - grow, top - grow + 1.5.dp.toPx()),
                                size = Size(baseWidth + grow * 2f, height + grow * 2f),
                                cornerRadius = CornerRadius(
                                    (height + grow * 2f) / 2f, (height + grow * 2f) / 2f
                                )
                            )
                        }
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(baseX, top),
                            size = Size(baseWidth, height),
                            cornerRadius = radius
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
                        selected = selectedTab == tab,
                        tab = tab,
                        pageFraction = pageFraction,
                        pillContentColor = pillContentColor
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
    // Icon/label tint crossfades with the pager fraction in the draw
    // phase (SrcIn recolour of the chip content), so a swipe recolours
    // the two neighbouring chips exactly as the pill slides under them
    // without recomposing anything. Base colour is the pill content
    // colour; the layer paint and bounds are cached across frames.
    val layerPaint = remember { Paint() }
    val layerBounds = remember { arrayOfNulls<Rect>(1) }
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
            )
            .drawWithContent {
                val tint = navChipTint(
                    mutedColor, pillContentColor,
                    navChipActivation(pageFraction(), tab)
                )
                val bounds = layerBounds[0]?.takeIf {
                    it.width == size.width && it.height == size.height
                } ?: Rect(Offset.Zero, size).also { layerBounds[0] = it }
                with(drawContext.canvas) {
                    saveLayer(bounds, layerPaint)
                    drawContent()
                    drawRect(color = tint, blendMode = BlendMode.SrcIn)
                    restore()
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        RoundedAppIcon(icon, tint = pillContentColor, size = 18.dp)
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
                color = pillContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
