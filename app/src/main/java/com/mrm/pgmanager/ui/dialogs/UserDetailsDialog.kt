package com.mrm.pgmanager.ui.dialogs

import android.content.Context
import kotlin.math.roundToInt
import com.mrm.pgmanager.ui.designsystem.MotionPrefs
import androidx.compose.animation.animateColorAsState
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.AppModalBottomSheet
import com.mrm.pgmanager.ui.designsystem.rememberAppSheetState
import com.mrm.pgmanager.ui.designsystem.sheetBottomClearance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.dialogs.paneTitle
import com.mrm.pgmanager.data.api.PanelApi
import androidx.compose.ui.platform.testTag
import com.mrm.pgmanager.data.model.*
import androidx.compose.foundation.layout.Spacer
import com.mrm.pgmanager.ui.components.*
import com.mrm.pgmanager.ui.designsystem.*
import com.mrm.pgmanager.ui.theme.*
import com.mrm.pgmanager.ui.screens.color
import com.mrm.pgmanager.ui.screens.usageRingSweepDegrees
import com.mrm.pgmanager.ui.screens.usageWaveLevelPx
import com.mrm.pgmanager.ui.screens.usageWavePhaseAfter
import com.mrm.pgmanager.ui.screens.userTrafficProgress
import com.mrm.pgmanager.utils.formatCompactCount
import com.mrm.pgmanager.utils.*
import kotlinx.coroutines.launch

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = DsFont.Caption,
        fontWeight = FontWeight.Bold,
        color = LocalThemeState.current.mutedColor.copy(alpha = 0.7f),
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(start = DsSpacing.Xxs, bottom = 1.dp)
    )
}

/** Front wave drift: one full sine cycle in roughly 3.6 seconds. */
private const val WAVE_FRONT_SPEED_RAD_PER_SEC = 1.75f

/** Back layer drifts slower so the two surfaces shear gently. */
private const val WAVE_BACK_SPEED_FACTOR = 0.62f

/**
 * کارتِ مصرفِ جزئیات کاربر (انتخابِ کاربر از میان مدل‌ها): حلقهٔ ۹۶dp با
 * موجِ مایع داخلش + ردیف‌های آماری کنارش. رنگِ کمان/موج معنایی است:
 * ۰ تا ۵۰٪ سبز، ۵۰ تا ۸۰٪ نارنجی، ۸۰ تا ۱۰۰٪ نارنجیِ تیره، ۱۰۰٪ و
 * منقضی/محدود قرمز؛ نامحدود سبز با ∞ و بدون موج/درصد، on_hold بنفش.
 * سطحِ کارت و حاشیه خنثی‌اند (حاشیهٔ طلایی/اکسنت و پرشدنِ گل‌آلودِ کارتِ
 * قبلی حذف شدند) و متن همیشه جوهرِ تم است؛ درصدِ وسطِ حلقه از میان
 * سفید/سرمه‌ای هرکدام روی پس‌زمینهٔ مؤثرش (موجِ غرق‌شده یا سطحِ داخلی)
 * کنتراستِ بیشتری دارد انتخاب می‌شود تا در هر دو تم و AMOLED AA بماند.
 * موج از اندازهٔ واقعیِ Canvas رسم می‌شود، نه فرزندِ ارتفاع‌کسری که در
 * اسکرولِ عمودی به صفر جمع می‌شد.
 */
