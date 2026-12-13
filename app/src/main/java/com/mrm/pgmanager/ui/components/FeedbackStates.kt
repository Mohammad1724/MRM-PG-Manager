package com.mrm.pgmanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.DsTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.feedback.AppFeedback
import com.mrm.pgmanager.ui.feedback.FeedbackEvent
import com.mrm.pgmanager.ui.feedback.FeedbackTone
import com.mrm.pgmanager.ui.theme.LocalThemeState
import kotlinx.coroutines.delay

// ─────────────────────────────────────────────────────────────────────────────
// میزبانِ بازخوردِ سراسری
// ─────────────────────────────────────────────────────────────────────────────

/** رنگِ نقطهٔ هر لحن. */
@Composable
private fun toneColor(tone: FeedbackTone) = when (tone) {
    FeedbackTone.Info -> LocalThemeState.current.accentPrimary
    FeedbackTone.Success -> DsSemantic.Success
    FeedbackTone.Error -> DsSemantic.Danger
}

/**
 * میزبانِ بازخوردِ سراسری — در ریشهٔ `MRMApp`، رویِ همه شاخه‌ها (لاگین/قفل/اصلی).
 *
 * پیامِ جاری با نقطهٔ رنگیِ لحن، متنِ کارتیِ وفادار به پنل و دکمهٔ بستنِ
 * بزرگ‌پسند نمایش داده می‌شود. خطاها ۵ ثانیه می‌مانند؛ بقیه ۳ ثانیه.
 * پیامِ جدید جایگزینِ پیامِ قبلی می‌شود (رفتارِ Toastهای قبلی).
 */
@Composable
fun AppFeedbackHost(
    modifier: Modifier = Modifier,
    events: kotlinx.coroutines.flow.Flow<FeedbackEvent> = AppFeedback.events,
    windowToken: Any? = null
) {
    // Sequence key: two identical messages in a row are still two
    // events, and the replacement animation must replay for each.
    var current by remember { mutableStateOf<Pair<Long, FeedbackEvent>?>(null) }
    var visible by remember { mutableStateOf(false) }
    // بازبودنِ «جزئیات فنی» (فاز ۵.۲) — تا وقتی باز است، پیام بسته نمی‌شود.
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(events) {
        var sequence = 0L
        events.collect { event ->
            sequence++
            current = sequence to event
            expanded = false
            visible = true
        }
    }
    // تایمرِ بسته‌شدن: با هر پیامِ جدید از نو شروع می‌شود.
    LaunchedEffect(current, visible, expanded) {
        val event = current?.second ?: return@LaunchedEffect
        // خواندنِ جزئیاتِ فنی نباید با ناپدیدشدنِ پیام قطع شود.
        if (!visible || expanded) return@LaunchedEffect
        // پیامِ دارای اکشن (بازگرداندن/تلاش دوباره) وقتِ بیشتری می‌گیرد تا کاربر
        // فرصتِ واکنش داشته باشد؛ بعد از انقضا اکشن هم از دست می‌رود.
        delay(
            when {
                event.onAction != null -> 6500L
                event.tone == FeedbackTone.Error -> 5000L
                else -> 3000L
            }
        )
        visible = false
    }

    val shown = visible && current != null && AppFeedback.topWindow == windowToken
    Box(modifier) {
        AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(com.mrm.pgmanager.ui.designsystem.DsAnim.enter()) { it / 2 } + fadeIn(com.mrm.pgmanager.ui.designsystem.DsAnim.enter()),
            exit = slideOutVertically(com.mrm.pgmanager.ui.designsystem.DsAnim.exit()) { it / 2 } + fadeOut(com.mrm.pgmanager.ui.designsystem.DsAnim.exit()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            // Replacement animation: a new message crossfades/slides
            // over the old one (size morph included) instead of
            // swapping text in one frame. The leaving message is
            // pointer/semantics blocked, so its action/dismiss and
            // live region cannot fire or announce after replacement.
            // TalkBack must not hear or focus the snackbar before it
            // is actually on screen: semantics (and with them the
            // polite live region) stay blocked through the enter
            // animation, and block again the moment it starts leaving
            // or another window takes over the feedback surface.
            val announce = shown && transition.currentState == EnterExitState.Visible
            AnimatedContent(
                targetState = current,
                transitionSpec = { DsTransition.stateCrossfade() },
                label = "snackbarReplacement"
            ) { keyed ->
                keyed?.let { (sequence, event) ->
                    Box(Modifier.dsLeavingBlock(!announce || sequence != current?.first)) {
                        AppSnackbarSurface(
                            event = event,
                            onDismiss = { visible = false },
                            expanded = expanded && sequence == current?.first,
                            onToggleDetail = { expanded = !expanded }
                        )
                    }
                }
            }
        }
    }
}

