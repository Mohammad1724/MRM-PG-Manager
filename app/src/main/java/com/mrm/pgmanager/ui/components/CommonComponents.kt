package com.mrm.pgmanager.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mrm.pgmanager.ui.designsystem.AppDropdownMenu
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.ui.theme.GlassRed
import com.mrm.pgmanager.ui.theme.GlassGreen
import com.mrm.pgmanager.ui.theme.GlassAmber
import com.mrm.pgmanager.ui.theme.LocalThemeState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.ripple
import androidx.compose.ui.res.stringResource
import com.mrm.pgmanager.R
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.DsAnim
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsComponent
import com.mrm.pgmanager.ui.designsystem.DsElevation
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsGlass
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.designsystem.WcagContrast

@Composable
fun AppLogo(modifier: Modifier = Modifier, height: Dp = 24.dp) {
    val context = LocalContext.current
    val resId = remember(context) {
        var id = context.resources.getIdentifier("ic_launcher", "drawable", context.packageName)
        if (id == 0) id = context.resources.getIdentifier("logo_mrm", "drawable", context.packageName)
        id
    }
    if (resId != 0) {
        Image(
            painter = painterResource(id = resId),
            contentDescription = "MRM Logo",
            contentScale = ContentScale.Fit,
            modifier = modifier.height(height).widthIn(max = height * 3.2f)
        )
    } else {
        val theme = LocalThemeState.current
        Box(
            modifier = modifier.height(height).widthIn(max = height * 2.8f)
                .clip(RoundedCornerShape(height / 3.2f))
                .background(Brush.linearGradient(listOf(theme.accentPrimary, theme.accentLight)))
                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)), RoundedCornerShape(height / 3.2f))
                .padding(horizontal = DsSpacing.Mid),
            contentAlignment = Alignment.Center
        ) {
            Text("MRM", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (height.value * 0.45f).sp)
        }
    }
}

@Composable
fun PasswordEyeIcon(visible: Boolean) {
    val theme = LocalThemeState.current
    val eyeLabel = stringResource(if (visible) R.string.cc_hide_password else R.string.cc_show_password)
    Canvas(modifier = Modifier.size(20.dp).semantics { contentDescription = eyeLabel }) {
        val w = size.width; val h = size.height
        drawOval(color = theme.inkColor, topLeft = Offset(1f, h * 0.22f), size = Size(w - 2f, h * 0.56f), style = Stroke(width = 2.2f))
        drawCircle(color = if (visible) theme.accentPrimary else theme.inkColor, radius = if (visible) w * 0.20f else w * 0.14f, center = Offset(w * 0.5f, h * 0.5f))
        if (!visible) drawLine(color = theme.accentPrimary, start = Offset(w * 0.10f, h * 0.90f), end = Offset(w * 0.90f, h * 0.10f), strokeWidth = 2.8f)
    }
}

// === MRM Premium UI Components (2026 Edition) ===

@Composable
fun PGIconButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isRed: Boolean = false,
    size: Dp = DsComponent.MinTouchTarget,
    contentDescription: String? = null
) {
    val theme = LocalThemeState.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.90f else 1.0f,
        animationSpec = DsAnim.snappy(),
        label = "iconScale"
    )
    val shape = DsRadius.Md
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer(scaleX = scale, scaleY = scale, alpha = if (enabled) 1f else DsGlass.DisabledAlpha)
            .shadow(
                elevation = if (!isPressed) DsElevation.Low.ambient.dp else 0.dp,
                shape = shape,
                ambientColor = if (isRed) GlassRed.copy(0.25f) else theme.accentPrimary.copy(0.18f),
                spotColor = if (isRed) GlassRed.copy(0.30f) else theme.accentPrimary.copy(0.22f)
            )
            .clip(shape)
            .background(if (isRed) GlassRed.copy(0.14f) else theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, if (isRed) GlassRed else theme.controlBorderColor), shape)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .clickable(interactionSource = interactionSource, indication = ripple(bounded = true, radius = size), enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { icon() }
}