@Composable
private fun UsageRingCard(
    used: Long,
    limit: Long,
    usedLabel: String,
    totalLabel: String,
    leftLabel: String,
    unlimitedLabel: String,
    timeLeftValue: String,
    expireValue: String,
    exhausted: Boolean = false,
    onHold: Boolean = false,
    disabled: Boolean = false
) {
    val progress = userTrafficProgress(used, limit, exhausted = exhausted, onHold = onHold, disabled = disabled)
    val unlimited = limit <= 0L
    val band = progress.band
    // با بازشدنِ شیت، کمان و موج از صفر تا مقدارشان می‌روند؛ تغییراتِ بعدی
    // (ریست/تمدید) از مقدارِ قبلی می‌لغزند. DsAnim در کاهشِ حرکت صفر است.
    var started by remember { mutableStateOf(MotionPrefs.reduceMotion) }
    LaunchedEffect(Unit) { started = true }
    // State holder: fraction is read in the Canvas draw block and in
    // the centre-percent composable only, so the sweep recomposes
    // neither the card nor the stat rows per frame.
    val animatedState = animateFloatAsState(
        targetValue = if (!started) 0f else progress.fraction,
        animationSpec = DsAnim.counter(),
        label = "usageRing"
    )
    // Gentle continuous wave motion: the phase holder is read only in
    // the Canvas draw block, so advancing it every frame redraws the
    // ring without recomposing the card. It pauses under reduce
    // motion, for unlimited/empty rings, and while the app is
    // backgrounded; leaving composition cancels the effect outright.
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val pulsePhase = remember { mutableFloatStateOf(0f) }
    // Warning state only: near depletion, not already exhausted.
    val warningPulse = !unlimited && !exhausted && !disabled && !onHold &&
        progress.fraction >= 0.80f && progress.fraction < 1f
    var appForeground by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalContext.current as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> appForeground = false
                androidx.lifecycle.Lifecycle.Event.ON_START -> appForeground = true
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }
    val waveMotionEnabled = !unlimited && progress.fraction > 0f &&
        !MotionPrefs.reduceMotion && appForeground
    LaunchedEffect(waveMotionEnabled, warningPulse) {
        if (!waveMotionEnabled) return@LaunchedEffect
        var lastFrameNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos >= 0L) {
                    val elapsedSeconds = (frameNanos - lastFrameNanos) / 1_000_000_000f
                    val speed = WAVE_FRONT_SPEED_RAD_PER_SEC * if (warningPulse) 1.7f else 1f
                    wavePhase.floatValue = usageWavePhaseAfter(
                        wavePhase.floatValue, elapsedSeconds, speed
                    )
                    if (warningPulse) {
                        pulsePhase.floatValue = usageWavePhaseAfter(
                            pulsePhase.floatValue, elapsedSeconds, 3.927f // ~1.6s cycle
                        )
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }
    val theme = LocalThemeState.current
    // همان رنگِ باندِ فهرستِ کاربران — یک قانون، یک رنگ، همه‌جا.
    // Band colour blends on refresh/renewal instead of snapping.
    val saturated by animateColorAsState(
        targetValue = band.color(),
        animationSpec = DsAnim.counter(),
        label = "usageBandColor"
    )
    // کمان جزءِ غیرمتنی است و باید روی سطحِ کارت ۳:۱ بگیرد؛ نارنجیِ خام
    // روی کارتِ روشن نمی‌گیرد، پس روشنایی‌اش تا آستانه تنظیم می‌شود.
    // Arc one step lighter than the wave so the two layers separate at high
    // percentages instead of merging into one flat disc.
    val arcLighten = if (theme.isDark) 0.14f else 0.22f
    val arcBase = Color(
        red = saturated.red + (1f - saturated.red) * arcLighten,
        green = saturated.green + (1f - saturated.green) * arcLighten,
        blue = saturated.blue + (1f - saturated.blue) * arcLighten,
        alpha = saturated.alpha
    )
    val arcColor = Color(
        WcagContrast.forBorderOn(arcBase.toArgb(), theme.cardSurfaceColor.toArgb())
    )
    val innerBg = theme.cardSurfaceColor
    // درصد وسطِ حلقه: وقتی موج از مرکز گذشته روی موج می‌نشیند، وگرنه روی
    // سطحِ داخلی. دو لایهٔ موج (۰٫۵۵ پشت و ۰٫۹۲ جلو) روی هم ≈ ۰٫۹۶۴ آلفا
    // می‌شوند تا موج هم‌خانوادهٔ کمان و زنده دیده شود، نه قهوه‌ایِ کدرِ
    // ترکیبِ شفافِ قبلی (۰٫۵۰/۰٫۳۶) روی پس‌زمینهٔ تیره.
    val waveBackColor = saturated.copy(alpha = 0.74f).compositeOver(innerBg)
    val waveFrontColor = saturated.copy(alpha = 0.96f).compositeOver(innerBg)
    val waveComposite = waveFrontColor
    val usageSummary = if (unlimited) {
        stringResource(R.string.ud_usage_summary_unlimited, usedLabel)
    } else {
        stringResource(R.string.ud_usage_summary, usedLabel, totalLabel, progress.roundedPercent, leftLabel)
    }
    val summary = usageSummary + " · " + stringResource(R.string.ud_remaining_time) + ": " + timeLeftValue +
        " · " + stringResource(R.string.ud_expire_date) + ": " + expireValue
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), shape)
            .clearAndSetSemantics { contentDescription = summary }
            .padding(DsSpacing.Screen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Screen)
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(innerBg),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val animated = animatedState.value
                val stroke = 7.dp.toPx()
                if (!unlimited && animated > 0f) {
                    // موجِ دولایه داخلِ دایره: سطحِ آب در کسرِ مصرف، با
                    // دامنهٔ ثابت و فازِ متفاوتِ لایهٔ دوم. برشِ دایره‌ای
                    // از clip(CircleShape) خودِ Box می‌آید.
                    val levelY = usageWaveLevelPx(size.height, animated.coerceAtMost(0.92f))
                    val amplitude = 3.dp.toPx()
                    // Phase is read here, in the draw phase only.
                    val phase = wavePhase.floatValue
                    fun waveSurfacePath(phaseOffset: Float): Path = Path().apply {
                        val steps = 48
                        for (i in 0..steps) {
                            val x = size.width * i / steps
                            val y = levelY + amplitude * kotlin.math.sin(
                                (x / size.width) * 2f * Math.PI.toFloat() + phaseOffset
                            )
                            if (i == 0) moveTo(x, y) else lineTo(x, y)
                        }
                    }
                    fun waveFillPath(phaseOffset: Float): Path = waveSurfacePath(phaseOffset).apply {
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    // Back layer: slower drift, fixed offset from the front.
                    drawPath(
                        waveFillPath(phase * WAVE_BACK_SPEED_FACTOR),
                        waveBackColor
                    )
                    // Front layer + its surface line share one phase, so
                    // the line always sits exactly on the moving surface
                    // and stays visible even at 86–97%.
                    val frontPhase = phase + 1.9f
                    drawPath(waveFillPath(frontPhase), waveFrontColor)
                    drawPath(
                        waveSurfacePath(frontPhase),
                        color = Color.White.copy(alpha = if (theme.isDark) 0.55f else 0.78f),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
                // Inner divider keeps arc and wave separate at 96-100%.
                drawCircle(
                    color = innerBg.copy(alpha = 0.92f),
                    radius = size.minDimension / 2f - stroke - 1.dp.toPx(),
                    style = Stroke(width = 2.dp.toPx())
                )
                if (warningPulse && !MotionPrefs.reduceMotion && appForeground) {
                    val pulse = (kotlin.math.sin(pulsePhase.floatValue) + 1f) / 2f
                    drawCircle(
                        color = saturated.copy(alpha = 0.10f + 0.16f * pulse),
                        radius = size.minDimension / 2f - (1f + 2f * pulse).dp.toPx(),
                        style = Stroke(width = (2f + 2f * pulse).dp.toPx())
                    )
                }
                val arcTopLeft = Offset(stroke / 2f, stroke / 2f)
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = theme.searchBgColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
                val sweep = if (unlimited) 360f else usageRingSweepDegrees(animated)
                if (sweep > 0f) {
                    drawArc(
                        color = arcColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        // At >=95% a round cap folds over itself at the top
                        // and blobs; butt cap keeps a clean seam.
                        style = Stroke(
                            width = stroke,
                            cap = if (unlimited || progress.fraction >= 0.95f) StrokeCap.Butt else StrokeCap.Round
                        )
                    )
                }
            }
            UsageRingPercent(
                fractionState = animatedState,
                unlimited = unlimited
            )
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            // حجمِ کل همیشه کنارِ مصرف است («12.34 GB / 20 GB») تا کاربر
            // مجبور به جمع‌زدنِ مصرف و باقی‌مانده نباشد؛ نامحدود همان
            // مصرف + ردیفِ «نامحدود» می‌ماند.
            UsageStatRow(
                stringResource(R.string.ud_used),
                if (unlimited) usedLabel else "$usedLabel / $totalLabel",
                technical = true
            )
            UsageStatRow(
                stringResource(R.string.ud_remaining),
                if (unlimited) unlimitedLabel else leftLabel,
                technical = !unlimited
            )
            UsageStatRow(stringResource(R.string.ud_remaining_time), timeLeftValue, technical = false)
            UsageStatRow(stringResource(R.string.ud_expire_date), expireValue, technical = false)
        }
    }
}

/**
 * Centre percent counts with the arc/wave sweep (same animated
 * fraction), not a static final number over a moving ring. Isolated
 * composable: only this text recomposes per frame; the card's
 * semantics keep the true percent.
 */
@Composable
private fun UsageRingPercent(
    fractionState: State<Float>,
    unlimited: Boolean
) {
    val theme = LocalThemeState.current
    val animatedFraction = fractionState.value
    // ∞ always sits on the real inner surface (no wave is drawn for
    // unlimited), in every state and theme.
    val onWave = !unlimited && animatedFraction >= 0.46f
    val percentColor = if (onWave) Color.White else theme.inkColor
    Box(
        Modifier.clip(CircleShape)
            .background(if (onWave) Color.Black.copy(alpha = 0.24f) else Color.Transparent)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        MrmText(
            if (unlimited) "∞" else "${(animatedFraction * 100f).roundToInt()}%",
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            color = percentColor,
            maxLines = 1,
            isTechnical = true
        )
    }
}

@Composable
private fun UsageStatRow(label: String, value: String, technical: Boolean) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = DsFont.Body,
            color = theme.mutedColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.width(DsSpacing.Md))
        if (technical) {
            MrmText(
                value,
                fontSize = DsFont.Body,
                fontWeight = FontWeight.Bold,
                color = theme.inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                isTechnical = true
            )
        } else {
            Text(
                value,
                fontSize = DsFont.Body,
                fontWeight = FontWeight.Bold,
                color = theme.inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        }
    }
}

private fun readableActionLabel(foreground: Color, fill: Color, surface: Color): Color =
    Color(WcagContrast.forTextOn(foreground.toArgb(), fill.compositeOver(surface).toArgb()))

