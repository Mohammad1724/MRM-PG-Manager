package com.mrm.pgmanager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeState.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selectedTab) {
        // بخشِ فعال را وسطِ دید بیاور.
        val index = selectedTab.coerceIn(0, TAB_COUNT - 1)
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
                modifier = Modifier.selectableGroup(),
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
    // پس‌زمینهٔ گرادیانیِ حالتِ فعال با آلفا محو/ظاهر می‌شود (Brush را نمی‌شود
    // مثل Color انیمیت کرد)؛ رنگِ آیکون و متن جداگانه می‌لغزد.
    val selectedAlpha by animateFloatAsState(
        if (selected) 1f else 0f,
        animationSpec = DsAnim.normal(), label = "navChipBg"
    )
    val tint by animateColorAsState(
        if (selected) theme.onPrimary else theme.mutedColor,
        animationSpec = DsAnim.normal(), label = "navChipTint"
    )
    val brush = theme.primaryBrush
    val edge = theme.primaryEdge
    Row(
        modifier
            // ۴۶dp ارتفاع + padding کپسول ⇒ هدفِ لمس بالای ۴۸dpِ توصیه‌شده.
            // «حداقل» است نه «ثابت»: با fontScale = ۲ برچسبِ تب نباید بُرده شود
            // (فاز ۷.۴ — همان علتی که در QA دستی به‌عنوان ریسک ثبت شده بود).
            // ۴۸dpِ کفِ لمس (فاز ۷ + ۸): چیپِ آیکون‌محور هم به‌تنهایی لمس‌پذیر می‌ماند.
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(DsRadius.Full)
            .drawBehind {
                if (selectedAlpha > 0.01f) {
                    val r = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(brush = brush, cornerRadius = r, alpha = selectedAlpha)
                    drawRoundRect(
                        color = edge, cornerRadius = r, alpha = selectedAlpha,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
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
            enter = androidx.compose.animation.fadeIn(DsAnim.enter()) +
                androidx.compose.animation.expandHorizontally(DsAnim.enter()),
            exit = androidx.compose.animation.fadeOut(DsAnim.exit()) +
                androidx.compose.animation.shrinkHorizontally(DsAnim.exit())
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
