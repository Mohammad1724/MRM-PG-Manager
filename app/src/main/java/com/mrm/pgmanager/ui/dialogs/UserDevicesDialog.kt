package com.mrm.pgmanager.ui.dialogs

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.AdminAccess
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.model.PanelUser
import com.mrm.pgmanager.data.model.Session
import com.mrm.pgmanager.data.model.UserDevice
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.dsLeavingBlock
import com.mrm.pgmanager.ui.designsystem.DsStateCrossfade
import com.mrm.pgmanager.ui.designsystem.DsBannerSlot
import com.mrm.pgmanager.ui.designsystem.DsFont
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSemantic
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.designsystem.dsAnimateItem
import com.mrm.pgmanager.ui.designsystem.listIntro
import com.mrm.pgmanager.ui.designsystem.pressScale
import com.mrm.pgmanager.ui.designsystem.rememberListIntro
import com.mrm.pgmanager.ui.designsystem.MrmBusyIndicator
import com.mrm.pgmanager.ui.feedback.AppFeedback
import com.mrm.pgmanager.ui.theme.LocalThemeState
import com.mrm.pgmanager.utils.ApiErrorMapper
import com.mrm.pgmanager.utils.lastSeenText
import kotlinx.coroutines.launch

/**
 * **مدیریتِ دستگاه‌های یک کاربر** — `GET /api/user/{id}/hwids` (مجوزِ `hwids.read`)
 * به‌همراه حذفِ تک‌تک (`hwids.delete`) و «حذفِ همه».
 *
 * ### چرا دیالوگِ مستقل، نه دو ردیف در ورقهٔ جزئیات
 * ورقهٔ جزئیات فقط **دو** دستگاهِ اول را نشان می‌داد و راهی برای دیدنِ بقیه نداشت؛
 * یعنی کاربری با پنج دستگاه عملاً قابلِ مدیریت نبود. سقفِ دستگاه (`hwid_limit`)
 * هم وقتی پر می‌شود تنها کاری که ادمین می‌تواند بکند همین‌جاست: یک دستگاه را
 * فراموش کند تا کاربرِ عوض‌کرده‌گوشی بتواند وصل شود.
 *
 * ### چیزهایی که عمداً هستند
 *  • `last_used_at` (که در ورقهٔ قبلی خوانده می‌شد ولی نمایش داده نمی‌شد) —
 *    همان چیزی که «کدام دستگاه مُرده است» را جواب می‌دهد.
 *  • خطاها با پیامِ خوانا نشان داده می‌شوند؛ قبلاً `runCatching` بی‌صدا بود و
 *    ادمین فکر می‌کرد حذف شده در حالی که پنل ۴۰۳/۴۰۴ داده بود.
 *  • هر اکشنِ مخرب پشتِ `hwids.delete` است؛ نسخهٔ قبلی بدونِ بررسیِ مجوز
 *    دکمه‌ها را نشان می‌داد.
 */
/** User-devices body state for the shared crossfade. */
private sealed interface UserDevicesBodyState {
    data object Loading : UserDevicesBodyState
    data class Error(val message: String?) : UserDevicesBodyState
    data object Empty : UserDevicesBodyState
    data object Content : UserDevicesBodyState
}