/** Shared floating action button with a solid accent and restrained elevation. */
@Composable
fun MrmFab(
    icon: AppIcon,
    contentDescription: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressFactor by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = DsAnim.snappy(),
        label = "fabPress"
    )
    // ورودِ اول با فنرِ سرزنده؛ محو/ظهورِ هنگامِ اسکرول با tween کوتاه تا با هر
    // اسکرول «نپرد».
    var introduced by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { introduced = true }
    val shown by animateFloatAsState(
        targetValue = if (visible && introduced) 1f else 0f,
        animationSpec = when {
            !visible -> DsAnim.exit()
            !introduced -> DsAnim.bouncy()
            else -> DsAnim.enter()
        },
        label = "fabShown"
    )
    val animatedModifier = modifier
        .size(if (compact) 48.dp else 56.dp)
        .graphicsLayer {
            scaleX = pressFactor * shown
            scaleY = pressFactor * shown
            alpha = shown
        }
    if (compact) {
        Box(
            animatedModifier.semantics { this.contentDescription = contentDescription }
                .clickable(enabled = visible, interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(44.dp).testTag("compact_fab_visual")
                    .shadow(elevation = if (pressed) 1.dp else 3.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape).background(theme.primaryFill)
                    .border(BorderStroke(1.dp, theme.primaryEdge), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                RoundedAppIcon(icon, tint = theme.onPrimary, size = 20.dp, modifier = Modifier.testTag("compact_fab_icon"))
            }
        }
    } else {
        Box(
            animatedModifier
                .shadow(elevation = if (pressed) 1.dp else 3.dp, shape = CircleShape, clip = false)
                .clip(CircleShape).background(theme.primaryFill)
                .border(BorderStroke(1.dp, theme.primaryEdge), CircleShape)
                .semantics { this.contentDescription = contentDescription }
                .clickable(enabled = visible, interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            RoundedAppIcon(icon, tint = theme.onPrimary, size = 24.dp)
        }
    }
}

sealed class MrmButtonStyle {
    object Primary : MrmButtonStyle()
    object Secondary : MrmButtonStyle()
    object Danger : MrmButtonStyle()
    object Glass : MrmButtonStyle()
}

/**
 * Shared button engine. Screens use the PG button family instead of calling this directly.
 * Controls have a minimum touch target and can grow when labels use larger fonts.
 */
@Composable
fun MrmButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: AppIcon? = null,
    style: MrmButtonStyle = MrmButtonStyle.Primary,
    compact: Boolean = false,
    adorned: Boolean = true
) {
    val theme = LocalThemeState.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val active = enabled && !loading

    val scale by animateFloatAsState(
        targetValue = if (isPressed && active) 0.96f else 1.0f,
        animationSpec = DsAnim.snappy(),
        label = "btnScale"
    )

    val shape = DsRadius.Full
    val isPrimary = style == MrmButtonStyle.Primary
    val dangerSurface = remember(theme.cardSurfaceColor) { GlassRed.copy(alpha = 0.12f).compositeOver(theme.cardSurfaceColor) }
    val dangerContent = remember(dangerSurface) { Color(WcagContrast.forTextOn(GlassRed.toArgb(), dangerSurface.toArgb())) }
    // حالتِ غیرفعالِ «عمدی» (مرحلهٔ ۱ پولیش): سطحِ خنثی + متنِ muted + بوردرِ مویی،
    // با آلفای کامل. قانونِ قبلی کلِ دکمه را با آلفای ۵۰٪ محو می‌کرد و روی تمِ
    // روشن «سبزِ نعناییِ مرده» می‌ساخت — شبیهِ رندرِ خراب، نه غیرفعال.
    val disabledTriple = Triple(
        Brush.verticalGradient(listOf(theme.searchBgColor, theme.searchBgColor)),
        theme.mutedColor,
        BorderStroke(DsBorder.Hairline, theme.borderColor)
    )
    val (backgroundBrush, contentColor, borderStroke) = if (!enabled) disabledTriple else when (style) {
        MrmButtonStyle.Primary -> Triple(
            theme.primaryBrush,
            theme.onPrimary,
            BorderStroke(1.dp, theme.primaryEdge)
        )
        MrmButtonStyle.Secondary -> Triple(
            Brush.verticalGradient(listOf(theme.searchBgColor.copy(0.7f), theme.searchBgColor.copy(0.4f))),
            theme.inkColor,
            BorderStroke(DsBorder.Hairline, theme.controlBorderColor)
        )
        MrmButtonStyle.Danger -> Triple(
            Brush.verticalGradient(listOf(dangerSurface, dangerSurface)),
            dangerContent,
            BorderStroke(DsBorder.Default, dangerContent.copy(0.38f))
        )
        MrmButtonStyle.Glass -> Triple(
            Brush.verticalGradient(listOf(Color.White.copy(0.14f), Color.White.copy(0.04f))),
            theme.inkColor,
            BorderStroke(DsBorder.Default, Color.White.copy(0.22f))
        )
    }

    val height = if (compact) DsComponent.ButtonCompact else DsComponent.Button
    // سکه باید با قدِ دکمه متناسب باشد؛ ۲۲/۲۸ قبلی روی دکمهٔ ۴۸dp گم می‌شد (بازخوردِ کاربر).
    val coinSize = if (compact) 26.dp else 34.dp
    val chevronSize = if (compact) 14.dp else 18.dp
    // واریانتِ «ساده» (adorned = false) برای اکشن‌های فرمی (ذخیره/تأیید): بدونِ سکه
    // و شورون — آن زبان برای اکشن‌های اصلی/ناوبری است؛ روی دکمهٔ فرم، سکهٔ تیک
    // معنای غلط می‌داد و متن را از مرکزِ اپتیکال دور می‌کرد (ممیزیِ مرحلهٔ ۲).
    val showCoin = isPrimary && adorned && (icon != null || loading)
    Box(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .heightIn(min = height)
            .clip(shape)
            .background(backgroundBrush)
            .border(borderStroke, shape)
            .clickable(interactionSource = interactionSource, indication = ripple(color = contentColor.copy(DsGlass.RippleContentAlpha), bounded = true), enabled = active, onClick = onClick)
            .padding(
                horizontal = if (showCoin) DsSpacing.Sm else if (compact) DsSpacing.Screen else DsSpacing.Xxl,
                vertical = DsSpacing.Sm
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showCoin) {
            // چیدمانِ مرجع: سکه چسبیده به ابتدا، فلش چسبیده به انتها، متن وسط.
            // عمداً Row+weight نیست: در دکمه‌ای که عرضِ ثابت ندارد (wrap) weight به
            // صفر می‌رسد و متن ناپدید می‌شود؛ Box با padding هم wrap را درست
            // درمی‌آورد و هم لبه‌ها را می‌چسباند.
            Box(
                Modifier.align(Alignment.CenterStart).size(coinSize).clip(CircleShape)
                    .background(Color.White.copy(alpha = DsGlass.CoinFillAlpha))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = DsGlass.CoinEdgeAlpha)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    MrmBusyIndicator(color = contentColor, size = coinSize - 9.dp, strokeWidth = 2.dp)
                } else if (icon != null) {
                    RoundedAppIcon(icon, tint = contentColor, size = if (compact) DsComponent.IconSm else DsComponent.IconMd)
                }
            }
            Text(
                text = text,
                color = contentColor,
                fontWeight = DsFont.Bold,
                fontSize = if (compact) 12.sp else 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                // متن بینِ سکه و فلش وسط‌چین می‌شود (نه وسطِ کلِ کپسول) — مثلِ مرجع.
                modifier = Modifier.align(Alignment.Center).padding(start = coinSize + DsSpacing.Sm, end = chevronSize + DsSpacing.Md)
            )
            // فلشِ انتهای کپسول (آیکونِ AutoMirrored — در RTL خودکار برعکس می‌شود).
            RoundedAppIcon(
                AppIcon.Next,
                tint = contentColor.copy(alpha = DsGlass.ChevronAlpha),
                size = chevronSize,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = if (compact) DsSpacing.Xs else DsSpacing.Sm)
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (loading) {
                    MrmBusyIndicator(color = contentColor, size = DsComponent.IconMd, strokeWidth = 2.5.dp)
                } else {
                    if (icon != null) {
                        RoundedAppIcon(icon, tint = contentColor, size = if (compact) DsComponent.IconSm else DsComponent.IconMd)
                        Spacer(Modifier.width(DsSpacing.Md))
                    }
                    Text(
                        text = text,
                        color = contentColor,
                        fontWeight = DsFont.Bold,
                        fontSize = if (compact) 12.sp else 14.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// === Text handling for RTL/LTR consistency ===

@Composable
fun MrmText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    isTechnical: Boolean = false // Usernames, URLs, Tokens, etc.
) {
    val theme = LocalThemeState.current
    val finalColor = if (color == Color.Unspecified) theme.inkColor else color
    
    val direction = if (isTechnical) androidx.compose.ui.text.style.TextDirection.Ltr else androidx.compose.ui.text.style.TextDirection.Content
    
    Text(
        text = text,
        modifier = modifier,
        color = finalColor,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        overflow = overflow,
        maxLines = maxLines,
        style = androidx.compose.ui.text.TextStyle(
            textDirection = direction
        )
    )
}

@Composable
fun TechnicalContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
        Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
            content()
        }
    }
}

