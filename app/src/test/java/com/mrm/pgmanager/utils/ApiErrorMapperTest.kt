package com.mrm.pgmanager.utils

import com.mrm.pgmanager.data.api.ApiKeyWriteUnconfirmedException
import com.mrm.pgmanager.data.api.PanelWriteUnconfirmedException
import com.mrm.pgmanager.data.api.SessionExpiredException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

/**
 * قراردادِ نگاشتِ خطا (فاز ۵.۱) — بدونِ Context، پس روی JVM خالص تست می‌شود.
 *
 * این تست‌ها همان چیزی را قفل می‌کنند که کاربر در نهایت *نمی‌بیند*: متنِ خامِ
 * استثنا. اگر کسی دسته‌بندی را بشکند، اول اینجا سرخ می‌شود، نه روی دستگاه.
 */
class ApiErrorMapperTest {

    // ── تشخیصِ دسته (خالص) ──────────────────────────────────────────────

    @Test fun `dns failure is offline`() {
        assertEquals(ApiErrorKind.OFFLINE, ApiErrorMapper.kindOf(UnknownHostException("panel.example.com")))
    }

    @Test fun `socket timeout is timeout`() {
        assertEquals(ApiErrorKind.TIMEOUT, ApiErrorMapper.kindOf(SocketTimeoutException("timeout")))
    }

    @Test fun `tls handshake failure is tls`() {
        assertEquals(ApiErrorKind.TLS, ApiErrorMapper.kindOf(SSLHandshakeException("Cert path not trusted")))
    }

    @Test fun `generic io exception is offline not server`() {
        // OkHttp وقتی هیچ نودی پاسخ ندهد «retry exhausted» می‌دهد؛ کاربر باید
        // «دوباره تلاش کن» ببیند، نه «خطای سرور».
        assertEquals(ApiErrorKind.OFFLINE, ApiErrorMapper.kindOf(IOException("retry exhausted")))
    }

    @Test fun `an uncertain write is not treated as a transient read error`() {
        val error = PanelWriteUnconfirmedException(IOException("connection lost"))
        assertEquals(ApiErrorKind.WRITE_UNCONFIRMED, ApiErrorMapper.kindOf(error))
        assertFalse(ApiErrorMapper.isTransient(ApiErrorMapper.kindOf(error)))
        assertEquals(ApiErrorKind.LOCAL_STORAGE, ApiErrorMapper.kindOf(error, ErrorOrigin.LOCAL))
    }

    @Test fun `an unconfirmed api key write engages the write blocked kind`() {
        assertEquals(
            ApiErrorKind.WRITE_UNCONFIRMED,
            ApiErrorMapper.kindOf(ApiKeyWriteUnconfirmedException())
        )
        assertFalse(ApiErrorMapper.isTransient(ApiErrorKind.WRITE_UNCONFIRMED))
    }

    @Test fun `template apply short count is not transient so no retry renews twice`() {
        // The panel covered fewer users than selected: retrying the
        // whole apply would renew the covered users a second time,
        // so this must never offer the transient-error retry.
        val apply = TemplateApplyCountException(reportedCount = 3, selectedCount = 5, usageReset = false)
        assertEquals(ApiErrorKind.UNKNOWN, ApiErrorMapper.kindOf(apply))
        assertFalse(ApiErrorMapper.isTransient(ApiErrorMapper.kindOf(apply)))
        assertEquals(3, apply.reportedCount)
        assertEquals(5, apply.selectedCount)
        assertFalse(apply.usageReset)

        val reset = TemplateApplyCountException(reportedCount = 0, selectedCount = 1, usageReset = true)
        assertTrue(reset.usageReset)
        assertFalse(ApiErrorMapper.isTransient(ApiErrorMapper.kindOf(reset)))
    }

    @Test fun `session expiry wins over everything`() {
        assertEquals(ApiErrorKind.UNAUTHORIZED, ApiErrorMapper.kindOf(SessionExpiredException()))
    }

    @Test fun `panel 403 maps to forbidden and is not transient`() {
        val e = IllegalStateException("""Request failed: 403 {"detail":"Not enough permissions"}""")
        val kind = ApiErrorMapper.kindOf(e)

        assertEquals(ApiErrorKind.FORBIDDEN, kind)
        assertFalse("403 با تلاش دوباره درست نمی‌شود", ApiErrorMapper.isTransient(kind))
    }

    @Test fun `panel 404 maps to not found`() {
        assertEquals(ApiErrorKind.NOT_FOUND, ApiErrorMapper.kindOf(IllegalStateException("User fetch failed: 404")))
    }

    @Test fun `panel 4xx maps to validation and keeps detail`() {
        val e = IllegalStateException("""Request failed: 422 {"detail":"data_limit must be a number"}""")

        assertEquals(ApiErrorKind.VALIDATION, ApiErrorMapper.kindOf(e))
        assertEquals("data_limit must be a number", ApiErrorMapper.panelDetail(e))
    }

    @Test fun `panel 5xx maps to server and is transient`() {
        val e = IllegalStateException("Request failed: 502 Bad Gateway")

        assertEquals(ApiErrorKind.SERVER, ApiErrorMapper.kindOf(e))
        assertTrue(ApiErrorMapper.isTransient(ApiErrorKind.SERVER))
    }

