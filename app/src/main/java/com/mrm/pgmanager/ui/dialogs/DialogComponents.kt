package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.DsAccordionContent
import com.mrm.pgmanager.ui.designsystem.dsChevronRotation

import com.mrm.pgmanager.R

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextDirection
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGIconButton
import com.mrm.pgmanager.ui.components.PGStartAlign
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.dsAnimateColor
import com.mrm.pgmanager.ui.designsystem.rememberSlidingPill
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.pgFieldSurface
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsAccent
import com.mrm.pgmanager.ui.designsystem.WcagContrast
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.indication
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import kotlinx.coroutines.delay

/** رنگ خاکستریِ واضح برای کادرِ کاشی‌ها (تمایز بهتر در حالت روشن/تیره). */
fun tileBorderColor(isDark: Boolean): Color =
    if (isDark) DsNeutral.TileBorderDark else DsNeutral.TileBorderLight

/**
 * سوییچِ هم‌زبان با تم (مرحلهٔ ۲ پولیش) — جایگزینِ Switch استاکِ متریال که هیچ
 * نسبتی با زبانِ بصریِ اپ نداشت. ترک ۴۶×۲۶ با رنگِ چراغ در حالتِ روشن، دستگیرهٔ
 * ۲۰dp با فاصلهٔ هم‌مرکزِ ۳dp از دو سر؛ حرکتِ دستگیره با همان ریتمِ حرکتیِ اپ.
 * فقط چهره است — کلیک و semantics روی ردیفِ والد (toggleable) می‌ماند.
 */
@Composable
fun PGSwitch(checked: Boolean, enabled: Boolean = true) {
    val theme = LocalThemeState.current
    // Thumb travel is a layer translation read in the draw phase,
    // not animated padding: padding animation relayouts the switch
    // (and its row) every frame. Start padding stays fixed at 3dp;
    // translation sign follows layout direction (RTL start = right).
    val thumbTravel = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (checked) 20f else 0f,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.fast(),
        label = "pgSwitchThumb"
    )
    val thumbDirection = if (androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
    Box(
        Modifier.width(46.dp).height(26.dp)
            .graphicsLayer { alpha = if (enabled) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha }
            .clip(DsRadius.Full)
            .background(dsAnimateColor(if (checked) theme.accentPrimary else theme.searchBgColor, "pgSwitchTrack"))
            .border(
                BorderStroke(
                    DsBorder.Hairline,
                    dsAnimateColor(if (checked) theme.accentPrimary else theme.controlBorderColor, "pgSwitchBorder")
                ),
                DsRadius.Full
            )
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = 3.dp)
                .graphicsLayer { translationX = thumbTravel.value.dp.toPx() * thumbDirection }
                .size(20.dp).clip(androidx.compose.foundation.shape.CircleShape)
                // Thumb is a non-text part (3:1), so it stays white on
                // every accent — the navy/black content colour read as a
                // hole in the track, and inverted the on/off brightness.
                .background(dsAnimateColor(if (checked) Color.White else theme.mutedColor, "pgSwitchThumb"))
                .border(BorderStroke(DsBorder.Hairline, Color.Black.copy(alpha = 0.14f)), androidx.compose.foundation.shape.CircleShape)
        )
    }
}

/** ردیف سوئیچ استاندارد تنظیمات: عنوان + توضیح اختیاری + سوییچ. */
@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    divider: Boolean = false,
    onChange: (Boolean) -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // Form-wide gate (busy/write-blocked editors provide LocalFormEnabled=false):
    // a switch must not stay live while every other control is locked.
    val active = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current
    val stateText = stringResource(if (checked) R.string.a11y_switch_on else R.string.a11y_switch_off)
    Column(Modifier.fillMaxWidth()) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
            .toggleable(value = checked, enabled = active, role = Role.Switch, onValueChange = { com.mrm.pgmanager.utils.Haptics.tick(context); onChange(it) })
            .semantics { stateDescription = stateText }
            .padding(vertical = DsSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = if (active) theme.inkColor else theme.mutedColor)
            if (subtitle != null) Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PGSwitch(checked = checked, enabled = active)
    }
    if (divider) Box(Modifier.fillMaxWidth().height(DsBorder.Hairline).background(theme.borderColor))
    }
}

