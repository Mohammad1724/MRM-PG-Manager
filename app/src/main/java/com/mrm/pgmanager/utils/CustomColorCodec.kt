package com.mrm.pgmanager.utils

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Storage encoding for the custom accent color, shared by SessionStore
 * (the `theme_custom` preference) and BackupManager (`theme.custom` in
 * backups) so the two sides can never drift apart again.
 *
 * New format: standard 32-bit ARGB ([Color.toArgb]) zero-extended into a
 * Long, i.e. a value in `0x00000000..0xFFFFFFFF`, decoded with
 * `Color(argb)`. Zero-extension rather than sign-extension matters:
 * opaque white is ARGB `0xFFFFFFFF`, which sign-extended would be -1 --
 * the "no custom color" sentinel -- so white would silently become
 * "none". Zero-extended it is `0xFFFFFFFFL` and round-trips.
 *
 * Legacy format (written before this fix): `color.value.toLong()`, the
 * packed Compose value with the ARGB in the HIGH 32 bits and zero in the
 * low 32. Reading that back through `Color(Long)` treated it as ARGB and
 * shifted it a second time, yielding a transparent color: the custom
 * accent vanished on every restart while presets (stored by name)
 * survived. A raw value with low32 == 0 and high32 != 0 can only be that
 * legacy packing -- a new-format value always has high32 == 0 -- so it is
 * decoded by handing the bits straight back to `Color(ULong)`. That
 * recovers colors already sitting in preferences and in old backups
 * (e.g. the user's olive) on read, with no rewrite needed; the next
 * save or restore writes the new format.
 *
 * Edge cases: -1 means "none" (preset lamp). The only legit new-format
 * color whose low 32 bits are zero is ARGB `0x00000000` (fully
 * transparent); its high32 is zero too, so it is not mistaken for legacy
 * and round-trips as transparent instead of "none". Alpha-only colors
 * (RGB zero, e.g. opaque black `0xFF000000` or translucent
 * `0x80000000`) have a nonzero low32 and decode normally. The HSV picker
 * (alpha always 1, saturation >= 0.25, value >= 0.45) produces none of
 * these extremes, but the codec does not rely on that. Sign-extended
 * ARGB from a hand-edited backup also decodes via its low 32 bits,
 * except -1, which stays "none".
 */
internal object CustomColorCodec {
    const val NONE: Long = -1L

    fun encode(color: Color?): Long =
        color?.let { it.toArgb().toLong() and 0xFFFFFFFFL } ?: NONE

    fun decode(raw: Long): Color? = when {
        raw == NONE -> null
        // Legacy packed Compose value: ARGB in the high 32 bits.
        raw and 0xFFFFFFFFL == 0L && raw ushr 32 != 0L -> Color(raw.toULong())
        else -> Color(raw.toInt())
    }
}