    @Test fun `http code parsing ignores non http numbers`() {
        // «Invalid URL» یک شمارهٔ تصادفی نیست؛ نباید به‌عنوانِ کدِ HTTP خوانده شود.
        assertNull(ApiErrorMapper.httpCodeOf(IllegalStateException("Invalid URL")))
        assertNull(ApiErrorMapper.httpCodeOf(IllegalStateException("Login failed: 200 ok")))
        assertNull(ApiErrorMapper.httpCodeOf(IllegalArgumentException("User 401 has invalid data")))
        assertEquals(ApiErrorKind.UNKNOWN, ApiErrorMapper.kindOf(IllegalArgumentException("Invalid item 403")))
        assertEquals(ApiErrorKind.VALIDATION, ApiErrorMapper.kindOf(IllegalStateException("Request failed: 422 {\"detail\":\"user 401\"}")))
        assertEquals(429, ApiErrorMapper.httpCodeOf(IllegalStateException("Request failed: 429 too many")))
    }

    // ── متنِ فنی و پیامِ پنل ────────────────────────────────────────────

    @Test fun `technical text carries type and message for the expandable detail`() {
        val detail = ApiErrorMapper.technical(UnknownHostException("Failed to connect to /10.0.0.5:8000"))

        assertTrue(detail!!.startsWith("UnknownHostException: "))
        assertTrue(detail.contains("10.0.0.5"))
    }

    @Test fun `technical is null when there is nothing to show`() {
        assertNull(ApiErrorMapper.technical(IOException()))
        assertNull(ApiErrorMapper.technical(null))
    }

    @Test fun `panel detail is null when the panel did not send one`() {
        assertNull(ApiErrorMapper.panelDetail(IllegalStateException("Delete failed: 500")))
        assertNull(ApiErrorMapper.panelDetail(null))
    }

    @Test fun `plain panel detail after the code is shown for a 400`() {
        // PanelApi بدنهٔ خطا را باز می‌کند و detail ساده بعد از کد می‌نشیند؛
        // قبلاً فقط شکلِ JSON خوانده می‌شد و این علتِ دقیق گم می‌شد.
        val e = IllegalStateException(
            "Traffic usage failed: 400 Start and end dates must have the same timezone"
        )

        assertEquals(ApiErrorKind.VALIDATION, ApiErrorMapper.kindOf(e))
        assertEquals(
            "Start and end dates must have the same timezone",
            ApiErrorMapper.panelDetail(e)
        )
    }

    @Test fun `plain detail is not raw markup or a server error body`() {
        // JSON/HTMLِ بازنشده و متنِ ۵xx نباید به‌عنوان پیامِ پنل به کاربر برسد.
        assertNull(ApiErrorMapper.panelDetail(IllegalStateException("""Request failed: 400 {"error":"x"}""")))
        assertNull(ApiErrorMapper.panelDetail(IllegalStateException("Request failed: 502 Bad Gateway")))
        assertNull(ApiErrorMapper.panelDetail(IllegalStateException("Request failed: 400 <html>oops</html>")))
    }

    // ── تفکیکِ منشأ: خطای فایل نباید «پنل در دسترس نیست» بشود ───────────

    @Test fun `local io failure is storage not network`() {
        assertEquals(
            ApiErrorKind.LOCAL_STORAGE,
            ApiErrorMapper.kindOf(FileNotFoundException("backup.mrm"), ErrorOrigin.LOCAL)
        )
        // همان استثنا در مسیرِ شبکه یعنی «پنل در دسترس نیست».
        assertEquals(
            ApiErrorKind.OFFLINE,
            ApiErrorMapper.kindOf(FileNotFoundException("backup.mrm"), ErrorOrigin.NETWORK)
        )
    }

    @Test fun `revoked SAF permission is reported as permission`() {
        assertEquals(
            ApiErrorKind.LOCAL_PERMISSION,
            ApiErrorMapper.kindOf(SecurityException("Permission Denial"), ErrorOrigin.LOCAL)
        )
    }

    // ── تفکیکِ علتِ خطای TLS (گزارشِ «ورود انجام نمی‌شود» — Secure connection failed) ──

    @Test fun `tls reason detects an incomplete certificate chain`() {
        // متنِ واقعیِ اندروید در این حالت همین است (واسط در زنجیره نیست).
        val e = java.io.IOException("Trust anchor for certification path not found.", java.security.cert.CertPathValidatorException())
        assertEquals(ApiErrorMapper.TlsReason.CHAIN, ApiErrorMapper.tlsReason(e))
    }

    @Test fun `tls reason detects a non-TLS endpoint`() {
        // سرورِ http یا پورتِ اشتباه: هندشیک با «wrong version number» می‌شکند.
        val e = javax.net.ssl.SSLException("Read error: ssl=0x7f: Failure in SSL library, usually a protocol error")
        assertEquals(ApiErrorMapper.TlsReason.PROTOCOL, ApiErrorMapper.tlsReason(e))
    }

    @Test fun `tls reason detects hostname and expiry problems`() {
        assertEquals(
            ApiErrorMapper.TlsReason.HOSTNAME,
            ApiErrorMapper.tlsReason(javax.net.ssl.SSLPeerUnverifiedException("Hostname panel.example.com not verified: No subject alternative names present"))
        )
        assertEquals(
            ApiErrorMapper.TlsReason.EXPIRED,
            ApiErrorMapper.tlsReason(javax.net.ssl.SSLHandshakeException("Certificate expired at Sun Oct 01 00:00:00 UTC 2023"))
        )
    }

    @Test fun `tls reason falls back to unknown for anything else`() {
        assertEquals(ApiErrorMapper.TlsReason.UNKNOWN, ApiErrorMapper.tlsReason(javax.net.ssl.SSLException("something else")))
        assertEquals(ApiErrorMapper.TlsReason.UNKNOWN, ApiErrorMapper.tlsReason(null))
    }
}
