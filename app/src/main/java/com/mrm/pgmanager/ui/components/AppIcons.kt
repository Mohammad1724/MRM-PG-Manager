package com.mrm.pgmanager.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewHeadline
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.ToggleOff
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** آیکون‌های یکدست Rounded برای جایگزینی کامل emojiهای رابط. */
enum class AppIcon { Lock, Link, Device, User, UserAdd, Users, Copy, Qr, Share, Refresh, Delete, Edit, Check, Random, Settings, Palette, Search, Calendar, Template, Reset, Note, Logout, Warning, LightMode, DarkMode, AutoMode, Bell, Tune, Wifi, CheckCircle, OpenNew, GridView, ListRows, DenseList, Gauge, Memory, Storage, Server, Timer, Download, Upload, Prev, Next, Image, Pdf, Receipt, Money, Backup, Restore, Folder, Info,
    // وضعیت کاربر
    StatusActive, StatusDisabled, StatusExpired, StatusLimited, StatusOnHold,
    // نوار ابزار
    Sort, Filter,
    // ناوبری
    Menu, More, Add, Close, ChevronUp, ChevronDown,
    // جریانِ لاگ (فاز ۷) — « Pause/Play»؛ خودِ آیکونِ لاگ لازم نشد،
    // DenseList (ViewHeadline) همان چند خطِ متنی است که صفحهٔ لاگ نشان می‌دهد.
    Pause, Play,
    // زبان
    Language, Accessibility,
    // کانال‌های اعلان و سلامت نود (مرحله ۳ج): تلگرام/دیسکورد/وبهوك/قلب،
    // به‌جای کرهٔ زبان و زنگِ تکراری.
    Send, Chat, Webhook, Heart,
    // مرحله ۳د: کلیدِ API (قفل نبود) و لاگِ نود (ترمینال، نه فهرستِ متراکم).
    Key, Terminal,
    // تنظیمات: هر کارت آیکونِ خودش را دارد (اندازهٔ متن ≠ دسترس‌پذیری،
    // حالت نمایش ≠ رنگ اصلی ≠ رنگ سفارشی ≠ پیش‌نمایش، حریم خصوصی).
    TextSize, CustomColor, Preview, DisplayMode, Privacy }