/**
 * استپر عددی (− / +) با ورودی مستقیم و نگه‌داشتن برای شتاب.
 * ضربه = یک گام؛ نگه‌داشتن پس از مکث کوتاه با گام‌های بزرگ‌تر تکرار می‌شود
 * (برای بازه‌های بزرگ مثل ۱..۹۹۹۰۰۰)؛ عدد وسط هم مستقیم قابل تایپ است.
 * مقدار با liveRegion برای TalkBack اعلام می‌شود.
 */
/**
 * Long-press repeat multiplier for [SettingsStepper]. Starts at x1 (the
 * first repeat must be one normal step — starting at x10 turned font
 * 100% into 180% in a single repeat), ramps gradually, and is capped so
 * one repeat never moves more than a tenth of the whole range.
 */
internal fun stepperRepeatMultiplier(repeatIndex: Int, rangeSpan: Int, step: Int): Int {
    val ramp = when {
        repeatIndex < 2 -> 1
        repeatIndex < 4 -> 2
        repeatIndex < 6 -> 5
        repeatIndex < 9 -> 10
        repeatIndex < 12 -> 25
        repeatIndex < 16 -> 50
        repeatIndex < 20 -> 100
        else -> 250
    }
    val safeStep = step.coerceAtLeast(1)
    val maxDelta = maxOf(safeStep, rangeSpan / 10)
    return minOf(ramp, maxOf(1, maxDelta / safeStep))
}

