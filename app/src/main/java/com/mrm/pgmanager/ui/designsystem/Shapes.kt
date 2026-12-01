package com.mrm.pgmanager.ui.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * PasarGuard radius scale — soft, consistent, not overly rounded.
 *
 * **قانونِ هم‌مرکز (Concentric):** وقتی سطحی با فاصلهٔ `inset` داخلِ سطحِ دیگری
 * می‌نشیند، شعاعِ داخلی باید `شعاعِ بیرونی − inset` باشد تا حلقهٔ دورِ آن
 * یکنواخت دیده شود؛ شعاعِ برابر یا پلهٔ بعدیِ مقیاس، گوشه‌ها را «کج» نشان
 * می‌دهد. برای ساختِ شعاعِ داخلی از [concentric] استفاده کنید، نه حدس.
 */
object DsRadius {
    val Xs = RoundedCornerShape(6.dp)      // tiny chips, status
    val Sm = RoundedCornerShape(8.dp)      // small controls, icon tiles
    val Md = RoundedCornerShape(10.dp)     // inputs, buttons
    val Lg = RoundedCornerShape(12.dp)     // standard cards
    val Xl = RoundedCornerShape(14.dp)     // large sections
    val Xxl = RoundedCornerShape(16.dp)    // modals
    /** بالایِ شیت‌های پایین — تنها شعاعِ مجازِ شیت‌ها (پیش‌تر ۲۰ و ۲۴ قاطی بود). */
    val SheetTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val Full = RoundedCornerShape(50)

    /** شعاعِ هم‌مرکز برای سطحی که با فاصلهٔ [inset] داخلِ سطحی با شعاعِ [outer] نشسته است. */
    fun concentric(outer: Dp, inset: Dp): RoundedCornerShape =
        RoundedCornerShape((outer - inset).coerceAtLeast(0.dp))
}

object DsTileRadius {
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(10.dp)
}
