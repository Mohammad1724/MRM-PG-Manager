package com.mrm.pgmanager.ui.designsystem

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * محافظتِ **هدفمند** از صفحه — جایگزینِ پوششِ سراسریِ فاز ۷.
 *
 * پیش از این، تنظیماتِ «حریمِ خصوصی» کلِ پنجرهٔ Activity را با `FLAG_SECURE`
 * می‌پوشاند و پیش‌فرضش هم روشن بود؛ نتیجه: کاربر نمی‌توانست از هیچ‌جای اپ
 * اسکرین‌شات بگیرد (و همین جلوی گزارشِ باگ‌دادنِ خودش را می‌گرفت).
 *
 * حالا:
 *  • پیش‌فرضِ اپ اسکرین‌شات‌پذیر است.
 *  • فقط سطح‌هایی که **آگاهانه یک راز را نشان می‌دهند** (لینکِ اشتراک/QR) خودشان
 *    درخواستِ محافظت می‌کنند — همان لحظه‌ای که روی صفحه‌اند.
 *  • اگر کاربر خودش بخواهد، سوییچِ تنظیمات هنوز کلِ اپ را محافظت می‌کند.
 *
 * نکتهٔ فنیِ مهمی که همین‌جا حل شد: `FLAG_SECURE` روی پنجرهٔ Activity، شاملِ
 * **پنجرهٔ دیالوگ‌های Compose نمی‌شود** (هر `Dialog` یک پنجرهٔ جدا دارد). پس
 * محافظت باید صریحاً روی پنجرهٔ همان دیالوگ هم گذاشته شود؛ وگرنه توکنِ اشتراک
 * با اینکه «محافظت‌شده» به‌نظر می‌رسد، در عمل قابلِ عکس‌برداری بود.
 */
object ScreenSecurity {
    /** تعدادِ سطح‌های حساسی که همین حالا روی صفحه‌اند (خواندنی برای MainActivity). */
    var holds by mutableStateOf(0)
        private set

    /**
     * The user's global screenshot-block switch, mirrored by MainActivity.
     * Dialog/sheet windows read it (via [SyncWindowSecurity]) because
     * FLAG_SECURE on the activity window does not cover their windows.
     */
    var globalSecure by mutableStateOf(false)

    /** Whether any window should currently be FLAG_SECURE. */
    val active: Boolean get() = globalSecure || holds > 0

    internal fun acquire() {
        holds += 1
    }

    internal fun release() {
        if (holds > 0) holds -= 1
    }
}

/**
 * محتوایی که تا وقتی روی صفحه است، پنجره‌اش از عکس‌برداری/ضبط محافظت می‌شود.
 *
 * دو کار انجام می‌دهد:
 *  ۱. شمارندهٔ [ScreenSecurity.holds] را بالا می‌برد — MainActivity این را
 *     می‌خواند و در صورتِ لزوم پنجرهٔ Activity را هم می‌پوشاند.
 *  ۲. اگر این محتوا داخلِ یک `Dialog` باشد، `FLAG_SECURE` را روی **پنجرهٔ همان
 *     دیالوگ** می‌گذارد (چون پوششِ پنجرهٔ Activity شاملش نمی‌شود).
 */
@Composable
fun SecureContent(content: @Composable () -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        ScreenSecurity.acquire()
        val dialogWindow = findDialogWindow(view)
        dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            ScreenSecurity.release()
            // فقط پنجرهٔ دیالوگ را آزاد می‌کنیم؛ پنجرهٔ Activity در اختیارِ MainActivity
            // است و اگر آن را اینجا پاک کنیم، سوییچِ روشنِ کاربر بی‌اثر می‌شود.
            // اگر سوییچِ سراسری روشن است یا سطحِ حساسِ دیگری هنوز هست، پرچم می‌ماند.
            if (!ScreenSecurity.active) {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
    content()
}

/**
 * پنجرهٔ دیالوگی که این view داخلش است (اگر باشد).
 *
 * در Compose، والدِ ریشهٔ محتوای هر `Dialog` یک `DialogWindowProvider` است؛ ولی
 * لایه‌های میانی بسته به نسخه تفاوت دارند، پس چند سطح بالا می‌رویم.
 */
internal fun findDialogWindow(view: android.view.View): android.view.Window? {
    var node: android.view.ViewParent? = view.parent
    var depth = 0
    while (node != null && depth < 6) {
        (node as? DialogWindowProvider)?.let { return it.window }
        node = node.parent
        depth++
    }
    return null
}

/**
 * Applies the current screenshot-block state to the dialog/sheet window
 * this content lives in. Call inside every AppDialog/AppModalBottomSheet:
 * those are separate windows, so the activity's FLAG_SECURE never covered
 * them and the global switch leaked through every dialog and sheet.
 */
@Composable
fun SyncWindowSecurity() {
    val view = LocalView.current
    val secure = ScreenSecurity.active
    androidx.compose.runtime.SideEffect {
        val window = findDialogWindow(view) ?: return@SideEffect
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * Unlocked state for the app lock: process-scoped memory ONLY.
 *
 * It used to be `rememberSaveable`, so Android wrote `unlocked=true`
 * into the saved-instance-state bundle and restored it after process
 * death — the app reopened past the lock with no biometric prompt.
 * A plain in-memory holder survives configuration changes (rotation
 * must not force a re-unlock) but dies with the process, which is
 * exactly the boundary the lock is supposed to enforce. The
 * last-stopped timestamp lives here for the same reason: after
 * process death it is 0, which the relock check treats as expired.
 */
object AppLockSession {
    val unlockedState = mutableStateOf(false)
    var lastStoppedAt: Long = 0L

    internal fun resetForTests() {
        unlockedState.value = false
        lastStoppedAt = 0L
    }
}

/** Whether returning to the foreground must show the lock again. */
internal fun appLockMustRelock(timeoutSecs: Int, lastStoppedAt: Long, now: Long): Boolean {
    if (lastStoppedAt <= 0L) return true
    if (timeoutSecs <= 0) return true
    return now - lastStoppedAt > timeoutSecs * 1000L
}

/**
 * Whether windows must be FLAG_SECURE right now. With the app lock on,
 * the Recents snapshot must never show account content: secure while
 * locked and while backgrounded/obscured, even when the user's global
 * screenshot switch is off. Foreground + unlocked stays screenshotable
 * unless the user opted into the global switch or a secret is shown.
 */
internal fun appWindowSecure(
    globalSecurePref: Boolean,
    secretHolds: Int,
    appLockEnabled: Boolean,
    unlocked: Boolean,
    obscured: Boolean
): Boolean = globalSecurePref || secretHolds > 0 ||
    (appLockEnabled && (!unlocked || obscured))