@Composable
fun BulkActionsBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onResetUsage: () -> Unit,
    onDisable: () -> Unit,
    onEnable: () -> Unit,
    onApplyTemplate: () -> Unit,
    onSelectAll: () -> Unit = {},
    /** وقتی همهٔ ردیف‌های بارگذاری‌شده انتخاب‌اند، دکمهٔ «همه» به «هیچ‌کدام» برمی‌گردد (توگلِ انتخاب). */
    allSelected: Boolean = false,
    onExport: () -> Unit = {},
    onGroupAdd: () -> Unit = {},
    onGroupRemove: () -> Unit = {},
    onAddDays: () -> Unit = {},
    onAddData: () -> Unit = {},
    onRevokeSubs: () -> Unit = {},
    /**
     * نمایشِ اکشن‌های «افزودن زمان/حجم» — پنل برای این دو `scope_all` می‌خواهد
     * (`require_scope_all("users","update")`)، پس برای ادمینِ محدود به کاربرانِ
     * خودش این آیتم‌ها **پنهان** می‌شوند تا به ۴۰۳ نخورد.
     */
    showAddDays: Boolean = true,
    showAddData: Boolean = true,
    /**
     * RBAC — اکشن‌های مخرب برای ادمینِ بدونِ مجوز **پنهان** می‌شوند؛ تا حالا فقط
     * `users.create` و دو اکشنِ scope_all بررسی می‌شد و ادمینِ محدود دکمه‌هایی
     * می‌دید که پنل ۴۰۳ می‌داد. نامعلوم‌بودنِ مجوز = مجاز (مانند [com.mrm.pgmanager.data.AdminAccess]).
     */
    canDelete: Boolean = true,
    canToggle: Boolean = true,
    canResetUsage: Boolean = true,
    canRevokeSubs: Boolean = true
) {
    val theme = LocalThemeState.current
    val isFa = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var expanded by remember { mutableStateOf(false) }

    Box(
        Modifier
            .wrapContentSize()
            .clip(RoundedCornerShape(50.dp))
            .background(theme.cardSurfaceColor)
            .border(BorderStroke(1.dp, theme.borderColor), RoundedCornerShape(50.dp))
            .padding(horizontal = DsSpacing.Screen, vertical = DsSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            // فاصلهٔ Sm به‌جای Mid: ستون‌های برچسب‌دار ۶dp پهن‌تر از دکمه‌های
            // قبلی‌اند و جمعِ عرضِ نوار نباید از نسخهٔ بدونِ برچسب بیشتر شود.
            horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
        ) {
            // Target count text — با هر تپِ انتخاب عوض می‌شود، پس تغییرش باید
            // برای صفحه‌خوان اعلام شود (فاز ۷.۲)، نه اینکه بی‌صدا بماند.
            Text(
                text = if (isFa) stringResource(R.string.cc_n_users, selectedCount) else "$selectedCount Targets",
                fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold,
                color = theme.inkColor,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )

            // Vertical divider
            Box(Modifier.width(1.dp).height(16.dp).background(theme.borderColor))

            // اکشن‌های اصلی روی خودِ نوارند — قبلاً همه داخلِ منوی «•••» دفن بودند
            // و «انتخاب همه» دقیقاً موقعِ انتخاب‌کردن در دسترس نبود.
            val selectAllLabel = if (isFa) stringResource(R.string.cc_select_all) else "Select All"
            val selectNoneLabel = if (isFa) stringResource(R.string.cc_deselect_all) else "Deselect All"
            val enableLabel = if (isFa) stringResource(R.string.cc_enable) else "Enable"
            val disableLabel = if (isFa) stringResource(R.string.cc_disable) else "Disable"
            val resetLabel = if (isFa) stringResource(R.string.cc_reset_data) else "Reset Usage"
            val deleteLabel = if (isFa) stringResource(R.string.cc_delete) else "Delete"
            val moreLabel = if (isFa) stringResource(R.string.cc_more) else "More"
            BulkBarAction(
                icon = AppIcon.Users, tint = if (allSelected) theme.mutedColor else theme.inkColor,
                caption = if (allSelected) {
                    if (isFa) stringResource(R.string.cc_select_none) else "None"
                } else {
                    if (isFa) stringResource(R.string.cc_select_all) else "All"
                },
                description = if (allSelected) selectNoneLabel else selectAllLabel, onClick = onSelectAll
            )
            if (canToggle) {
                BulkBarAction(icon = AppIcon.Check, tint = GlassGreen, caption = enableLabel, description = enableLabel, onClick = onEnable)
                BulkBarAction(icon = AppIcon.User, tint = theme.mutedColor, caption = disableLabel, description = disableLabel, onClick = onDisable)
            }
            if (canResetUsage) {
                BulkBarAction(
                    icon = AppIcon.Reset, tint = theme.accentPrimary,
                    caption = if (isFa) stringResource(R.string.cc_reset_data) else "Reset",
                    description = resetLabel, onClick = onResetUsage
                )
            }

            // Trash action (Delete) — `users.delete`
            if (canDelete) {
                BulkBarAction(icon = AppIcon.Delete, tint = GlassRed, caption = deleteLabel, description = deleteLabel, onClick = onDelete)
            }

            // More actions (...)
            Box(contentAlignment = Alignment.TopStart) {
                BulkBarAction(icon = AppIcon.More, tint = theme.inkColor, caption = moreLabel, description = moreLabel, onClick = { expanded = true })
                AppDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    BulkMenuItem(icon = AppIcon.Template, tint = theme.accentPrimary, label = if (isFa) stringResource(R.string.cc_apply_template) else "Apply Template", onClick = { onApplyTemplate(); expanded = false })
                    // تمدید و افزودنِ حجم به‌صورت گروهی — پنل این‌ها را دارد
                    // (`bulk/expire` و `bulk/data_limit`) و اپ نداشت.
                    if (showAddDays) {
                        BulkMenuItem(icon = AppIcon.Calendar, tint = theme.accentPrimary, label = stringResource(R.string.us_bulk_days), onClick = { onAddDays(); expanded = false })
                    }
                    if (showAddData) {
                        BulkMenuItem(icon = AppIcon.Storage, tint = theme.accentPrimary, label = stringResource(R.string.us_bulk_data), onClick = { onAddData(); expanded = false })
                    }
                    if (canRevokeSubs) {
                        BulkMenuDivider()
                        BulkMenuItem(icon = AppIcon.Reset, tint = GlassAmber, label = stringResource(R.string.us_bulk_revoke), onClick = { onRevokeSubs(); expanded = false })
                        BulkMenuDivider()
                    }
                    // افزودن/برداشتنِ گروه برای چند کاربر یک‌جا — قبلاً باید
                    // تک‌تکِ کاربرها را ویرایش می‌کردی.
                    BulkMenuItem(icon = AppIcon.Folder, tint = theme.accentPrimary, label = stringResource(R.string.us_bulk_group_add), onClick = { onGroupAdd(); expanded = false })
                    BulkMenuItem(icon = AppIcon.Folder, tint = theme.mutedColor, label = stringResource(R.string.us_bulk_group_remove), onClick = { onGroupRemove(); expanded = false })
                    BulkMenuDivider()
                    BulkMenuItem(icon = AppIcon.Download, tint = GlassGreen, label = if (isFa) stringResource(R.string.cc_export) else "Export", onClick = { onExport(); expanded = false })
                }
            }

            // Vertical divider
            Box(Modifier.width(1.dp).height(16.dp).background(theme.borderColor))

            // Close button (Clear selection)
            IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) {
                Text("×", fontSize = DsFont.Title, fontWeight = FontWeight.Bold, color = theme.mutedColor)
            }
        }
    }
}