@Composable
private fun CompactAction(
    icon: AppIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    isDestructive: Boolean = false,
    horizontal: Boolean = false,
    enabled: Boolean = true
) {
    val theme = LocalThemeState.current
    val bg = when {
        isDestructive -> GlassRed.copy(0.10f)
        else -> theme.searchBgColor
    }
    val border = when {
        isDestructive -> GlassRed.copy(0.18f)
        else -> theme.borderColor
    }
    val labelColor = if (isDestructive) readableActionLabel(GlassRed, bg, theme.dialogBgColor) else theme.inkColor
    val tileModifier = modifier
        .clip(DsRadius.Md)
        .background(bg)
        .border(BorderStroke(DsBorder.Hairline, border), DsRadius.Md)
        .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
        .pressScale(0.96f)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    if (horizontal) {
        // 40dp visual tile inside a 48dp touch target.
        Box(modifier.heightIn(min = 48.dp).padding(vertical = DsSpacing.Xs)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(DsRadius.Md).background(bg)
                    .border(BorderStroke(DsBorder.Hairline, border), DsRadius.Md)
                    .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
                    .pressScale(0.96f)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(horizontal = DsSpacing.Mid),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md, Alignment.CenterHorizontally)
            ) {
                RoundedAppIcon(icon, tint = tint ?: if (isDestructive) theme.dangerTextColor else theme.inkColor, size = 14.dp)
                Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    } else {
        Column(
            tileModifier.heightIn(min = 48.dp).padding(vertical = DsSpacing.Sm, horizontal = DsSpacing.Xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
        ) {
            RoundedAppIcon(icon, tint = tint ?: if (isDestructive) theme.dangerTextColor else theme.inkColor, size = 14.dp)
            Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun InfoRow(icon: AppIcon, label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    Row(modifier.fillMaxWidth().padding(vertical = DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        RoundedAppIcon(icon, tint = theme.mutedColor, size = 12.dp)
        Text(label, fontSize = DsFont.Caption, color = theme.mutedColor, modifier = Modifier.width(64.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        MrmText(value, fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/**
 * Mutating details actions require proven-fresh data: no stale flag,
 * no refresh in flight, and a successful refresh for the current
 * [refreshKey] (opening the sheet and every editor commit bump it).
 */
internal fun detailsActionsEnabled(
    stale: Boolean,
    actionsBusy: Boolean,
    nextPlanBusy: Boolean,
    refreshInFlight: Boolean,
    hasSession: Boolean,
    refreshedForKey: Long?,
    refreshKey: Long
): Boolean = !stale && !actionsBusy && !nextPlanBusy && !refreshInFlight &&
    (!hasSession || refreshedForKey == refreshKey)

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun UserDetailsDialog(
    user: PanelUser,
    onDismiss: () -> Unit,
    onSave: (UserEditorValues, String) -> Unit,
    onToggle: (PanelUser) -> Unit,
    onDelete: () -> Unit,
    onResetUsage: () -> Unit,
    onResetExpiry: (Int) -> Unit,
    onApplyTemplate: ((template: UserTemplateItem, note: String, resetUsage: Boolean) -> Unit)? = null,
    /**
     * Activate the queued next plan under the owner's action lock;
     * the result callback always fires (see UsersUiState.activateNextPlan).
     */
    onActivateNextPlan: ((PanelUser, (Result<PanelUser>) -> Unit) -> Unit)? = null,
    onSaveTemplateAndEdits: ((values: UserEditorValues, expire: String, template: UserTemplateItem, resetUsage: Boolean) -> Unit)? = null,
    session: Session? = null,
    debtorInfo: DebtorInfo? = null,
    onMarkDebtor: (() -> Unit)? = null,
    // Returns true when the debt was cleared and the sheet may close.
    onClearDebt: (() -> Boolean)? = null,
    /**
     * فاز ۶.۳ — «پیش‌نمایش از لیست + تازه‌سازیِ بی‌صدا».
     *
     * ورقه همان لحظه با دادهٔ لیست باز می‌شود (صفر انتظارِ شبکه) و بعد در
     * پس‌زمینه از پنل تازه می‌شود؛ نتیجه به لیست هم پس داده می‌شود تا ردیفِ
     * پشتِ ورقه با چیزی که کاربر دید یکی بماند.
     */
    onRefreshed: ((PanelUser) -> Unit)? = null,
    /** RBAC — اکشنِ مخرب برای ادمینِ بدونِ مجوز پنهان می‌شود (نامعلوم = مجاز). */
    canResetUsage: Boolean = true,
    canToggle: Boolean = true,
    canEdit: Boolean = true,
    editorSaving: Boolean = false,
    editorSaveBlocked: Boolean = false,
    editorError: String? = null,
    canDelete: Boolean = true,
    /**
     * باز کردنِ دیالوگِ «مدیریتِ دستگاه‌ها». جایِ دو ردیفِ درون‌خطی نشسته است:
     * ورقهٔ جزئیات فقط دو دستگاهِ اول را نشان می‌داد و راهی برای دیدنِ بقیه
     * نداشت، پس کاربرِ با پنج دستگاه عملاً قابلِ مدیریت نبود.
     */
    onManageDevices: (() -> Unit)? = null,
    suspended: Boolean = false,
    refreshKey: Long = 0L,
    templates: List<UserTemplateItem> = emptyList(),
    periodRecord: UserPeriodRecord? = null,
    /** Another user action is running; mutating actions here are paused. */
    actionsBusy: Boolean = false
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val store = remember { com.mrm.pgmanager.data.storage.SessionStore(context) }
    val scope = rememberCoroutineScope()
    val memory: com.mrm.pgmanager.ui.screens.SessionMemory = androidx.lifecycle.viewmodel.compose.viewModel()
    val detailsScrollState = rememberScrollState()
    val detailDraft = memory.bucket("details:${user.id}")
    var currentUser by detailDraft.retain("currentUser") { mutableStateOf(user) }
    var editOpen by detailDraft.retain("editOpen") { mutableStateOf(false) }
    var qrOpen by remember { mutableStateOf(false) }
    var usageConfirm by remember { mutableStateOf(false) }
    var expiryConfirm by remember { mutableStateOf(false) }
    var templatePickerOpen by detailDraft.retain("templatePickerOpen") { mutableStateOf(false) }
    var availableTemplates by remember { mutableStateOf<List<UserTemplateItem>>(emptyList()) }
    var templatesLoading by remember { mutableStateOf(false) }
    var templatesFailed by remember { mutableStateOf(false) }
    var notesSheetOpen by remember { mutableStateOf(false) }
    var nextPlanBusy by detailDraft.retain("nextPlanBusy") { mutableStateOf(false) }
    var nextPlanUnconfirmed by detailDraft.retain("nextPlanUnconfirmed") { mutableStateOf(false) }
    var nextPlanConfirm by remember { mutableStateOf(false) }
    var debtConfirm by remember { mutableStateOf(false) }
    var devices by remember(user.id) { mutableStateOf<List<UserDevice>>(emptyList()) }
    var devicesError by remember(user.id) { mutableStateOf(false) }
    // Refresh of the user itself failed: what is on screen may be stale,
    // so it is marked and mutating actions pause until a refresh succeeds.
    var detailsStale by remember(user.id) { mutableStateOf(false) }
    // The sheet opens on list/cache data. Until the first refresh (and
    // after every editor commit, which bumps refreshKey) succeeds, that
    // data is unproven: actions stay paused instead of acting on a
    // possibly-stale status/limit/link in the gap before the refresh.
    var refreshInFlight by remember(user.id) { mutableStateOf(session != null) }
    var refreshedForKey by remember(user.id) { mutableStateOf<Long?>(null) }
    var refreshGeneration by remember(user.id) { mutableStateOf(0) }
    var showMore by remember { mutableStateOf(false) }
    // IPهای فعال (nodes.stats) — null یعنی هنوز پرسیده نشده؛ فقط برای کاربرِ آنلاین خودکار پرسیده می‌شود
    // چون پنل باید از همهٔ نودهای سالم بپرسد.
    val canNodeStats = com.mrm.pgmanager.data.AdminAccess.can("nodes", "stats")
    // فهرستِ دستگاه‌ها مجوزِ جداگانه دارد (`hwids.read`)؛ بدونِ آن پنل ۴۰۳ می‌داد.
    val canReadHwids = com.mrm.pgmanager.data.AdminAccess.can("hwids", "read")
    var onlineIps by remember(user.id) { mutableStateOf<List<OnlineIp>?>(null) }
    var onlineIpsLoading by remember(user.id) { mutableStateOf(false) }
    var onlineIpsError by remember(user.id) { mutableStateOf(false) }
    // تاریخچهٔ گرفتنِ لینکِ اشتراک (users.read) — ۵ موردِ آخر + شمارِ کل.
    var subUpdates by remember(user.id) { mutableStateOf<SubUpdateList?>(null) }
    var subUpdatesError by remember(user.id) { mutableStateOf(false) }
    val nodeNames = remember(session) {
        session?.let { com.mrm.pgmanager.data.cache.PanelCache.get<List<PanelNode>>(com.mrm.pgmanager.data.cache.PanelCache.nodesKey(it)) }
            ?.associate { it.id to it.name } ?: emptyMap()
    }

    fun reloadDevices() {
        if (session == null || !canReadHwids) return
        scope.launch {
            runCatching { PanelApi.userDevices(session, currentUser.id) }
                .onSuccess { devices = it; devicesError = false }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    devicesError = true
                }
        }
    }
    fun loadOnlineIps() {
        if (session == null || !canNodeStats || onlineIpsLoading) return
        onlineIpsLoading = true
        scope.launch {
            runCatching { PanelApi.userOnlineIps(session, currentUser.id) }
                .onSuccess { onlineIps = it; onlineIpsError = false }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    onlineIpsError = true
                }
            onlineIpsLoading = false
        }
    }
    fun loadSubUpdates() {
        if (session == null) return
        scope.launch {
            runCatching { PanelApi.userSubUpdates(session, currentUser.id, limit = 5) }
                .onSuccess { subUpdates = it; subUpdatesError = false }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    subUpdatesError = true
                }
        }
    }
    val openedAtVersion = remember(user.id) { refreshKey }
    fun refreshUser() {
        if (session == null) return
        val generation = ++refreshGeneration
        val keyAtStart = refreshKey
        refreshInFlight = true
        scope.launch {
            try {
                runCatching { PanelApi.user(session, user) }.onSuccess { fresh ->
                    if (generation != refreshGeneration) return@onSuccess
                    detailsStale = false
                    refreshedForKey = keyAtStart
                    // A successful re-fetch proves the panel state, so an
                    // earlier unconfirmed activation no longer locks the
                    // button forever.
                    nextPlanUnconfirmed = false
                    if (fresh != currentUser) { currentUser = fresh; onRefreshed?.invoke(fresh) }
                }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    if (generation != refreshGeneration) return@onFailure
                    // Never silent: mark the sheet stale (banner + paused
                    // actions) instead of acting on possibly-old data.
                    detailsStale = true
                    if (refreshKey != openedAtVersion) {
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                            context.getString(R.string.editor_saved_refresh_failed)
                        )
                    }
                }
            } finally {
                if (generation == refreshGeneration) refreshInFlight = false
            }
        }
    }
    LaunchedEffect(user.id, session, refreshKey) {
        reloadDevices()
        loadSubUpdates()
        if (user.isOnline) loadOnlineIps()
        // تازه‌سازیِ بی‌صدا: هیچ اسپینری نشان داده نمی‌شود چون دادهٔ اولیه از خودِ
        // لیست آمده؛ این فقط اعداد را دقیق می‌کند (فاز ۶.۳).
        refreshUser()
    }

    // The page keeps this details owner composed while managing devices.
    // Refresh the read-only preview when returning, without stacking windows.
    var wasSuspended by remember { mutableStateOf(false) }
    LaunchedEffect(suspended) {
        if (wasSuspended && !suspended) reloadDevices()
        wasSuspended = suspended
    }

    val copiedMsg = stringResource(R.string.ud_copied)
    val closeLabel = stringResource(R.string.ud_close)
    val copySubscriptionLabel = stringResource(R.string.us_copy_sub_link)
    val showQrLabel = stringResource(R.string.us_show_qr)
    val subFailedMsg = stringResource(R.string.ud_sub_failed)
    val unlimitedLabel = stringResource(R.string.ud_unlimited)

    val subEmptyMsg = stringResource(R.string.ud_sub_empty)
    fun ensureSub(onResult: (String) -> Unit) {
        if (currentUser.subUrl.isNotBlank()) onResult(currentUser.subUrl)
        else if (session != null) {
            scope.launch {
                runCatching { PanelApi.user(session, currentUser) }.onSuccess { fetched ->
                    currentUser = fetched
                    // Still no link: an error, never a "successful" copy/QR of "".
                    if (fetched.subUrl.isBlank()) {
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(subEmptyMsg)
                    } else onResult(fetched.subUrl)
                }.onFailure { com.mrm.pgmanager.ui.feedback.AppFeedback.error(subFailedMsg) }
            }
        } else com.mrm.pgmanager.ui.feedback.AppFeedback.error(subEmptyMsg)
    }
    val actionsEnabled = detailsActionsEnabled(
        stale = detailsStale,
        actionsBusy = actionsBusy,
        nextPlanBusy = nextPlanBusy,
        refreshInFlight = refreshInFlight,
        hasSession = session != null,
        refreshedForKey = refreshedForKey,
        refreshKey = refreshKey
    )

    val unlimitedData = currentUser.dataLimit == 0L
    val totalLabel = if (unlimitedData) unlimitedLabel else formatBytes(currentUser.dataLimit)
    val remainingData = (currentUser.dataLimit - currentUser.usedTraffic).coerceAtLeast(0L)
    val isDisabled = currentUser.status == "disabled"
    val statusColor = when (currentUser.status) {
        "active" -> GlassGreen; "expired" -> GlassRed; "limited" -> GlassRed
        "disabled" -> DsSemantic.Disabled; "on_hold" -> DsSemantic.Violet; else -> theme.mutedColor
    }
    val statusLabel = when (currentUser.status) {
        "active" -> stringResource(R.string.active)
        "expired" -> stringResource(R.string.expired)
        "limited" -> stringResource(R.string.limited)
        "disabled" -> stringResource(R.string.disabled)
        "on_hold" -> stringResource(R.string.on_hold)
        else -> currentUser.status
    }

    // One window for details<->edit; state hoisted above the content
    // so X and the action rows close through the exit animation.
    val editorExit = remember(user.id) { UserEditorSheetExit() }
    val sheetState = rememberAppSheetState {
        if (editOpen) {
            editorExit.requestReturn?.invoke()
            false
        } else !editorSaving
    }

    val detailsContent: @Composable () -> Unit = {
        LiquidGlassTheme(themeState = theme, drawBackground = false) {
            // No caller height cap: a fixed max (was 720.dp) sits below the
            // tall detent on tall phones, so the sheet stops growing while
            // the drag keeps being consumed and the last row stays cut
            // under the gesture bar. The sheet's detent cap governs.
            Column(Modifier.fillMaxWidth().paneTitle(user.username).sheetBottomClearance().padding(bottom = DsSpacing.Md)) {
                // ── هدر جدید: آواتار مینیمال 28dp بدون گرادینت
                Row(
                    Modifier.fillMaxWidth().background(theme.cardSurfaceColor).padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    // آواتار جدید: مربع گرد 28dp با پس‌زمینه خنثی + حرف اول کوچک
                    Box(Modifier.size(28.dp).clip(DsRadius.Sm).background(theme.searchBgColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Sm), contentAlignment = Alignment.Center) {
                        Text((currentUser.username.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercaseChar().toString(), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = theme.mutedColor)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            MrmText(currentUser.username, fontSize = DsFont.Base, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).clip(CircleShape).background(com.mrm.pgmanager.ui.designsystem.dsAnimateColor(statusColor, "userDetailsStatusDot")))
                            Text(statusLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = Color(WcagContrast.forTextOn(statusColor.toArgb(), theme.cardSurfaceColor.toArgb())))
                            Text("·", fontSize = DsFont.Caption, color = theme.mutedColor)
                            MrmText(lastSeenText(currentUser.onlineAt, currentUser.isOnline), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1)
                        }
                    }
                    com.mrm.pgmanager.ui.components.PGCloseButton(onClick = { sheetState.requestClose() })
                }
                Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))

                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(detailsScrollState).padding(horizontal = DsSpacing.Lg).padding(top = DsSpacing.Mid, bottom = DsSpacing.Mid + SheetRubberOvershootMaxDp),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Mid), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (detailsStale) {
                        Column(
                            Modifier.fillMaxWidth().clip(DsRadius.Md)
                                .background(GlassRed.copy(0.08f))
                                .border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.25f)), DsRadius.Md)
                                .padding(DsSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            Text(
                                stringResource(R.string.ud_details_stale),
                                fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.dangerTextColor
                            )
                            com.mrm.pgmanager.ui.components.PGSecondaryButton(
                                stringResource(R.string.retry),
                                onClick = { refreshUser() }
                            )
                        }
                    }
                    // کارتِ مصرف: حلقه + موجِ داخلش، آمار کنارش؛ زمانِ مانده و
                    // تاریخِ انقضا ردیف‌های خودِ کارت‌اند.
                    UsageRingCard(
                        used = currentUser.usedTraffic,
                        limit = currentUser.dataLimit,
                        usedLabel = formatBytes(currentUser.usedTraffic),
                        totalLabel = totalLabel,
                        leftLabel = formatBytes(remainingData),
                        unlimitedLabel = unlimitedLabel,
                        // «24 / 30 days»: مدتِ کل از شروعِ معلومِ دوره
                        // (ساخت/تمدیدِ داخلِ اپ)؛ نامعلوم باشد فقط مانده.
                        timeLeftValue = if (currentUser.status == "expired") {
                            stringResource(R.string.dl_days, 0)
                        } else remainingWithTotalText(
                            currentUser,
                            session?.let { store.readRenewalDate(it.baseUrl, currentUser.id) },
                            periodRecord = session?.let { store.readPeriodRecord(it.baseUrl, currentUser.id) } ?: periodRecord,
                            templates = templates
                        ),
                        // on_hold هنوز شروع نشده، بی‌انقضا «نامحدود»، وگرنه
                        // تاریخِ شمسی مثل «ساخته شده» در همین شیت.
                        expireValue = when {
                            currentUser.onHoldDays != null -> stringResource(R.string.on_hold)
                            currentUser.expire.isNullOrBlank() || currentUser.expire == "0" || currentUser.expire == "null" -> unlimitedLabel
                            else -> JalaliCalendar.isoToShamsi(currentUser.expire).ifBlank { currentUser.expire!!.take(10) }
                        },
                        exhausted = currentUser.status == "expired" || currentUser.status == "limited",
                        onHold = currentUser.status == "on_hold" || currentUser.onHoldDays != null,
                        disabled = currentUser.status == "disabled"
                    )

                    // ── اکشن‌ها: ویرایش تمام‌عرض + ردیفِ سه‌تایی
                    // (قالب/ریستِ حجم/ریستِ زمان) و زیرش فعال/غیرفعالِ پهن
                    // کنارِ حذف (انتهای ردیف، تا در RTL هم آینه شود) تا در
                    // حالتِ کوچکِ شیت همه بدون اسکرول دیده شوند.
                    // بدون برچسبِ «مدیریت».
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                        if (canEdit) PGPrimaryButton(
                            text = stringResource(R.string.ud_edit),
                            enabled = actionsEnabled,
                            onClick = { editOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            icon = AppIcon.Edit,
                            compact = true
                        )
                        if (canEdit || canResetUsage) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                            if (canEdit) CompactAction(icon = AppIcon.Template, label = stringResource(R.string.ud_template), onClick = { templatePickerOpen = true }, modifier = Modifier.weight(1f), enabled = actionsEnabled)
                            if (canResetUsage) CompactAction(icon = AppIcon.Reset, label = stringResource(R.string.ud_reset_data), onClick = { usageConfirm = true }, modifier = Modifier.weight(1f), enabled = actionsEnabled)
                            if (canEdit) CompactAction(icon = AppIcon.Calendar, label = stringResource(R.string.ud_reset_time), onClick = { expiryConfirm = true }, modifier = Modifier.weight(1f), enabled = actionsEnabled)
                        }
                        if (canToggle || canDelete) Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                        ) {
                            if (canToggle) CompactAction(
                                icon = if (isDisabled) AppIcon.StatusActive else AppIcon.StatusDisabled,
                                label = stringResource(if (isDisabled) R.string.ud_enable else R.string.ud_disable),
                                onClick = { sheetState.requestClose { onToggle(currentUser) } },
                                modifier = Modifier.weight(3f).fillMaxHeight(),
                                tint = if (isDisabled) theme.successTextColor else theme.warningTextColor,
                                horizontal = true,
                                enabled = actionsEnabled
                            )
                            if (canDelete) CompactAction(
                                icon = AppIcon.Delete,
                                label = stringResource(R.string.ud_delete),
                                onClick = { sheetState.requestClose { onDelete() } },
                                // بدونِ فعال/غیرفعال، حذف تمام‌عرض و افقی
                                // می‌شود تا ردیف خالیِ سه‌چهارم نماند.
                                modifier = if (canToggle) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f),
                                isDestructive = true,
                                horizontal = true,
                                enabled = actionsEnabled
                            )
                        }
                    }

                    if (!currentUser.note.isNullOrBlank()) {
                        Row(
                            Modifier.heightIn(min = 48.dp).fillMaxWidth().clip(DsRadius.Md).clickable(role = Role.Button) { notesSheetOpen = true }.background(theme.accentPrimary.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.12f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Note, tint = theme.accentIconColor, size = 12.dp)
                            MrmText(currentUser.note!!.trim(), fontSize = DsFont.Caption, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            RoundedAppIcon(AppIcon.Next, tint = theme.accentTextColor, size = 14.dp)
                        }
                    }

                    // اشتراک پایینِ اکشن‌ها و یادداشت است (انتخابِ کاربر): چیزی
                    // نیست که هر بار لازم باشد و بالای اکشن‌ها Disable را هل می‌داد.
                    // یک ردیفِ باریک بدون برچسبِ بخش — متنِ لینک
                    // خوانا نیست، پس فقط میزبان/مسیرِ بریده + کپی و QR با
                    // هدفِ لمسیِ ۴۸dp می‌ماند.
                    Row(
                        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(start = DsSpacing.Mid, end = DsSpacing.Xs, top = DsSpacing.Xs, bottom = DsSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                    ) {
                        RoundedAppIcon(AppIcon.Link, tint = theme.mutedColor, size = 13.dp)
                        MrmText(currentUser.subUrl.ifBlank { "—" }, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true, modifier = Modifier.weight(1f))
                        Row {
                            Box(Modifier.size(48.dp).clickable(enabled = actionsEnabled, role = Role.Button) { ensureSub { url -> com.mrm.pgmanager.utils.copySensitiveText(context, "Sub", url); com.mrm.pgmanager.ui.feedback.AppFeedback.success(copiedMsg) } }.semantics { contentDescription = copySubscriptionLabel }.pressScale(0.9f).padding(DsSpacing.Xs), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxSize().clip(CircleShape).background(theme.searchBgColor), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Copy, tint = theme.inkColor, size = 16.dp) } }
                            Box(Modifier.size(48.dp).clickable(enabled = actionsEnabled, role = Role.Button) { ensureSub { qrOpen = true } }.semantics { contentDescription = showQrLabel }.pressScale(0.9f).padding(DsSpacing.Xs), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxSize().clip(CircleShape).background(theme.searchBgColor), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Qr, tint = theme.inkColor, size = 16.dp) } }
                        }
                    }

                    // اطلاعات بیشتر — همان کارتِ کشوییِ یکدستِ بقیهٔ بخش‌های این شیت.
                    DetailsSectionCard(
                        icon = AppIcon.ListRows,
                        title = stringResource(R.string.ud_more),
                        summary = null,
                        expanded = showMore,
                        onToggle = { showMore = !showMore }
                    ) {
                        if (currentUser.groupNames.isNotEmpty()) InfoRow(AppIcon.Folder, stringResource(R.string.ud_group_names), currentUser.groupNames.joinToString("، "))
                        currentUser.createdAt?.takeIf { it.isNotBlank() }?.let { InfoRow(AppIcon.Calendar, stringResource(R.string.ud_created_at), JalaliCalendar.isoToShamsi(it).ifBlank { it.take(10) }) }
                        if (currentUser.lifetimeUsedTraffic > currentUser.usedTraffic) InfoRow(AppIcon.Storage, stringResource(R.string.ud_lifetime), formatBytes(currentUser.lifetimeUsedTraffic))
                        currentUser.ownerAdmin?.let { InfoRow(AppIcon.User, stringResource(R.string.ud_owner), it) }
                    }

                    // دستگاه‌ها: خلاصه + ورود به دیالوگِ کاملِ مدیریت (فقط با
                    // مجوزِ hwids.read؛ بدونِ آن پنل ۴۰۳ می‌داد).
                    if (session != null && canReadHwids && (devices.isNotEmpty() || currentUser.hwidLimit != null || devicesError)) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            SectionLabel(stringResource(R.string.ud_devices))
                            Column(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor).border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md).padding(DsSpacing.Md), verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                    val deviceCountLabel = when (val limit = currentUser.hwidLimit) {
                                        null -> stringResource(R.string.ud_devices_count_default, devices.size)
                                        0 -> stringResource(R.string.ud_devices_count_unlimited, devices.size)
                                        else -> stringResource(R.string.ud_devices_count, devices.size, limit)
                                    }
                                    Text(deviceCountLabel, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                    if (onManageDevices != null) Box(Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable(enabled = actionsEnabled, role = Role.Button) { onManageDevices() }.background(theme.accentPrimary.copy(0.10f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.26f)), DsRadius.Full).pressScale(0.95f).padding(horizontal = DsSpacing.Md), contentAlignment = Alignment.Center) { Text(stringResource(R.string.ud_devices_manage), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = readableActionLabel(theme.accentPrimary, theme.accentPrimary.copy(0.10f), theme.dialogBgColor)) }
                                }
                                if (devicesError) {
                                    Text(stringResource(R.string.ud_devices_load_failed), fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.dangerTextColor)
                                    com.mrm.pgmanager.ui.components.PGSecondaryButton(
                                        stringResource(R.string.retry),
                                        onClick = { reloadDevices() }
                                    )
                                } else if (devices.isEmpty()) Text(stringResource(R.string.ud_devices_empty), fontSize = DsFont.Caption, color = theme.mutedColor)
                                devices.take(3).forEach { d ->
                                    Row(Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                        MrmText(listOfNotNull(d.deviceModel, d.deviceOs).joinToString(" · ").ifBlank { d.hwid.take(10) }, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        d.lastUsedAt?.let { Text(lastSeenText(it, false), fontSize = DsFont.Small, color = theme.mutedColor, maxLines = 1) }
                                    }
                                }
                                if (devices.size > 3) Text(stringResource(R.string.ud_devices_more, devices.size - 3), fontSize = DsFont.Small, color = theme.mutedColor)
                            }
                        }
                    }

                    // ── IPهای آنلاین (فقط با مجوزِ nodes.stats)
                    if (session != null && canNodeStats) {
                        OnlineIpsCard(
                            ips = onlineIps,
                            loading = onlineIpsLoading,
                            nodeNames = nodeNames,
                            onCheck = { loadOnlineIps() },
                            error = onlineIpsError
                        )
                    }

                    // ── تاریخچهٔ گرفتنِ اشتراک
                    if (subUpdates != null || subUpdatesError) {
                        SubscriptionFetchesCard(
                            subUpdates,
                            error = subUpdatesError,
                            onRetry = { loadSubUpdates() }
                        )
                    }

                    currentUser.nextPlan?.let { np ->
                        Column(Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.accentPrimary.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, theme.accentPrimary.copy(0.15f)), DsRadius.Md).padding(DsSpacing.Md), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                                RoundedAppIcon(AppIcon.Template, tint = theme.accentIconColor, size = 11.dp)
                                Text(stringResource(R.string.ud_next_plan), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f))
                                if (session != null && onActivateNextPlan != null && com.mrm.pgmanager.data.AdminAccess.can("users", "activate_next_plan")) Box(Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable(enabled = !nextPlanBusy && !nextPlanUnconfirmed && canEdit && actionsEnabled, role = Role.Button) { nextPlanConfirm = true }.background(theme.primaryBrush).border(BorderStroke(1.dp, theme.primaryEdge), DsRadius.Full).pressScale(0.95f).padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs)) { Text(stringResource(if (nextPlanBusy) R.string.login_step_connecting else R.string.ud_next_plan_activate), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.onPrimary) }
                            }
                            if (nextPlanUnconfirmed) {
                                Text(stringResource(R.string.err_write_unconfirmed), color = theme.dangerTextColor)
                                // Verification path out of the unconfirmed
                                // state: a successful re-fetch clears it
                                // (see refreshUser) instead of the button
                                // staying disabled for good.
                                com.mrm.pgmanager.ui.components.PGSecondaryButton(
                                    stringResource(R.string.ud_next_plan_verify),
                                    onClick = { refreshUser() },
                                    enabled = !refreshInFlight
                                )
                            }
                            Text("${np.dataLimit?.let { formatBytes(it) } ?: unlimitedLabel} · ${(np.expireSeconds ?: 0L) / 86400L}d", fontSize = DsFont.Caption, color = theme.mutedColor)
                        }
                    }

                    if (debtorInfo != null) {
                        Row(
                            Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(DsRadius.Md).clickable(enabled = actionsEnabled, role = Role.Button) { debtConfirm = true }.background(GlassRed.copy(0.06f)).border(BorderStroke(DsBorder.Hairline, GlassRed.copy(0.15f)), DsRadius.Md)
                                .pressScale(0.98f).padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Mid),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                        ) {
                            RoundedAppIcon(AppIcon.Warning, tint = theme.dangerTextColor, size = 14.dp)
                            Text(stringResource(R.string.ud_debt_of, debtorInfo.amount.toString(), debtorInfo.currency), fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.dangerTextColor, modifier = Modifier.weight(1f))
                            RoundedAppIcon(AppIcon.Next, tint = theme.mutedColor, size = 16.dp)
                        }
                    }

                }
            }
        }
    }

    // Keep one window and swap its contents when opening the editor.
    // Guard (edit return / saving veto) is asked exactly once before
    // the exit; onDismissRequest is pure caller removal.
    if (!suspended && !templatePickerOpen && !notesSheetOpen && !qrOpen) {
        UserSheet(state = sheetState, onDismiss = onDismiss, paneTitle = user.username) {
            // Details <-> edit slide inside the one sheet: edit enters from
            // the end side, returning reverses it (direction follows the
            // layout direction). Both states fill the detent height, so
            // the sheet height never jumps; reduce-motion collapses the
            // DsAnim durations to zero (instant swap).
            val layoutDirection = LocalLayoutDirection.current
            AnimatedContent(
                targetState = editOpen,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val endSign = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
                    val dir = if (targetState) endSign else -endSign
                    (slideInHorizontally(DsAnim.enter()) { width -> dir * width / 4 } +
                        fadeIn(DsAnim.enter()))
                        .togetherWith(
                            slideOutHorizontally(DsAnim.exit()) { width -> -dir * width / 5 } +
                                fadeOut(DsAnim.exit())
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "userSheetDetailsEdit"
            ) { editing ->
                Box(Modifier.fillMaxSize()) {
                    if (editing) {
                        UserEditorDialog(initial = currentUser, onDismiss = { editOpen = false }, onSave = onSave,
                            onApplyTemplateToUser = onApplyTemplate,
                            onSaveTemplateAndEdits = onSaveTemplateAndEdits,
                            onRevoked = { updated -> currentUser = updated },
                            session = session, saving = editorSaving, saveError = editorError, saveBlocked = editorSaveBlocked,
                            detailsExit = editorExit, onCloseSheet = { sheetState.closeNow { editOpen = false } })
                    } else {
                        detailsContent()
                    }
                }
            }
        }
    }

    if (templatePickerOpen) {
        LaunchedEffect(Unit) {
            templatesLoading = true; templatesFailed = false
            val result = runCatching { session?.let { PanelApi.userTemplatesForPicker(it) } ?: emptyList() }
            availableTemplates = result.getOrDefault(emptyList()); templatesFailed = result.isFailure; templatesLoading = false
        }
        BulkApplyTemplateDialog(templates = availableTemplates, selectedCount = 1, onDismiss = { if (!editorSaving) templatePickerOpen = false }, onApply = { template, note, resetUsage -> onApplyTemplate?.invoke(template, note, resetUsage) }, isLoading = templatesLoading, loadFailed = templatesFailed, saving = editorSaving, saveError = editorError, saveBlocked = editorSaveBlocked, draftKey = "apply-template:${user.id}")
    }
    if (notesSheetOpen) NotesSheetDialog(note = currentUser.note.orEmpty(), canEdit = canEdit && actionsEnabled, onDismiss = { notesSheetOpen = false }, onEdit = { notesSheetOpen = false; editOpen = true })
    if (qrOpen) SubscriptionQrDialog(user = currentUser, onDismiss = { qrOpen = false })
    if (usageConfirm) ConfirmActionDialog(title = stringResource(R.string.ud_reset_data_title), message = stringResource(R.string.ud_reset_data_msg) + "\n\n" + currentUser.username, onDismiss = { usageConfirm = false }, onConfirm = { usageConfirm = false; if (actionsEnabled) { currentUser = currentUser.copy(usedTraffic = 0L); sheetState.requestClose { onResetUsage() } } })
    if (nextPlanConfirm && session != null && onActivateNextPlan != null) ConfirmActionDialog(
        title = stringResource(R.string.ud_next_plan_activate_title), message = stringResource(R.string.ud_next_plan_activate_msg) + "\n\n" + currentUser.username,
        onDismiss = { nextPlanConfirm = false }, onConfirm = {
            nextPlanConfirm = false
            if (!nextPlanBusy && !nextPlanUnconfirmed && actionsEnabled) {
                nextPlanBusy = true
                val appContext = context.applicationContext
                // Under the owner's single-flight action lock, like every
                // other user mutation — never in this sheet's own scope.
                onActivateNextPlan(currentUser) { result ->
                    nextPlanBusy = false
                    result.onSuccess { fresh ->
                        nextPlanUnconfirmed = false
                        currentUser = fresh
                        onRefreshed?.invoke(fresh)
                    }.onFailure { error ->
                        nextPlanUnconfirmed =
                            com.mrm.pgmanager.utils.ApiErrorMapper.kindOf(error) ==
                                com.mrm.pgmanager.utils.ApiErrorKind.WRITE_UNCONFIRMED
                        com.mrm.pgmanager.ui.feedback.AppFeedback.error(
                            com.mrm.pgmanager.utils.ApiErrorMapper.friendly(appContext, error)
                        )
                        // Verify against the panel right away; a good
                        // re-fetch clears the unconfirmed lock.
                        if (nextPlanUnconfirmed) refreshUser()
                    }
                }
            }
        }
    )
    if (debtConfirm && debtorInfo != null) ConfirmActionDialog(title = stringResource(R.string.ud_debt_clear_title), message = if (session?.let { debtorInfo.canAutoEnable(it.baseUrl, currentUser.id, currentUser.username) } == true) stringResource(R.string.ud_debt_clear_msg_reenable, currentUser.username) else stringResource(R.string.ud_debt_clear_msg, currentUser.username), confirmLabel = stringResource(R.string.ud_debt_clear_action), onDismiss = { debtConfirm = false }, onConfirm = { debtConfirm = false; if (actionsEnabled && onClearDebt?.invoke() == true) sheetState.closeNow() })
    if (expiryConfirm) ResetExpiryDurationDialog(onDismiss = { expiryConfirm = false }, onConfirm = { days -> expiryConfirm = false; if (actionsEnabled) sheetState.requestClose { onResetExpiry(days) } })
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NotesSheetDialog(note: String, canEdit: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val copiedMsg = stringResource(R.string.ud_note_copied)
    val sheetState = rememberAppSheetState()
    AppModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState,
        containerColor = theme.dialogBgColor, contentColor = theme.inkColor, tonalElevation = 0.dp,
        shape = DsRadius.SheetTop,
        dragHandle = { Box(Modifier.fillMaxWidth().padding(top = DsSpacing.Mid, bottom = DsSpacing.Sm), contentAlignment = Alignment.Center) { Box(Modifier.width(36.dp).height(4.dp).clip(DsRadius.Full).background(theme.borderColor)) } },
        paneTitle = stringResource(R.string.ud_note_sheet_title)
    ) {
        Column(Modifier.fillMaxWidth().sheetBottomClearance().padding(bottom = DsSpacing.Md)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Xl, vertical = DsSpacing.Md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                Box(Modifier.size(32.dp).clip(DsRadius.Md).background(theme.accentPrimary.copy(0.12f)), contentAlignment = Alignment.Center) { RoundedAppIcon(AppIcon.Note, tint = theme.accentIconColor, size = 16.dp) }
                Text(stringResource(R.string.ud_note_sheet_title), fontSize = DsFont.Base, fontWeight = FontWeight.ExtraBold, color = theme.inkColor, modifier = Modifier.weight(1f))
                com.mrm.pgmanager.ui.components.PGCloseButton(onClick = { sheetState.requestClose() })
            }
            Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = DsSpacing.Xl).padding(top = DsSpacing.Screen, bottom = DsSpacing.Screen + SheetRubberOvershootMaxDp), verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) {
                androidx.compose.foundation.text.selection.SelectionContainer { Text(note.trim(), fontSize = DsFont.Base, color = theme.inkColor, lineHeight = 20.sp) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Lg), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
                PGSecondaryButton(
                    text = stringResource(R.string.ud_note_copy),
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cb.setPrimaryClip(android.content.ClipData.newPlainText("note", note))
                        com.mrm.pgmanager.ui.feedback.AppFeedback.success(copiedMsg)
                    },
                    modifier = Modifier.weight(1f),
                    icon = AppIcon.Copy
                )
                PGPrimaryButton(
                    text = stringResource(R.string.ud_note_edit), enabled = canEdit,
                    onClick = { sheetState.requestClose { onEdit() } },
                    modifier = Modifier.weight(1f),
                    icon = AppIcon.Edit
                )
            }
        }
    }
}

