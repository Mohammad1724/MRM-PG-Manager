package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.res.stringResource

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
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsNeutral
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGIconButton
import com.mrm.pgmanager.ui.components.PGStartAlign
import com.mrm.pgmanager.ui.components.PGWrapRow
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.ui.theme.primarySurface
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.pgFieldSurface
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsRadius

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
    val thumbStart by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = com.mrm.pgmanager.ui.designsystem.DsAnim.fast(),
        label = "pgSwitchThumb"
    )
    Box(
        Modifier.width(46.dp).height(26.dp)
            .graphicsLayer { alpha = if (enabled) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha }
            .clip(DsRadius.Full)
            .background(if (checked) theme.accentPrimary else theme.searchBgColor)
            .border(
                BorderStroke(
                    DsBorder.Hairline,
                    if (checked) theme.accentPrimary else theme.controlBorderColor
                ),
                DsRadius.Full
            )
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = thumbStart)
                .size(20.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (checked) Color.White else theme.mutedColor)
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
    onChange: (Boolean) -> Unit
) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // Form-wide gate (busy/write-blocked editors provide LocalFormEnabled=false):
    // a switch must not stay live while every other control is locked.
    val active = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current
    val stateText = stringResource(if (checked) R.string.a11y_switch_on else R.string.a11y_switch_off)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DsRadius.Lg)
            .toggleable(value = checked, enabled = active, role = Role.Switch, onValueChange = { com.mrm.pgmanager.utils.Haptics.tick(context); onChange(it) })
            .semantics { stateDescription = stateText }
            .padding(vertical = DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (active) theme.inkColor else theme.mutedColor)
            if (subtitle != null) Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
        PGSwitch(checked = checked, enabled = active)
    }
}

/** استپر عددی (− / +) به‌جای فیلدهای متنی کوچک؛ سریع و بدون خطای تایپ. */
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
    val decreaseLabel = stringResource(R.string.a11y_decrease_value, label)
    val increaseLabel = stringResource(R.string.a11y_increase_value, label)
    val active = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current
    val canDecrease = active && value > range.first
    val canIncrease = active && value < range.last
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)) {
        Text(label, Modifier.weight(1f), fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = if (active) theme.inkColor else theme.mutedColor)
        Box(
            Modifier.size(48.dp).clip(DsRadius.Sm)
                .background(if (canDecrease) theme.accentPrimary.copy(.18f) else theme.searchBgColor)
                .semantics { contentDescription = decreaseLabel }
                .clickable(enabled = canDecrease) { onChange((value - step).coerceIn(range)) },
            contentAlignment = Alignment.Center
        ) { Text("−", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = if (canDecrease) theme.inkColor else theme.disabledTextColor) }
        Box(
            Modifier.widthIn(min = 66.dp, max = 100.dp).heightIn(min = 40.dp).clip(DsRadius.Sm)
                .background(theme.searchBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Sm)
                .padding(horizontal = DsSpacing.Sm, vertical = DsSpacing.Xs),
            contentAlignment = Alignment.Center
        ) { Text("$value $unit", fontSize = DsFont.Body, fontWeight = FontWeight.Bold, color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Box(
            Modifier.size(48.dp).clip(DsRadius.Sm)
                .background(if (canIncrease) theme.accentPrimary.copy(.18f) else theme.searchBgColor)
                .semantics { contentDescription = increaseLabel }
                .clickable(enabled = canIncrease) { onChange((value + step).coerceIn(range)) },
            contentAlignment = Alignment.Center
        ) { Text("+", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = if (canIncrease) theme.inkColor else theme.disabledTextColor) }
    }
}

/** کنترل سگمنت‌شدهٔ هم‌سبک با تب‌های شناور پایین برنامه (accent + متن تیره روی گزینهٔ فعال). */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    icons: List<AppIcon> = emptyList(),
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(DsRadius.Full)
            .background(theme.searchBgColor.copy(alpha = 0.6f))
            .border(BorderStroke(1.2.dp, theme.borderColor), DsRadius.Full)
            .padding(DsSpacing.Xs)
            .selectableGroup()
            .graphicsLayer(alpha = if (enabled) 1f else 0.55f),
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(DsRadius.Full)
                    .primarySurface(theme, selected, DsRadius.Full, idle = Color.Transparent)
                    .selectable(selected = selected, enabled = enabled && com.mrm.pgmanager.ui.components.LocalFormEnabled.current, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = DsSpacing.Xs, vertical = DsSpacing.Sm),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                    if (icons.getOrNull(index) != null) RoundedAppIcon(icons[index], tint = if (selected) theme.onPrimary else theme.mutedColor, size = 16.dp)
                    Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.ExtraBold, color = if (selected) theme.onPrimary else theme.mutedColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            .padding(DsSpacing.Card),
        verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
    ) {
        Row(
            Modifier.then(
                if (collapsible) Modifier.fillMaxWidth()
                    .heightIn(min = DsComponent.MinTouchTarget)
                    .clickable { expanded = !expanded }
                else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)
        ) {
            Box(Modifier.size(32.dp).clip(DsRadius.Md).background(ac.copy(.12f)), contentAlignment = Alignment.Center) {
                RoundedAppIcon(icon, tint = ac, size = 16.dp)
            }
            Text(title, fontSize = DsFont.Base, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
            if (collapsible) {
                if (!expanded && collapsedSummary != null) {
                    Text(
                        collapsedSummary, fontSize = DsFont.Caption, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                RoundedAppIcon(if (expanded) AppIcon.ChevronUp else AppIcon.ChevronDown, tint = theme.mutedColor, size = 18.dp)
            }
        }
        if (collapsible) {
            androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpacing.Lg)) { content() }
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
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Xl)
            .background(accent.copy(.08f))
            .border(BorderStroke(1.dp, accent.copy(.22f)), DsRadius.Xl)
            .pressScale(0.97f)
            .clickable(onClick = onClick)
            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Lg)
    ) {
        Box(Modifier.size(36.dp).clip(DsRadius.Md).background(accent.copy(.12f)), contentAlignment = Alignment.Center) {
            RoundedAppIcon(icon, tint = accent, size = 18.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = DsFont.BodyLg, fontWeight = FontWeight.Bold, color = theme.inkColor)
            if (subtitle != null) Text(subtitle, fontSize = DsFont.Caption, color = theme.mutedColor)
        }
    }
}