/** بدنهٔ کارتِ بازخورد. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppSnackbarSurface(
    event: FeedbackEvent,
    onDismiss: () -> Unit,
    expanded: Boolean = false,
    onToggleDetail: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    val dismissDesc = stringResource(R.string.cd_dismiss)
    val detailHint = stringResource(R.string.err_technical_hint)
    Column(
        modifier = Modifier
            .padding(horizontal = DsSpacing.Xl)
            .fillMaxWidth()
            .clip(DsRadius.Lg)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .combinedClickable(
                // نگه‌داشتنِ پیام = بازشدنِ جزئیاتِ فنی؛ لمسِ کوتاه کاری نمی‌کند تا
                // بستنِ ناخواسته پیش نیاید (✕ همچنان کار می‌کند).
                onClick = {},
                onLongClick = { if (event.detail != null) onToggleDetail() }
            )
            // فاز ۷.۲ — «اعلامِ تغییراتِ زنده»: Snackbar بدونِ liveRegion برای
            // صفحه‌خوان یک متنِ ساکن است و ممکن است هیچ‌وقت خوانده نشود.
            .semantics { liveRegion = LiveRegionMode.Polite }
            .animateContentSize(com.mrm.pgmanager.ui.designsystem.DsAnim.normal())
            .padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Lg)
    ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        // نقطهٔ رنگیِ لحن — صرفاً تزئینی (متنِ پیام خودش کافی است).
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dsAnimateColor(toneColor(event.tone), "snackbarTone"))
        )
        Text(
            text = event.message,
            style = com.mrm.pgmanager.ui.designsystem.DsTextStyle.SnackMessage,
            color = theme.inkColor,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (event.actionLabel != null && event.onAction != null) {
            val action = event.onAction
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { onDismiss(); action() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.heightIn(min = 36.dp).clip(DsRadius.Sm)
                        .background(theme.searchBgColor)
                        .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm)
                        .padding(horizontal = DsSpacing.Md),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        event.actionLabel,
                        fontSize = DsFont.Body,
                        fontWeight = FontWeight.ExtraBold,
                        color = LocalThemeState.current.accentTextColor
                    )
                }
            }
        }
        Box(
            Modifier.size(48.dp)
                .clickable(role = Role.Button) { onDismiss() }
                .semantics { contentDescription = dismissDesc },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(36.dp).clip(DsRadius.Sm)
                    .background(theme.searchBgColor)
                    .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm),
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = DsFont.BodyLg, color = theme.mutedColor)
            }
        }
    }
        // راهنمای کشف‌پذیری + متنِ فنی. متنِ فنی برای صفحه‌خوان هم در
        // contentDescription خوانده می‌شود (نگه‌داشتنِ لمس برای TalkBack سخت است).
        val detail = event.detail
        if (!detail.isNullOrBlank()) {
            AnimatedVisibility(
                visible = expanded,
                enter = DsTransition.expandEnter,
                exit = DsTransition.expandExit
            ) {
            Column(Modifier.dsLeavingBlock(!expanded)) {
                Text(
                    stringResource(R.string.err_technical),
                    fontSize = DsFont.Small,
                    fontWeight = FontWeight.ExtraBold,
                    color = theme.mutedColor
                )
                Text(
                    detail,
                    fontSize = DsFont.Caption,
                    color = theme.mutedColor,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
            }
            if (!expanded) {
                Text(
                    detailHint,
                    fontSize = DsFont.Small,
                    color = theme.mutedColor,
                    modifier = Modifier.semantics { contentDescription = detailHint + ": " + detail }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// حالت‌های خطا / خالی — الگوی واحد برای همه صفحات
// ─────────────────────────────────────────────────────────────────────────────

/**
 * کارتِ خطای شبکه با دکمهٔ «تلاش مجدد» — الگوی واحدِ F2.
 * پیامِ خامِ استثنا (در صورت وجود) زیرِ عنوان نمایش داده می‌شود.
 */
@Composable
fun MrmErrorState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null
) {
    val theme = LocalThemeState.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsRadius.Lg)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            // Arrival is announced: the card replaces the skeleton via
            // the state crossfade, and without a live region TalkBack
            // would never say the load failed. The retry button keeps
            // its own semantics node inside.
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(DsSpacing.Xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        RoundedAppIcon(AppIcon.Warning, tint = LocalThemeState.current.dangerTextColor, size = 26.dp)
        Text(
            stringResource(R.string.load_failed),
            fontSize = DsFont.BodyLg,
            fontWeight = FontWeight.Bold,
            color = theme.inkColor
        )
        if (!message.isNullOrBlank()) {
            Text(
                message,
                fontSize = DsFont.Caption,
                color = theme.mutedColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        PGSecondaryButton(stringResource(R.string.retry), onClick = onRetry)
    }
}

/**
 * کارتِ حالتِ خالی — آیکون + عنوان + توضیح + اکشن‌های دلخواه.
 * (مثلاً «کاربری یافت نشد» + «پاک‌کردن فیلتر» + «کاربر جدید»)
 */
@Composable
fun MrmEmptyState(
    title: String,
    subtitle: String,
    icon: AppIcon,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalThemeState.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsRadius.Lg)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            // Same announcement contract as the error card: empty and
            // search no-results arrive by crossfade, so the title must
            // reach TalkBack without the user hunting for it. Action
            // buttons keep their own semantics nodes inside.
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(DsSpacing.X4l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(DsRadius.Md)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, tint = theme.mutedColor, size = 28.dp)
        }
        Text(title, fontWeight = FontWeight.Bold, color = theme.inkColor, fontSize = DsFont.BaseLg)
        Text(
            subtitle,
            fontSize = DsFont.Caption,
            color = theme.mutedColor,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) { actions() }
    }
}

/**
 * Animated one-line state text (search no-results, picker loading):
 * expands/fades in and shrinks/fades out via [DsBannerSlot] instead
 * of popping in beside the list it replaces. The leaving text is
 * retained for the exit and cleared from semantics while leaving;
 * arrival is announced with a polite live region. Pair with
 * dsAnimateItem rows so the list fades against it.
 */
@Composable
fun DsStateTextSlot(
    visible: Boolean,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = DsFont.BodyLg
) {
    var retained by remember { mutableStateOf(text) }
    SideEffect { if (visible) retained = text }
    DsBannerSlot(visible = visible) {
        Text(
            retained,
            fontSize = fontSize,
            color = color,
            modifier = modifier.then(
                if (visible) Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                else Modifier.clearAndSetSemantics {}
            )
        )
    }
}