/** چند ردیفِ آخرِ «گرفتنِ اشتراک» نشان داده می‌شود؛ بقیه با یک خطِ «+N» جمع می‌شود. */
internal const val SUB_FETCH_ROWS = 4

/**
 * کارتِ «IPهای آنلاین» — از تنهٔ [UserDetailsDialog] جدا شد تا مستقل رندر و تست شود.
 *
 * سه تغذیهٔ چگالی نسبت به نسخهٔ قبلی:
 *  ۱) خطِ خلاصه عددِ خامِ اتصال‌ها را می‌نوشت (پنل شمارشِ تجمعی می‌دهد؛ گزارشِ کاربر
 *     «1791007477 connections» بود) → حالا فشرده: «1.79B».
 *  ۲) دکمهٔ «بررسی» از کفِ ۴۰dp به ۳۲dp آمد.
 *  ۳) ردیفِ هر IP به‌جای پخش‌کردنِ فاصله با `weight` روی خودِ آی‌پی، آی‌پی + نامِ نود +
 *     تعداد را کنارِ هم می‌چیند و فقط نامِ نود کشسان است.
 */
@Composable
internal fun OnlineIpsCard(
    ips: List<OnlineIp>?,
    loading: Boolean,
    nodeNames: Map<Int, String>,
    onCheck: () -> Unit,
    initiallyExpanded: Boolean = false,
    /** Load failed: shown as an error with retry, never as "no connections". */
    error: Boolean = false
) {
    val theme = LocalThemeState.current
    // درخواستِ کاربر: این بخش‌ها کارتِ کشویی باشند — پیش‌فرض بسته، با خلاصهٔ یک‌خطی
    // روی ردیفِ هدر که در هر دو حالت دیده می‌شود تا همیشه بدانی چه خبر است.
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val summary = when {
        error -> stringResource(R.string.ud_online_ips_load_failed)
        ips == null -> stringResource(R.string.ud_online_ips_unknown)
        ips.isEmpty() -> stringResource(R.string.ud_online_ips_empty)
        else -> stringResource(
            R.string.ud_ips_summary, ips.size,
            formatCompactCount(ips.sumOf { it.connections.toLong() })
        )
    }
    DetailsSectionCard(
        icon = AppIcon.Wifi,
        title = stringResource(R.string.ud_online_ips),
        summary = summary,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        testTag = "ips_header"
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
            val totalConn = ips?.sumOf { it.connections.toLong() } ?: 0L
            Text(
                when {
                    error -> stringResource(R.string.ud_online_ips_load_failed)
                    ips == null -> stringResource(R.string.ud_online_ips_unknown)
                    ips.isEmpty() -> stringResource(R.string.ud_online_ips_empty)
                    ips.size == 1 -> stringResource(R.string.ud_online_ips_count_one, ips.size, formatCompactCount(totalConn))
                    else -> stringResource(R.string.ud_online_ips_count, ips.size, formatCompactCount(totalConn))
                },
                fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.heightIn(min = 48.dp).clip(DsRadius.Full).clickable(enabled = !loading, role = Role.Button) { onCheck() }
                    .background(theme.accentPrimary.copy(0.10f)).pressScale(0.95f)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Xs),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(if (loading) R.string.ud_checking else R.string.ud_check),
                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.accentTextColor
                )
            }
        }
        ips?.take(6)?.forEach { entry ->
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmText(entry.ip, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
                MrmText(
                    nodeNames[entry.nodeId] ?: stringResource(R.string.st_node_unknown, entry.nodeId),
                    fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // عددِ خامِ پنل می‌تواند میلیاردی باشد («1791007477 conn.») و نامِ نود را
                // له کند؛ همان خطِ خلاصه، فشرده می‌شود.
                Text(stringResource(R.string.ud_connections, formatCompactCount(entry.connections.toLong())), fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1)
            }
        }
        if (ips != null && ips.size > 6) Text(stringResource(R.string.ud_more_items, ips.size - 6), fontSize = DsFont.Caption, color = theme.mutedColor)
    }
}