/**
 * یک اکشنِ نوارِ انتخابِ گروهی: آیکون روی برچسبِ کوتاه. قبلاً فقط آیکون بود و
 * معلوم نبود هر دکمه چه می‌کند (گزارشِ کاربر ۲۰۲۶-۱۲-۰۶)؛ برچسبِ کوتاه زیرِ
 * آیکون می‌نشیند و شرحِ کامل برای صفحه‌خوان در [description] می‌رود.
 */
@Composable
private fun BulkBarAction(
    icon: AppIcon,
    tint: Color,
    caption: String,
    description: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(46.dp)
            .heightIn(min = 48.dp)
            .clip(DsRadius.Lg)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RoundedAppIcon(icon, tint = tint, size = 16.dp)
        Spacer(Modifier.height(2.dp))
        Text(
            text = caption,
            fontSize = DsFont.Micro,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * آیتمِ منوی «بیشتر» در نوارِ انتخاب: آیکون در کاشیِ رنگی و ردیفِ فشرده —
 * بازطراحیِ ۲۰۲۶-۱۲-۰۶ (منوی قبلی خلوت و کش‌دار بود).
 */
@Composable
private fun BulkMenuItem(
    icon: AppIcon,
    tint: Color,
    label: String,
    onClick: () -> Unit
) {
    val theme = LocalThemeState.current
    DropdownMenuItem(
        modifier = Modifier.heightIn(min = 44.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(DsRadius.Sm)
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    RoundedAppIcon(icon, tint = tint, size = 14.dp)
                }
                Text(label, fontSize = DsFont.BodyLg, color = theme.inkColor)
            }
        },
        onClick = onClick
    )
}

/** جداکنندهٔ گروه‌های منوی «بیشتر» — فقط بینِ دو گروهِ حاضر گذاشته می‌شود. */
@Composable
private fun BulkMenuDivider() {
    val theme = LocalThemeState.current
    HorizontalDivider(
        color = theme.borderSubtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun BulkActionChip(label: String, icon: AppIcon, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .height(32.dp)
            .clip(DsRadius.Sm)
            .background(color.copy(alpha = 0.10f))
            .border(BorderStroke(DsBorder.Hairline, color.copy(alpha = 0.26f)), DsRadius.Sm)
            .clickable(onClick = onClick)
            .padding(horizontal = DsSpacing.Lg),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) { RoundedAppIcon(icon, tint = color, size = 14.dp); Text(label, fontSize = DsFont.Caption, fontWeight = FontWeight.SemiBold, color = color) }
    }
}