@Composable
fun SettingsStepper(
    label: String,
    value: Int,
    unit: String,
    range: IntRange,
    step: Int = 1,
    enabled: Boolean = true,
    onChange: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    // اعدادِ استپر با زبانِ اپ می‌آیند: در فارسی رقمِ فارسی دیده و اعلام
    // می‌شود، ولی تایپِ هر دو دسته رقم پذیرفته و نرمال می‌شود.
    val isFa = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    fun displayDigits(raw: String) =
        if (isFa) com.mrm.pgmanager.utils.CardText.toPersianDigits(raw) else raw
    val decreaseLabel = stringResource(R.string.a11y_decrease_value, label)
    val increaseLabel = stringResource(R.string.a11y_increase_value, label)
    val active = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current
    val canDecrease = active && value > range.first
    val canIncrease = active && value < range.last
    // آخرین مقدارِ دیده‌شده برای تکرارِ نگه‌داشتن؛ onChange ممکن است از
    // state والد بیاید و در closure کهنه بماند.
    val latestValue = rememberUpdatedState(value)
    val latestOnChange = rememberUpdatedState(onChange)
    val decreaseInteraction = remember { MutableInteractionSource() }
    val increaseInteraction = remember { MutableInteractionSource() }
    val decreasePressed by decreaseInteraction.collectIsPressedAsState()
    val increasePressed by increaseInteraction.collectIsPressedAsState()
    val holdDirection = when {
        decreasePressed && canDecrease -> -1
        increasePressed && canIncrease -> 1
        else -> 0
    }
    var suppressClick by remember { mutableStateOf(false) }
    LaunchedEffect(holdDirection, active) {
        if (holdDirection == 0 || !active) return@LaunchedEffect
        delay(450)
        suppressClick = true
        var repeatIndex = 0
        while (true) {
            val multiplier = stepperRepeatMultiplier(repeatIndex, range.last - range.first, step)
            val next = (latestValue.value + holdDirection * step * multiplier).coerceIn(range)
            if (next == latestValue.value) break
            latestOnChange.value(next)
            repeatIndex++
            delay(120)
        }
    }
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (active) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
    ) {
        Text(label, Modifier.weight(1f), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = if (active) theme.inkColor else theme.mutedColor)
        Box(
            Modifier.size(48.dp)
                .semantics { contentDescription = decreaseLabel; role = Role.Button }
                .clickable(
                    interactionSource = decreaseInteraction, indication = null,
                    enabled = canDecrease
                ) { if (suppressClick) suppressClick = false else onChange((value - step).coerceIn(range)) },
            contentAlignment = Alignment.Center
        ) {
            // 40dp visual inside the 48dp target, like every other control.
            Box(
                Modifier.size(40.dp).clip(DsRadius.Md)
                    .background(if (canDecrease) theme.accentPrimary.copy(.18f) else theme.searchBgColor)
                    .indication(decreaseInteraction, LocalIndication.current),
                contentAlignment = Alignment.Center
            ) { Text("−", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = if (canDecrease) theme.inkColor else theme.mutedColor) }
        }
        // ورودی مستقیم: متن محلی تا تایپ ناقص (خالی/نیمه) مقدار را خراب نکند؛
        // هر عدد کاملِ داخل بازه همان لحظه اعمال و هنگام از دست رفتن فوکوس
        // متن به مقدار واقعی برمی‌گردد.
        var text by remember(value, isFa) { mutableStateOf(displayDigits(value.toString())) }
        var focused by remember { mutableStateOf(false) }
        Row(
            Modifier.widthIn(min = 76.dp, max = 112.dp).heightIn(min = 48.dp)
                .padding(vertical = DsSpacing.Xs)
                .clip(DsRadius.Md)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
                .padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Xs)
                .semantics {
                    stateDescription = if (unit == "%" || unit == "٪")
                        "${displayDigits(value.toString())}$unit"
                    else "${displayDigits(value.toString())} $unit"
                    liveRegion = LiveRegionMode.Polite
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            BasicTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = com.mrm.pgmanager.utils.normalizePersianDigits(raw)
                        .filter { it.isDigit() }.take(7)
                    text = displayDigits(digits)
                    digits.toIntOrNull()?.let { parsed ->
                        if (parsed in range) onChange(parsed)
                    }
                },
                enabled = active,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                keyboardActions = KeyboardActions(onDone = {
                    com.mrm.pgmanager.utils.normalizePersianDigits(text).toIntOrNull()?.let { onChange(it.coerceIn(range)) }
                    text = displayDigits(latestValue.value.toString())
                }),
                textStyle = TextStyle(
                    fontSize = DsFont.Body, fontWeight = FontWeight.Bold,
                    color = if (active) theme.inkColor else theme.mutedColor,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(theme.accentPrimary),
                modifier = Modifier.widthIn(min = 20.dp, max = 64.dp)
                    .onFocusChanged { state ->
                        if (focused && !state.isFocused) {
                            com.mrm.pgmanager.utils.normalizePersianDigits(text).toIntOrNull()?.let { onChange(it.coerceIn(range)) }
                            text = displayDigits(latestValue.value.toString())
                        }
                        focused = state.isFocused
                    }
                    .semantics { contentDescription = label }
            )
            if (unit.isNotBlank()) Text(
                unit, fontSize = DsFont.Caption, fontWeight = FontWeight.Bold,
                color = theme.mutedColor, maxLines = 1,
                // Percent attaches to the number (80% / ۸۰٪), never "80 %".
                modifier = if (unit == "%" || unit == "٪") Modifier
                    else Modifier.padding(start = DsSpacing.Xs)
            )
        }
        Box(
            Modifier.size(48.dp)
                .semantics { contentDescription = increaseLabel; role = Role.Button }
                .clickable(
                    interactionSource = increaseInteraction, indication = null,
                    enabled = canIncrease
                ) { if (suppressClick) suppressClick = false else onChange((value + step).coerceIn(range)) },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(40.dp).clip(DsRadius.Md)
                    .background(if (canIncrease) theme.accentPrimary.copy(.18f) else theme.searchBgColor)
                    .indication(increaseInteraction, LocalIndication.current),
                contentAlignment = Alignment.Center
            ) { Text("+", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = if (canIncrease) theme.inkColor else theme.mutedColor) }
        }
    }
}

