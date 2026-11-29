package com.mrm.pgmanager.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.model.PanelCore
import com.mrm.pgmanager.ui.components.AppIcon
import com.mrm.pgmanager.ui.components.MrmText
import com.mrm.pgmanager.ui.components.PGIconButton
import com.mrm.pgmanager.ui.components.PGPrimaryButton
import com.mrm.pgmanager.ui.components.PGSecondaryButton
import com.mrm.pgmanager.ui.components.RoundedAppIcon
import com.mrm.pgmanager.ui.designsystem.AppDialog
import com.mrm.pgmanager.ui.designsystem.DsBorder
import com.mrm.pgmanager.ui.designsystem.DsRadius
import com.mrm.pgmanager.ui.designsystem.DsSpacing
import com.mrm.pgmanager.ui.theme.LocalThemeState

/**
 * ترتیبِ نمایشِ کورها — `PUT /api/cores/order` (مجوزِ `cores.update`).
 * هم‌الگوی دیالوگِ ترتیبِ نودها: دکمه‌های بالا/پایین به‌جای درگ، ذخیره فقط
 * وقتی ترتیب واقعاً عوض شده باشد.
 */
@Composable
fun CoreOrderDialog(
    cores: List<PanelCore>,
    onDismiss: () -> Unit,
    onSave: (List<Int>) -> Unit
) {
    val theme = LocalThemeState.current
    val order = remember(cores) { mutableStateListOf(*cores.toList().toTypedArray()) }
    val dirty = remember(cores) { mutableStateOf(false) }

    fun move(from: Int, to: Int) {
        if (to !in order.indices) return
        val item = order.removeAt(from)
        order.add(to, item)
        dirty.value = true
    }

    AppDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(DsRadius.Xxl)
                .background(theme.dialogBgColor)
                .border(BorderStroke(DsBorder.Hairline, theme.borderColor), DsRadius.Xxl)
                .padding(DsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(DsSpacing.Md)
        ) {
            Text(stringResource(R.string.core_order_title), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = theme.inkColor)
            Text(stringResource(R.string.core_order_desc), fontSize = 11.sp, color = theme.mutedColor)
            Column(
                Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
            ) {
                order.forEachIndexed { index, core ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(DsRadius.Sm)
                            .background(theme.searchBgColor)
                            .border(BorderStroke(DsBorder.Hairline, theme.borderSubtle), DsRadius.Sm)
                            .padding(horizontal = DsSpacing.Mid, vertical = DsSpacing.Xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.Sm)
                    ) {
                        MrmText(
                            text = "${index + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = theme.mutedColor,
                            isTechnical = true
                        )
                        MrmText(
                            text = core.name,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.inkColor,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        val upLabel = stringResource(R.string.st_node_move_up)
                        val downLabel = stringResource(R.string.st_node_move_down)
                        PGIconButton(
                            icon = { RoundedAppIcon(AppIcon.Prev, contentDescription = upLabel, tint = theme.inkColor, size = 14.dp) },
                            contentDescription = upLabel,
                            enabled = index > 0,
                            onClick = { move(index, index - 1) }
                        )
                        PGIconButton(
                            icon = { RoundedAppIcon(AppIcon.Next, contentDescription = downLabel, tint = theme.inkColor, size = 14.dp) },
                            contentDescription = downLabel,
                            enabled = index < order.lastIndex,
                            onClick = { move(index, index + 1) }
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DsSpacing.Mid)) {
                PGSecondaryButton(stringResource(R.string.re_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                PGPrimaryButton(
                    text = stringResource(R.string.st_node_order_save),
                    icon = AppIcon.Check,
                    enabled = order.size >= 2 && dirty.value,
                    onClick = { onSave(order.map { it.id }) }
                )
            }
        }
    }
}