@Composable
fun UserDevicesDialog(
    session: Session,
    user: PanelUser,
    onDismiss: () -> Unit,
    /** پس از هر تغییر موفق، با تعدادِ باقی‌مانده (برای بجِ ردیف در صفحهٔ زیر). */
    onChanged: (remainingCount: Int) -> Unit = {}
) {
    val theme = LocalThemeState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var devices by remember(user.id) { mutableStateOf<List<UserDevice>>(emptyList()) }
    var loading by remember(user.id) { mutableStateOf(true) }
    var loadError by remember(user.id) { mutableStateOf<String?>(null) }
    var busyHwid by remember(user.id) { mutableStateOf<String?>(null) }
    var resetting by remember(user.id) { mutableStateOf(false) }
    var resetConfirm by remember(user.id) { mutableStateOf(false) }
    var pendingForget by remember(user.id) { mutableStateOf<UserDevice?>(null) }
    var banner by remember(user.id) { mutableStateOf<String?>(null) }

    val canDelete = AdminAccess.can("hwids", "delete")
    val limit = user.hwidLimit

    suspend fun load() {
        runCatching { PanelApi.userDevices(session, user.id) }
            .onSuccess { devices = it; loadError = null }
            .onFailure { loadError = ApiErrorMapper.friendly(context, it) }
        loading = false
    }

    LaunchedEffect(user.id) { load() }

    fun forget(device: UserDevice) {
        if (busyHwid != null || resetting || !canDelete) return
        busyHwid = device.hwid
        banner = null
        scope.launch {
            runCatching { PanelApi.deleteUserDevice(session, user.id, device.hwid) }
                .onSuccess {
                    // حذفِ موضعی: صبرکردن برای رفرشِ کامل لازم نیست و ردیف
                    // همان لحظه می‌رود.
                    devices = devices.filterNot { it.hwid == device.hwid }
                    AppFeedback.success(context.getString(R.string.ud_device_removed))
                    onChanged(devices.size)
                }
                .onFailure { banner = ApiErrorMapper.friendly(context, it) }
            busyHwid = null
        }
    }

    fun forgetAll() {
        if (busyHwid != null || resetting || !canDelete) return
        resetting = true
        banner = null
        scope.launch {
            runCatching { PanelApi.resetUserDevices(session, user.id) }
                .onSuccess {
                    devices = emptyList()
                    AppFeedback.success(context.getString(R.string.ud_devices_reset_done))
                    onChanged(0)
                }
                .onFailure { banner = ApiErrorMapper.friendly(context, it) }
            resetting = false
        }
    }

    val requestBack: () -> Unit = { if (busyHwid == null && !resetting) onDismiss() }
    com.mrm.pgmanager.ui.components.AppEditorPage(onBack = requestBack, key = "user-devices") {
        Column(
            Modifier.fillMaxSize().background(theme.dialogBgColor)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)) {
                com.mrm.pgmanager.ui.components.PGBackButton(onClick = requestBack, enabled = busyHwid == null && !resetting)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ud_devices), fontSize = DsFont.BaseLg, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
                    Text(
                        user.username, fontSize = DsFont.Caption, color = theme.mutedColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    when (limit) {
                        null -> stringResource(R.string.ud_devices_count_default, devices.size)
                        0 -> stringResource(R.string.ud_devices_count_unlimited, devices.size)
                        else -> stringResource(R.string.ud_devices_count, devices.size, limit)
                    },
                    fontSize = DsFont.Caption, fontWeight = FontWeight.Bold, color = theme.mutedColor
                )
            }

            var retainedBanner by remember { mutableStateOf(banner) }
            SideEffect { if (banner != null) retainedBanner = banner }
            DsBannerSlot(visible = banner != null) {
                Row(
                    Modifier.fillMaxWidth().clip(DsRadius.Md)
                        .background(DsSemantic.Danger.copy(0.12f))
                        .border(BorderStroke(DsBorder.Hairline, DsSemantic.Danger.copy(0.26f)), DsRadius.Md)
                        .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Md)
                        .dsLeavingBlock(banner == null)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(retainedBanner.orEmpty(), fontSize = DsFont.Caption, color = theme.dangerTextColor, modifier = Modifier.weight(1f))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
            val devicesBodyState: UserDevicesBodyState = when {
                loading -> UserDevicesBodyState.Loading
                loadError != null -> UserDevicesBodyState.Error(loadError)
                devices.isEmpty() -> UserDevicesBodyState.Empty
                else -> UserDevicesBodyState.Content
            }
            val loadingDesc = stringResource(R.string.state_loading)
            DsStateCrossfade(
                state = devicesBodyState,
                modifier = Modifier.fillMaxSize(),
                label = "userDevicesBody",
                contentKey = { it::class }
            ) { bodyState ->
            when (bodyState) {
                UserDevicesBodyState.Loading -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 120.dp)
                        .clearAndSetSemantics {
                            contentDescription = loadingDesc
                            liveRegion = LiveRegionMode.Polite
                        },
                    contentAlignment = Alignment.Center
                ) { MrmBusyIndicator(color = theme.accentIconColor, size = 40.dp, strokeWidth = 2.5.dp) }

                is UserDevicesBodyState.Error -> Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
                ) {
                    Text(
                        bodyState.message.orEmpty(), fontSize = DsFont.Caption,
                        color = theme.mutedColor, maxLines = 3
                    )
                    PGSecondaryButton(
                        text = stringResource(R.string.retry),
                        onClick = { loading = true; scope.launch { load() } }
                    )
                }

                UserDevicesBodyState.Empty -> Text(
                    stringResource(R.string.ud_devices_empty),
                    fontSize = DsFont.Body, color = theme.mutedColor,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )

                UserDevicesBodyState.Content -> {
                    val intro = rememberListIntro()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(devices, key = { _, device -> device.hwid }) { index, device ->
                            Box(dsAnimateItem().listIntro(intro, index)) {
                                DeviceRow(
                                    device = device,
                                    busy = busyHwid == device.hwid,
                                    canDelete = canDelete && !resetting && busyHwid == null,
                                    // Single-device delete confirms first, like forget-all.
                                    onForget = { pendingForget = device }
                                )
                            }
                        }
                    }
                }
            }
            }

            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpacing.Md)
            ) {
                PGSecondaryButton(
                    text = stringResource(R.string.ud_devices_reset),
                    onClick = { resetConfirm = true },
                    enabled = canDelete && devices.isNotEmpty() && !resetting && busyHwid == null,
                    loading = resetting,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    pendingForget?.let { device ->
        ConfirmActionDialog(
            title = stringResource(R.string.ud_device_forget_title),
            message = stringResource(R.string.ud_device_forget_msg) + "\n\n" + user.username,
            confirmLabel = stringResource(R.string.ud_device_forget),
            danger = true,
            onDismiss = { pendingForget = null },
            onConfirm = { pendingForget = null; forget(device) }
        )
    }
    if (resetConfirm) {
        ConfirmActionDialog(
            title = stringResource(R.string.ud_devices_reset_title),
            message = stringResource(R.string.ud_devices_reset_msg) + "\n\n" + user.username,
            confirmLabel = stringResource(R.string.ud_devices_reset),
            danger = true,
            onDismiss = { resetConfirm = false },
            onConfirm = { resetConfirm = false; forgetAll() }
        )
    }
}

/** یک دستگاه: مدل/سیستم‌عامل، شناسهٔ فنیِ کوتاه، آخرین استفاده و دکمهٔ حذف. */
@Composable
private fun DeviceRow(
    device: UserDevice,
    busy: Boolean,
    canDelete: Boolean,
    onForget: () -> Unit
) {
    val theme = LocalThemeState.current
    val title = listOfNotNull(device.deviceModel, device.deviceOs)
        .joinToString(" · ")
        .ifBlank { device.hwid.take(12) }
    Row(
        Modifier.fillMaxWidth().clip(DsRadius.Md).background(theme.searchBgColor)
            .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Md)
            .padding(horizontal = DsSpacing.Md, vertical = DsSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title, fontSize = DsFont.Body, fontWeight = FontWeight.Bold,
                color = theme.inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            MrmText(
                device.hwid, fontSize = DsFont.Small, color = theme.mutedColor,
                isTechnical = true, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            device.lastUsedAt?.let {
                Text(
                    stringResource(R.string.ud_device_last_used, lastSeenText(it, false)),
                    fontSize = DsFont.Small, color = theme.mutedColor, maxLines = 1
                )
            }
        }
        if (busy) MrmBusyIndicator(color = theme.accentIconColor, size = 16.dp, strokeWidth = 2.dp)
        if (canDelete) Box(
            Modifier.heightIn(min = 48.dp).clip(DsRadius.Sm).clickable(role = Role.Button) { onForget() }
                .background(theme.cardSurfaceColor)
                .border(BorderStroke(DsBorder.Hairline, DsSemantic.Danger.copy(0.2f)), DsRadius.Sm)
                .pressScale(0.9f)
                .padding(horizontal = DsSpacing.Sm),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(R.string.ud_device_forget), fontSize = DsFont.Caption,
                fontWeight = FontWeight.Bold, color = theme.dangerTextColor
            )
        }
    }
}
