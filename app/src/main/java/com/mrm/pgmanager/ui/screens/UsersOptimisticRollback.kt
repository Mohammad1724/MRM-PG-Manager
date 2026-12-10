package com.mrm.pgmanager.ui.screens

import com.mrm.pgmanager.data.model.PanelUser

/**
 * خطای یک عملیاتِ قدیمی نباید ردیفِ فیلترشده را دوباره اضافه کند یا پاسخِ تازهٔ
 * سرور/عملیات دیگری را با عکسِ قدیمی جایگزین کند. فقط ردیفی که هنوز دقیقاً
 * پیش‌نمایشِ همین عملیات است برمی‌گردد؛ ترتیب و عضویتِ فهرست عوض نمی‌شود.
 */
internal fun rollbackUserRows(
    current: List<PanelUser>,
    before: Map<Long, PanelUser>,
    preview: Map<Long, PanelUser>
): List<PanelUser> = current.map { row ->
    if (row == preview[row.id]) before[row.id] ?: row else row
}
