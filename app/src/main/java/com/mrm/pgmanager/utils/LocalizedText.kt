package com.mrm.pgmanager.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * قرارداد ارقام و جهت متن — یک‌جا، نه تصمیم هر صفحه:
 * شمارش، مدت و درصد در فارسی با ارقام فارسی و «٪»؛ واحدهای فنی
 * (GB/TB و مانندشان) لاتین می‌مانند ولی از نظر جهت ایزوله می‌شوند تا
 * داخل جملهٔ فارسی جابه‌جا نشوند. انگلیسی دست‌نخورده می‌ماند.
 */

/** ایزوله‌کردن یک تکهٔ چپ‌به‌راست (LRI…PDI) داخل متن راست‌به‌چپ. */
fun isolateLtr(text: String): String = "\u2066$text\u2069"

/** [formatBytes] ایزوله از نظر جهت، برای نشستن داخل جملهٔ فارسی. */
fun formatBytesIsolated(value: Long): String = isolateLtr(formatBytes(value))

/** ارقام فارسی (و جداکنندهٔ اعشار فارسی) وقتی زبان فارسی است. */
fun localizedDigits(text: String, isFa: Boolean): String =
    if (!isFa) text
    else CardText.toPersianDigits(text).replace('.', '٫')

fun localizedCount(value: Int, isFa: Boolean): String =
    localizedDigits(value.toString(), isFa)

fun localizedCount(value: Long, isFa: Boolean): String =
    localizedDigits(value.toString(), isFa)

/**
 * درصد از روی متن عددی آماده (مثلاً خروجی [formatPercent]):
 * فارسی «۹۱٫۵٪»، انگلیسی «91.5%».
 */
fun localizedPercent(numberText: String, isFa: Boolean): String =
    if (isFa) localizedDigits(numberText, true) + "٪" else "$numberText%"

/** زبان مؤثر فارسی است؟ همان مبنای منابع رشته‌ای، نه جهت چیدمان. */
@Composable
fun rememberIsFa(): Boolean =
    LocalConfiguration.current.locales[0].language == "fa"