/**
 * کنترل سگمنت‌شدهٔ تنظیمات — همان زبانِ PGSegmentedControl/PGTabBar: کانتینرِ
 * Lg با پدینگِ Xs، کپسولِ انتخابِ هم‌مرکز (Lg − Xs)، برچسبِ 12sp SemiBold و
 * محتوای خوانای روی اکسنت (contentOnAccent، AA برای هر چراغ/رنگِ سفارشی).
 * قدِ دیده‌شدهٔ کپسول ۴۰dp داخلِ هدفِ لمسیِ ۴۸dp است. این کنترل انتخابِ
 * تک‌گزینه‌ایِ یک تنظیم است، نه تب؛ پس semantics آن RadioButton است.
 * غیرفعال = همان قراردادِ سراسری: آلفای DsGlass.DisabledAlpha + متنِ muted.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    icons: List<AppIcon> = emptyList(),
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    val active = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current
    // 12sp SemiBold متنِ بزرگِ WCAG نیست؛ محتوای فعال باید AA (4.5:1) باشد،
    // نه قانونِ 3:1 دکمه (onPrimary) که روی چند چراغ زیر AA می‌افتاد.
    val selectedContent = remember(theme.primaryFill) {
        Color(WcagContrast.contentOnAccent(
            theme.primaryFill.toArgb(), DsAccent.OnAccentInk.toArgb()))
    }
    val segmentShape = DsRadius.concentric(12.dp, DsSpacing.Xs)
    val (pill, pillFraction) = rememberSlidingPill(selectedIndex, options.size)
    Row(
        // Disabled alpha FIRST: graphicsLayer only wraps what follows it
        // in the chain, so after background/pill it faded just the labels
        // and a disabled segment still looked fully selected.
        Modifier.fillMaxWidth()
            .graphicsLayer(alpha = if (active) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha)
            .clip(DsRadius.Lg)
            .background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .then(pill.containerModifier(theme.primaryFill, theme.primaryEdge, 12.dp - DsSpacing.Xs, pillFraction))
            // Horizontal only: vertical container padding stacked on the
            // 48dp item target made the control 56dp tall.
            .padding(horizontal = DsSpacing.Xs)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f).heightIn(min = DsComponent.MinTouchTarget)
                    .selectable(selected = selected, enabled = active, interactionSource = interaction, indication = null, role = Role.RadioButton, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = DsSpacing.Xs).heightIn(min = 40.dp)
                        .then(pill.itemModifier(index))
                        .clip(segmentShape)
                        .indication(interaction, LocalIndication.current)
                        .padding(horizontal = DsSpacing.Xs, vertical = DsSpacing.Sm),
                    contentAlignment = Alignment.Center
                ) {
                    val contentColor = dsAnimateColor(
                        if (selected) selectedContent else theme.tertiaryColor, "segmentContent"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                        if (icons.getOrNull(index) != null) RoundedAppIcon(icons[index], tint = contentColor, size = 16.dp)
                        Text(label, fontSize = DsFont.Body, fontWeight = FontWeight.SemiBold, color = contentColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** کارت استاندارد هر بخش تنظیمات؛ همان surface خنثی + border ظریفِ کارت‌های داشبورد.
 *  با `collapsible` سربرگ کلیک‌خور می‌شود و محتوا تا می‌خورد — برای تب‌های
 *  بلندِ تنظیمات (اشتراک‌ها، اعلان‌ها) که اسکرولشان تمامی نداشت.
 *  شعاع و پدینگ از توکن‌های استاندارد کارت است (DsRadius.Lg / DsSpacing.Card)
 *  تا با بقیهٔ کارت‌های اپ (VSectionCard و…) یک زبان داشته باشد؛ سربرگِ تاشو
 *  دست‌کم ۴۸dp قد لمسی دارد و در حالتِ بسته، [collapsedSummary] (اگر داده شود)
 *  مثل DetailsSectionCard پیش از شورون و هم‌تراز با انتهای ردیف دیده می‌شود. */