private fun AppIcon.vector(): ImageVector = when (this) {
    AppIcon.Lock -> Icons.Rounded.Lock
    AppIcon.Link -> Icons.Rounded.Link
    AppIcon.Device -> Icons.Rounded.PhoneAndroid
    AppIcon.User -> Icons.Rounded.Person
    AppIcon.UserAdd -> Icons.Rounded.PersonAdd
    AppIcon.Users -> Icons.Rounded.Group
    AppIcon.Copy -> Icons.Rounded.ContentCopy
    AppIcon.Qr -> Icons.Rounded.QrCode2
    AppIcon.Share -> Icons.Rounded.Share
    AppIcon.Refresh -> Icons.Rounded.Refresh
    AppIcon.Delete -> Icons.Rounded.DeleteOutline
    AppIcon.Edit -> Icons.Rounded.Edit
    AppIcon.Check -> Icons.Rounded.Check
    AppIcon.Random -> Icons.Rounded.Casino
    AppIcon.Settings -> Icons.Rounded.Settings
    AppIcon.Palette -> Icons.Rounded.Palette
    AppIcon.Accessibility -> Icons.Rounded.AccessibilityNew
    AppIcon.Search -> Icons.Rounded.Search
    AppIcon.Calendar -> Icons.Rounded.CalendarMonth
    AppIcon.Template -> Icons.Rounded.Inventory2
    AppIcon.Reset -> Icons.Rounded.RestartAlt
    AppIcon.Note -> Icons.Rounded.NoteAlt
    // آیکون‌های جهت‌دار از نسخهٔ AutoMirrored می‌آیند تا در چیدمانِ راست‌به‌چپ خودشان آینه شوند.
    AppIcon.Logout -> Icons.AutoMirrored.Rounded.Logout
    AppIcon.Warning -> Icons.Rounded.WarningAmber
    AppIcon.Info -> Icons.Rounded.ErrorOutline
    AppIcon.LightMode -> Icons.Rounded.LightMode
    AppIcon.DarkMode -> Icons.Rounded.DarkMode
    AppIcon.AutoMode -> Icons.Rounded.BrightnessAuto
    AppIcon.Bell -> Icons.Rounded.Notifications
    AppIcon.Tune -> Icons.Rounded.Tune
    AppIcon.Wifi -> Icons.Rounded.Wifi
    AppIcon.CheckCircle -> Icons.Rounded.CheckCircle
    AppIcon.OpenNew -> Icons.AutoMirrored.Rounded.OpenInNew
    AppIcon.GridView -> Icons.Rounded.GridView
    AppIcon.ListRows -> Icons.AutoMirrored.Rounded.ViewList
    AppIcon.DenseList -> Icons.Rounded.ViewHeadline
    AppIcon.Gauge -> Icons.Rounded.Speed
    AppIcon.Memory -> Icons.Rounded.Memory
    AppIcon.Storage -> Icons.Rounded.Storage
    AppIcon.Server -> Icons.Rounded.Dns
    AppIcon.Timer -> Icons.Rounded.Timer
    AppIcon.Download -> Icons.Rounded.FileDownload
    AppIcon.Upload -> Icons.Rounded.FileUpload
    AppIcon.Prev -> Icons.AutoMirrored.Rounded.KeyboardArrowLeft
    AppIcon.Next -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
    AppIcon.Image -> Icons.Rounded.Image
    AppIcon.Pdf -> Icons.Rounded.PictureAsPdf
    AppIcon.Receipt -> Icons.AutoMirrored.Rounded.ReceiptLong
    AppIcon.Money -> Icons.Rounded.AttachMoney
    AppIcon.Backup -> Icons.Rounded.Backup
    AppIcon.Restore -> Icons.Rounded.FileDownload
    AppIcon.Folder -> Icons.Rounded.Folder
    // وضعیت اشتراک — کلید روشن/خاموش، نه تیک؛ تا با «آنلاین بودن» اشتباه گرفته نشود
    AppIcon.StatusActive -> Icons.Rounded.ToggleOn
    AppIcon.StatusDisabled -> Icons.Rounded.ToggleOff
    AppIcon.StatusExpired -> Icons.Rounded.EventBusy
    AppIcon.StatusLimited -> Icons.Rounded.DataUsage
    AppIcon.StatusOnHold -> Icons.Rounded.PauseCircle
    AppIcon.Sort -> Icons.Rounded.SwapVert
    AppIcon.Filter -> Icons.Rounded.FilterList
    AppIcon.Language -> Icons.Rounded.Language
    AppIcon.Menu -> Icons.Rounded.Menu
    // ⋮ ردیف‌هایِ جدولِ زیرساخت (عملگرها در منو جمع شده‌اند).
    AppIcon.More -> Icons.Rounded.MoreVert
    // Pause/Play برای توقف و ادامهٔ جریانِ لاگ. هر دو در همهٔ خانواده‌ها هستند
    // (برعکسِ Terminal که فقط Outlined دارد) و در RTL هم آینه نمی‌شوند.
    AppIcon.Pause -> Icons.Rounded.Pause
    AppIcon.Play -> Icons.Rounded.PlayArrow
    AppIcon.Add -> Icons.Rounded.Add
    AppIcon.Close -> Icons.Rounded.Close
    AppIcon.ChevronUp -> Icons.Rounded.KeyboardArrowUp
    AppIcon.ChevronDown -> Icons.Rounded.KeyboardArrowDown
    AppIcon.Send -> Icons.AutoMirrored.Rounded.Send
    AppIcon.Chat -> Icons.Rounded.Forum
    AppIcon.Webhook -> Icons.Rounded.Webhook
    AppIcon.Heart -> Icons.Rounded.Favorite
    AppIcon.Key -> Icons.Rounded.Key
    AppIcon.Terminal -> Icons.Rounded.Terminal
    AppIcon.TextSize -> Icons.Rounded.FormatSize
    AppIcon.CustomColor -> Icons.Rounded.Colorize
    AppIcon.Preview -> Icons.Rounded.Preview
    AppIcon.DisplayMode -> Icons.Rounded.Contrast
    AppIcon.Privacy -> Icons.Rounded.VisibilityOff
}

@Composable
fun RoundedAppIcon(icon: AppIcon, contentDescription: String? = null, tint: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Icon(icon.vector(), contentDescription = contentDescription, tint = tint, modifier = modifier.then(Modifier.size(size)))
}