/**
 * کارتِ کشوییِ بخش‌های جزئیات: هدرِ یکدست (کاشیِ آیکون + عنوان + خلاصه + شورونِ واقعی)
 * و بدنه‌ای که **داخلِ همان کارت**، زیرِ یک جداکنندهٔ مویی، باز می‌شود.
 *
 * قبلاً هدر ردیفی شناور با گلیفِ متنیِ `▴/▾` بود و بدنه کارتِ جداگانه‌ای زیرش —
 * با زبانِ کارتیِ بقیهٔ اپ هم‌خوانی نداشت (گزارشِ کاربر). خلاصه در هر دو حالت روی
 * هدر می‌ماند تا در حالتِ بسته هم بدانی چه خبر است. کلِ هدر لمس‌پذیر است؛ شرحِ
 * دسترس‌پذیری = «عنوان، باز/بستنِ بخش» و اکشنِ لمس را خودِ clickable می‌سازد
 * (نمی‌خواهیم با onClickِ دستی، سمنتیکِ دکمه را خنثی کنیم).
 */
@Composable
private fun DetailsSectionCard(
    icon: AppIcon,
    title: String,
    summary: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalThemeState.current
    val expandLabel = stringResource(R.string.cd_expand)
    val collapseLabel = stringResource(R.string.cd_collapse)
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .pressScale(0.98f)
                .semantics(mergeDescendants = true) {
                    contentDescription = "$title, " + if (expanded) collapseLabel else expandLabel
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = DsSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            Box(
                Modifier.size(30.dp).clip(DsRadius.Sm).background(theme.accentPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(icon, tint = theme.accentIconColor, size = 15.dp)
            }
            Text(title, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = theme.inkColor)
            if (summary != null) {
                Text(
                    summary, fontSize = DsFont.Caption, color = theme.mutedColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 16.dp, modifier = Modifier.dsChevronRotation(expanded))
        }
        DsAccordionContent(expanded = expanded) {
            Column {
                // جداکنندهٔ مویی باکس است، نه HorizontalDivider — همان ضخامتِ DsBorder.Hairline.
                Box(Modifier.fillMaxWidth().padding(horizontal = DsSpacing.Md).height(0.7.dp).background(theme.borderColor))
                Column(
                    Modifier.padding(DsSpacing.Md),
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                ) { content() }
            }
        }
    }
}

/**
 * کارتِ «تاریخچهٔ گرفتنِ اشتراک».
 *
 * قبلاً هر ردیف **دو خط** بود (نامِ کلاینت بالا، آی‌پی زیرش) → هر ردیف ~۳۸dp و پنج ردیف
 * شیت را پر می‌کرد. حالا یک خط است: «کلاینت · آی‌پی … زمان» با حاشیهٔ عمودیِ ۵dp
 * (≈۲۴dp هر ردیف) و از [SUB_FETCH_ROWS] ردیف بیشتر نشان داده نمی‌شود.
 */
@Composable
internal fun SubscriptionFetchesCard(
    list: SubUpdateList?,
    initiallyExpanded: Boolean = false,
    /** Load failed: shown as an error with retry, never as "never fetched". */
    error: Boolean = false,
    onRetry: () -> Unit = {}
) {
    val theme = LocalThemeState.current
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val latest = list?.updates?.firstOrNull()?.createdAt
    val summary = if (error || list == null) {
        stringResource(R.string.ud_sub_updates_load_failed)
    } else if (list.count == 0) {
        stringResource(R.string.ud_sub_updates_empty)
    } else {
        stringResource(
            R.string.ud_fetches_summary, list.count,
            latest?.let { lastSeenShort(it, false).ifBlank { JalaliCalendar.isoToShamsi(it) } } ?: "—"
        )
    }
    DetailsSectionCard(
        icon = AppIcon.Download,
        title = stringResource(R.string.ud_sub_updates),
        summary = summary,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        testTag = "fetches_header"
    ) {
        if (error || list == null) {
            Text(
                stringResource(R.string.ud_sub_updates_load_failed),
                fontSize = DsFont.Caption, fontWeight = FontWeight.Medium, color = theme.dangerTextColor
            )
            com.mrm.pgmanager.ui.components.PGSecondaryButton(
                stringResource(R.string.retry),
                onClick = onRetry
            )
        } else {
        Text(
            if (list.count == 0) stringResource(R.string.ud_sub_updates_empty)
            else stringResource(R.string.ud_sub_updates_count, list.count),
            fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.inkColor
        )
        list.updates.take(SUB_FETCH_ROWS).forEach { u ->
            Row(
                Modifier.fillMaxWidth().clip(DsRadius.Sm).background(theme.searchBgColor)
                    .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm)
                    .testTag("sub_fetch_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                MrmText(
                    u.client.ifBlank { "—" }, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
                u.ip?.let { ip ->
                    MrmText(
                        ip, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, isTechnical = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(Modifier.weight(1f))
                MrmText(
                    lastSeenShort(u.createdAt, false).ifBlank { JalaliCalendar.isoToShamsi(u.createdAt) },
                    fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 1, isTechnical = true
                )
            }
        }
        if (list.updates.size > SUB_FETCH_ROWS) {
            Text(stringResource(R.string.ud_more_items, list.updates.size - SUB_FETCH_ROWS), fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        }
    }
}