@Composable
fun SettingsCard(
    title: String,
    icon: AppIcon,
    accent: Color? = null,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    collapsedSummary: String? = null,
    content: @Composable () -> Unit
) {
    val theme = LocalThemeState.current
    val ac = accent ?: theme.accentPrimary
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(
        Modifier.fillMaxWidth().clip(DsRadius.Lg)
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Lg)
            .padding(horizontal = DsSpacing.Card, vertical = DsSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        val toggleLabel = stringResource(if (expanded) R.string.cd_collapse else R.string.cd_expand)
        val stateLabel = stringResource(if (expanded) R.string.a11y_expanded else R.string.a11y_collapsed)
        Row(
            Modifier.then(
                if (collapsible) Modifier.fillMaxWidth()
                    .heightIn(min = DsComponent.MinTouchTarget)
                    .semantics(mergeDescendants = true) { stateDescription = stateLabel }
                    .clickable(onClickLabel = toggleLabel, role = Role.Button) { expanded = !expanded }
                else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            // چیپِ آیکون: اکسنتِ خام روی تمِ روشن زیر AA است (طلایی 1.45)؛
            // پیش‌فرض accentTextColor و برای اکسنتِ معنایی (قرمز/کهربایی)
            // همان فام تا AA روی پس‌زمینهٔ چیپ تیره/روشن می‌شود.
            val chipBg = ac.copy(.12f).compositeOver(theme.cardSurfaceColor)
            val chipTint = if (accent == null) theme.accentTextColor
                else Color(WcagContrast.forTextOn(ac.toArgb(), chipBg.toArgb()))
            Box(Modifier.size(28.dp).clip(DsRadius.Sm).background(chipBg), contentAlignment = Alignment.Center) {
                RoundedAppIcon(icon, tint = chipTint, size = 15.dp)
            }
            Text(title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor, modifier = Modifier.semantics { heading() })
            if (collapsible) {
                if (collapsedSummary != null) {
                    // Summary fades/shrinks out as the section opens
                    // instead of swapping with a spacer in one frame;
                    // while leaving it is out of header semantics.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !expanded,
                        modifier = Modifier.weight(1f),
                        enter = androidx.compose.animation.fadeIn(DsAnim.enter()) +
                            androidx.compose.animation.expandHorizontally(DsAnim.enter()),
                        exit = androidx.compose.animation.fadeOut(DsAnim.exit()) +
                            androidx.compose.animation.shrinkHorizontally(DsAnim.exit())
                    ) {
                        Text(
                            collapsedSummary, fontSize = DsFont.Caption, color = theme.mutedColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth().dsLeavingBlock(expanded)
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                RoundedAppIcon(AppIcon.ChevronDown, tint = theme.mutedColor, size = 18.dp, modifier = Modifier.dsChevronRotation(expanded))
            }
        }
        if (collapsible) {
            DsAccordionContent(expanded = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)) { content() }
            }
        } else {
            content()
        }
    }
}

/** ردیف اکشن رنگی با آیکون (خروج از حساب، بازنشانی و ...). */
@Composable
fun SettingsActionRow(
    title: String,
    subtitle: String? = null,
    icon: AppIcon,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Md)
            .graphicsLayer(alpha = if (enabled) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha)
            .background(accent.copy(.08f))
            .border(BorderStroke(1.dp, accent.copy(.22f)), DsRadius.Md)
            .pressScale(0.97f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        val chipBg = accent.copy(.12f).compositeOver(theme.cardSurfaceColor)
        Box(Modifier.size(32.dp).clip(DsRadius.Sm).background(chipBg), contentAlignment = Alignment.Center) {
            RoundedAppIcon(icon, tint = Color(WcagContrast.forTextOn(accent.toArgb(), chipBg.toArgb())), size = 16.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor)
            if (subtitle != null) Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** ردیف اطلاعات فقط‌خواندنی با قابلیت کپی (آدرس پنل / نام کاربری). */
@Composable
fun SettingsInfoRow(label: String, value: String, copyable: Boolean = false) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Md)
            .background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Md)
            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DsSpacing.Xxs)) {
            Text(label, fontSize = DsFont.Caption, color = theme.mutedColor, fontWeight = FontWeight.Bold)
            MrmText(value, fontSize = DsFont.Body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, isTechnical = true)
        }
        if (copyable) {
            PGIconButton(
                icon = { RoundedAppIcon(AppIcon.Copy, tint = theme.inkColor, size = 16.dp) },
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
                    com.mrm.pgmanager.ui.feedback.AppFeedback.success(context.getString(R.string.copied))
                },
                size = 48.dp,
                contentDescription = stringResource(R.string.a11y_copy_value, label)
            )
        }
    }
}

/** فیلد متنی کوچک کپسولی مخصوص دیالوگ‌ها. */
internal fun compactFieldVisualTransformation(keyboardType: KeyboardType): VisualTransformation =
    if (keyboardType == KeyboardType.Password || keyboardType == KeyboardType.NumberPassword)
        PasswordVisualTransformation() else VisualTransformation.None