/** ردیف اطلاعات فقط‌خواندنی با قابلیت کپی (آدرس پنل / نام کاربری). */
@Composable
fun SettingsInfoRow(label: String, value: String, copyable: Boolean = false) {
    val theme = LocalThemeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Xl)
            .background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.controlBorderColor), DsRadius.Xl)
            .padding(horizontal = DsSpacing.Lg, vertical = DsSpacing.Mid),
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
                size = 40.dp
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
    focusRequester: FocusRequester? = null
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
        if (leading.isNotEmpty()) Text(leading, color = LocalThemeState.current.mutedColor, fontSize = DsFont.Body)
        com.mrm.pgmanager.ui.components.PGFormInput(
            value = value, onValueChange = onValueChange, label = placeholder, placeholder = placeholder,
            modifier = Modifier.weight(1f).heightIn(min = fieldHeight.coerceAtLeast(48.dp))
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            enabled = enabled, leading = leadingAppIcon,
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
    val bg = if (selected) theme.accentPrimary else if (isDark) DsNeutral.CheckboxBgDark else DsNeutral.SurfaceLight
    val borderCol = if (selected) theme.accentPrimary else if (isDark) DsNeutral.CheckboxBorderDark else DsNeutral.CheckboxBorderLight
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
    val tint = when {
        active -> theme.inkColor
        emphasized -> theme.accentTextColor
        else -> theme.mutedColor
    }
    Box(
        Modifier.heightIn(min = 48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else com.mrm.pgmanager.ui.designsystem.DsGlass.DisabledAlpha }
            .clip(DsRadius.Sm)
            .then(
                when {
                    !enabled -> Modifier
                    isOption -> Modifier.selectable(selected = active, enabled = com.mrm.pgmanager.ui.components.LocalFormEnabled.current, role = Role.RadioButton, onClick = onClick)
                    else -> Modifier.clickable(enabled = com.mrm.pgmanager.ui.components.LocalFormEnabled.current, onClick = onClick)
                }
            )
            .then(if (compact) Modifier.padding(vertical = DsSpacing.Sm) else Modifier)
            .background(
                if (active) theme.accentPrimary.copy(0.16f)
                else if (emphasized) theme.accentPrimary.copy(0.08f)
                else theme.searchBgColor,
                DsRadius.Sm
            )
            .border(
                BorderStroke(
                    DsBorder.Hairline,
                    if (active) theme.accentPrimary.copy(0.45f)
                    else if (emphasized) theme.accentPrimary.copy(0.30f)
                    else theme.borderColor
                ),
                DsRadius.Sm
            )
            .padding(horizontal = DsSpacing.Mid, vertical = if (compact) DsSpacing.Xs else DsSpacing.Md),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Xs)) {
            if (active && isOption) RoundedAppIcon(AppIcon.Check, tint = tint, size = 14.dp)
            Text(
                label,
                fontSize = DsFont.Body,
                fontWeight = if (active || emphasized) FontWeight.SemiBold else FontWeight.Normal,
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