@Composable
fun CompactGlassField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Number,
    leading: String = "",
    leadingAppIcon: AppIcon? = null,
    fieldHeight: androidx.compose.ui.unit.Dp = 48.dp,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    // پیشوندِ نام و رمز مقدارِ لاتین‌اند؛ در چیدمانِ راست‌به‌چپ هم متنِ
    // ورودی چپ‌به‌راست و چپ‌چین می‌ماند تا ترتیبِ نویسه‌ها نپرد.
    forceLtrText: Boolean = false,
    // Field name for TalkBack when the placeholder is only a hint.
    // Last parameter: positional callers pass modifier/keyboardType.
    label: String = placeholder
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        if (leading.isNotEmpty()) Text(leading, color = LocalThemeState.current.mutedColor, fontSize = DsFont.Body)
        com.mrm.pgmanager.ui.components.PGFormInput(
            value = value,
            // Persian/Arabic digits typed on a numeric keyboard are accepted
            // and normalised, never parsed as "not a number" downstream.
            onValueChange = { next ->
                onValueChange(
                    if (keyboardType == KeyboardType.Number || keyboardType == KeyboardType.Decimal ||
                        keyboardType == KeyboardType.NumberPassword || keyboardType == KeyboardType.Phone
                    ) com.mrm.pgmanager.utils.normalizePersianDigits(next) else next
                )
            },
            label = label, placeholder = placeholder,
            modifier = Modifier.weight(1f).heightIn(min = fieldHeight.coerceAtLeast(48.dp))
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            enabled = enabled, leading = leadingAppIcon,
            textStyle = if (forceLtrText) TextStyle(
                fontSize = DsFont.Base, lineHeight = 20.sp,
                textDirection = TextDirection.Ltr, textAlign = TextAlign.Left
            ) else TextStyle(fontSize = DsFont.Base, lineHeight = 20.sp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = compactFieldVisualTransformation(keyboardType)
        )
    }
}

/**
 * ظاهرِ مربعِ چک‌باکسِ اپ (۱۸dp با تیکِ متحرک) بدونِ رفتارِ لمسی — برای
 * ردیف‌هایی که خودشان toggleable اند و چک‌باکس فقط نمایشِ وضعیت است
 * (ردیف‌های ALPN و وضعیتِ کاربر در ادیتورِ هاست) تا به‌جای چک‌باکسِ خامِ
 * متریال، همان مربعِ خودِ اپ دیده شود.
 */
@Composable
fun CheckboxGlyph(selected: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalThemeState.current
    val isDark = theme.isDark
    val bg = dsAnimateColor(
        if (selected) theme.accentPrimary else if (isDark) DsNeutral.CheckboxBgDark else DsNeutral.SurfaceLight,
        "checkboxBackground"
    )
    val borderCol = dsAnimateColor(
        if (selected) theme.accentPrimary else if (isDark) DsNeutral.CheckboxBorderDark else DsNeutral.CheckboxBorderLight,
        "checkboxBorder"
    )
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(DsRadius.Xs)
            .background(bg)
            .border(BorderStroke(DsBorder.Hairline, borderCol), DsRadius.Xs),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = selected,
            enter = androidx.compose.animation.scaleIn(DsAnim.bouncy()) + androidx.compose.animation.fadeIn(DsAnim.fast()),
            exit = androidx.compose.animation.scaleOut(DsAnim.exit()) + androidx.compose.animation.fadeOut(DsAnim.exit())
        ) {
            // تیک با Canvas رسم می‌شود تا به baseline فونت وابسته نباشد و دقیقاً وسط مربع بماند.
            Canvas(Modifier.fillMaxSize()) {
                val stroke = Stroke(width = size.minDimension * .14f, cap = StrokeCap.Round)
                drawLine(
                    color = theme.onPrimary,
                    start = Offset(size.width * .23f, size.height * .52f),
                    end = Offset(size.width * .43f, size.height * .71f),
                    strokeWidth = stroke.width,
                    cap = stroke.cap
                )
                drawLine(
                    color = theme.onPrimary,
                    start = Offset(size.width * .43f, size.height * .71f),
                    end = Offset(size.width * .78f, size.height * .30f),
                    strokeWidth = stroke.width,
                    cap = stroke.cap
                )
            }
        }
    }
}

@Composable
fun CheckboxIcon(
    selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, itemName: String? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // A bare "Select" repeated down a list tells TalkBack users nothing;
    // name the item whenever the caller knows it.
    val selectLabel = if (itemName.isNullOrBlank()) stringResource(R.string.cd_select)
        else stringResource(R.string.cd_select_item, itemName)
    val unselectLabel = if (itemName.isNullOrBlank()) stringResource(R.string.cd_unselect)
        else stringResource(R.string.cd_unselect_item, itemName)
    Box(
        // کادرِ لمس/چیدمان: قبلاً `padding(11.dp)` بود → ۴۰dp ظرف برای یک مربعِ ۱۸dp.
        // آن ۴۰dp در ردیفِ کاربران *بلندترین* فرزند بود و ارتفاعِ ردیف را به ۶۴dp
        // می‌رساند (۴۰ محتوا + ۲۴ حاشیهٔ کارت) و ۲۲dp هم عرض می‌خورد.
        // حالا ۶dp → ظرفِ ۳۰dp؛ ظاهرِ مربع همان ۱۸dp (داخلِ CheckboxGlyph) و
        // ناحیهٔ لمس را Compose خودکار تا ۴۸dp گسترش می‌دهد (قفلِ HitAreaTest).
        // toggleable پیش از padding است تا کلِ ظرفِ ۳۰dp (نه فقط مربعِ ۱۸dp)
        // هدفِ لمسی/سمنتیک باشد؛ Compose ناحیهٔ لمس را تا ۴۸dp گسترش می‌دهد
        // ولی چیدمان همان ۳۰dp فشرده می‌ماند (قفلِ MicroRowLayoutTest).
        modifier = modifier
            // گیتِ LocalFormEnabled از خطِ اصلی: وقتی فرم در حالِ ذخیره است،
            // چک‌باکس هم مثلِ بقیهٔ کنترل‌های فرم غیرفعال می‌شود.
            .toggleable(value = selected, enabled = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current, role = Role.Checkbox, onValueChange = {
                com.mrm.pgmanager.utils.Haptics.tick(context)
                onToggle()
            })
            .semantics { contentDescription = if (selected) unselectLabel else selectLabel }
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        CheckboxGlyph(selected)
    }
}

/** سقفِ چیپ‌هایِ نمایش‌داده‌شده در حالتِ جمع‌شده؛ بقیه پشتِ «+N دیگر» می‌مانند. */
private const val CHIP_SELECTOR_VISIBLE_LIMIT = 11

/**
 * ردیفی از چیپ‌های تک‌انتخابی — برای enumهای کوتاهِ پنل (استراتژیِ ریست، امنیتِ
 * هاست، تگِ inbound، فیلترِ لاگ…). از صفحهٔ قالب‌ها به اینجا منتقل شد چون فرمِ
 * کاربر هم لازمش داشت و آنجا `private` بود.
 *
 * توجه: `values` و `labels` باید هم‌اندازه باشند؛ `labels` فقط برای نمایش است و
 * `values` چیزی که به پنل می‌رود (برای inbound tag مقدارِ تهی = «خودکار»).
 * حداکثر [CHIP_SELECTOR_VISIBLE_LIMIT] چیپ دیده می‌شود و اگر انتخابِ فعلی بیرونِ
 * این حد باشد جای آخرین چیپ را می‌گیرد، پس وضعیتِ انتخاب‌شده هرگز پنهان نمی‌ماند.
 * با `enabled = false` (فرمِ فقط‌خواندنی) چیپ‌ها کم‌نور و بدونِ کلیک و
 * سمنتیکِ انتخاب‌اند؛ صدا‌کننده لازم نیست لمس‌ها را خودش ببلعد.
 */
@Composable
fun ChipSelector(
    values: List<String>,
    labels: List<String>,
    selected: String?,
    enabled: Boolean = true,
    compact: Boolean = false,
    onSelect: (String) -> Unit
) {
    // قبلاً یک Row + horizontalScroll بود: چیپِ آخر نصفه در نیمه بریده می‌شد و هیچ
    // نشانه‌ای نبود که «ادامه دارد» — گزارشِ کاربر: «اسکرول افقی اصلاً جالب نیست».
    // حالا چیپ‌ها در عرضِ موجود می‌شکنند (PGWrapRow) و لیستِ بلند یک «+N دیگر»
    // می‌گیرد که همان‌جا باز می‌شود؛ نه دیالوگ تازه، نه پنجرهٔ بی‌قرار در تست.
    var expanded by remember(values) { mutableStateOf(false) }
    val selectedIndex = values.indexOf(selected)
    val visible: List<Int> = when {
        expanded || values.size <= CHIP_SELECTOR_VISIBLE_LIMIT -> values.indices.toList()
        selectedIndex >= CHIP_SELECTOR_VISIBLE_LIMIT ->
            (0 until CHIP_SELECTOR_VISIBLE_LIMIT - 1).toList() + selectedIndex
        else -> (0 until CHIP_SELECTOR_VISIBLE_LIMIT).toList()
    }
    val hiddenCount = values.size - visible.size
    PGWrapRow(modifier = if (enabled) Modifier.selectableGroup() else Modifier, horizontalGap = DsSpacing.Sm, verticalGap = DsSpacing.Xs) {
        visible.forEach { i ->
            ChipSelectorItem(
                label = labels.getOrElse(i) { values[i] },
                active = values[i] == selected,
                enabled = enabled,
                compact = compact,
                onClick = { onSelect(values[i]) }
            )
        }
        if (hiddenCount > 0) {
            ChipSelectorItem(
                label = stringResource(R.string.chip_more_fmt, hiddenCount),
                active = false,
                emphasized = true,
                isOption = false,
                enabled = enabled,
                compact = compact,
                onClick = { expanded = true }
            )
        }
        if (expanded && values.size > CHIP_SELECTOR_VISIBLE_LIMIT) {
            ChipSelectorItem(
                label = stringResource(R.string.chip_show_less),
                active = false,
                isOption = false,
                enabled = enabled,
                compact = compact,
                onClick = { expanded = false }
            )
        }
    }
}

/**
 * A selectable chip; expansion actions remain ordinary buttons.
 * When [enabled] is false (read-only form) the chip is dimmed and carries no
 * click/selectable semantics at all — it is plain text for TalkBack, not a
 * dead radio button. The form-wide LocalFormEnabled gate still applies on
 * top when enabled.
 */
@Composable
private fun ChipSelectorItem(
    label: String,
    active: Boolean,
    emphasized: Boolean = false,
    isOption: Boolean = true,
    enabled: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val tint = dsAnimateColor(
        when {
            active -> theme.inkColor
            emphasized -> theme.accentTextColor
            else -> theme.mutedColor
        }, "chipSelectorContent"
    )
    val chipBackground = dsAnimateColor(
        if (active) theme.accentPrimary.copy(0.16f)
        else if (emphasized) theme.accentPrimary.copy(0.08f)
        else theme.searchBgColor, "chipSelectorBackground"
    )
    val chipBorder = dsAnimateColor(
        if (active) theme.accentPrimary.copy(0.45f)
        else if (emphasized) theme.accentPrimary.copy(0.30f)
        else theme.borderColor, "chipSelectorBorder"
    )
    // The check slot is always reserved for options (alpha only), so
    // selecting a chip never widens it and pushes its neighbours.
    val checkAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active && isOption) 1f else 0f,
        animationSpec = DsAnim.quick(), label = "chipSelectorCheck"
    )
    Box(
        Modifier.heightIn(min = 48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha }
            .clip(DsRadius.Sm)
            .then(
                when {
                    !enabled -> Modifier
                    isOption -> Modifier.selectable(selected = active, enabled = com.mrm.pgmanager.ui.components.LocalFormEnabled.current, role = Role.RadioButton, onClick = onClick)
                    else -> Modifier.clickable(enabled = com.mrm.pgmanager.ui.components.LocalFormEnabled.current, role = Role.Button, onClick = onClick)
                }
            )
            .then(if (compact) Modifier.padding(vertical = DsSpacing.Sm) else Modifier)
            .background(chipBackground, DsRadius.Sm)
            .border(BorderStroke(DsBorder.Hairline, chipBorder), DsRadius.Sm)
            .padding(horizontal = DsSpacing.Mid, vertical = if (compact) DsSpacing.Xs else DsSpacing.Md),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            if (isOption) RoundedAppIcon(
                AppIcon.Check, tint = tint, size = 14.dp,
                modifier = Modifier.graphicsLayer { alpha = checkAlpha }
            )
            Text(
                label,
                fontSize = DsFont.Body,
                // Always SemiBold so selection cannot change chip width.
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = PGStartAlign()
            )
        }
    }
}

/**
 * عنوانِ پنجره/شیت برای صفحه‌خوان (فاز ۷.۲).
 *
 * بدونِ `paneTitle`، TalkBack هنگامِ باز شدنِ یک شیت فقط می‌گوید «جعبه» و کاربر
 * باید کلِ محتوا را پیمایش کند تا بفهمد کجاست. با آن، نامِ پنجره یک بار اعلام
 * می‌شود و هر عنصر یک برچسبِ مکان دارد.
 */
fun Modifier.paneTitle(text: String): Modifier = this.semantics { paneTitle = text }
