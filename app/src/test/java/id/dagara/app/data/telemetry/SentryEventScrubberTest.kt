package id.dagara.app.data.telemetry

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.Request
import io.sentry.protocol.SentryException
import io.sentry.protocol.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SentryEventScrubberTest {

    @Test
    fun initIfEnabledReturnsFalseWhenDebugOrDsnBlank() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertFalse(SentryCrashReporter.isTelemetryActive(isDebug = true, dsn = "https://abc@o1.ingest.sentry.io/1"))
        assertFalse(SentryCrashReporter.isTelemetryActive(isDebug = false, dsn = ""))
        assertFalse(SentryCrashReporter.isTelemetryActive(isDebug = false, dsn = "   "))
        assertTrue(SentryCrashReporter.isTelemetryActive(isDebug = false, dsn = "https://abc@o1.ingest.sentry.io/1"))

        assertFalse(
            SentryCrashReporter.initIfEnabled(
                context = context,
                isDebug = true,
                dsn = "https://abc@o1.ingest.sentry.io/1",
            )
        )
        assertFalse(
            SentryCrashReporter.initIfEnabled(
                context = context,
                isDebug = false,
                dsn = "",
            )
        )
    }

    @Test
    fun scrubEventStripsPiiCredentialsHeadersBodyQueryAndTransactionData() {
        val event = SentryEvent().apply {
            user = User().apply {
                id = "usr-1"
                email = "kasir@tokobesi.id"
                username = "kasir1"
                ipAddress = "192.168.1.50"
            }
            request = Request().apply {
                method = "POST"
                url = "https://api.dagara.id/api/v1/sales/checkout?customerName=Budi&token=secret123"
                queryString = "customerName=Budi&token=secret123"
                data = """{"pin":"123456","total":500000,"customerPhone":"081234567890"}"""
                cookies = "session=abc"
                headers = mutableMapOf(
                    "Authorization" to "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1MSJ9.sig123456",
                    "Cookie" to "refresh=xyz",
                    "X-Device-Id" to "android-abc",
                    "X-App-Version" to "1.0.0",
                )
            }
            message = Message().apply {
                formatted = "Auth failed Authorization: Bearer secretToken123 for Budi (081234567890 / budi@mail.com) pin=123456"
            }
            exceptions = mutableListOf(
                SentryException().apply {
                    value = "Token eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1MSJ9.sig123456 rejected for password=rahasia"
                }
            )
            setTag(SentryCrashReporter.TAG_APP_VERSION, "1.0.0")
            setTag(SentryCrashReporter.TAG_TERMINAL_CODE, "T01")
            setTag(SentryCrashReporter.TAG_ENVIRONMENT, "staging")
            setTag("customer_phone", "081234567890")

            setExtra("access_token", "tok-abc")
            setExtra("customer_name", "Pak Slamet")
            setExtra("customer_phone", "081298765432")
            setExtra("customer_email", "slamet@example.com")
            setExtra("pin", "654321")
            setExtra("password", "supersecret")
            setExtra("transaction_items", listOf("Semen 40kg x 10"))
            setExtra("total", 950000)
            setExtra("safe_code", "ERR_SYNC_TIMEOUT")
        }

        val scrubbed = SentryEventScrubber.scrubEvent(event)

        // User PII cleared
        assertNull(scrubbed.user)

        // Request body, query, cookies, and auth headers stripped
        val req = scrubbed.request!!
        assertEquals("https://api.dagara.id/api/v1/sales/checkout", req.url)
        assertNull(req.queryString)
        assertNull(req.data)
        assertNull(req.cookies)
        assertFalse(req.headers!!.containsKey("Authorization"))
        assertFalse(req.headers!!.containsKey("Cookie"))
        assertEquals("1.0.0", req.headers!!["X-App-Version"])

        // Message & exception scrubbed
        val formattedMsg = scrubbed.message!!.formatted!!
        assertFalse(formattedMsg.contains("secretToken123"))
        assertFalse(formattedMsg.contains("081234567890"))
        assertFalse(formattedMsg.contains("budi@mail.com"))
        assertFalse(formattedMsg.contains("123456"))

        val exMsg = scrubbed.exceptions!!.first().value!!
        assertFalse(exMsg.contains("eyJhbGciOi"))
        assertFalse(exMsg.contains("rahasia"))

        // Safe tags preserved, sensitive tag dropped
        assertEquals("1.0.0", scrubbed.tags!![SentryCrashReporter.TAG_APP_VERSION])
        assertEquals("T01", scrubbed.tags!![SentryCrashReporter.TAG_TERMINAL_CODE])
        assertEquals("staging", scrubbed.tags!![SentryCrashReporter.TAG_ENVIRONMENT])
        assertFalse(scrubbed.tags!!.containsKey("customer_phone"))

        // Sensitive extras redacted, non-PII diagnostic retained
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["access_token"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["customer_name"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["customer_phone"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["customer_email"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["pin"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["password"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["transaction_items"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.extras!!["total"])
        assertEquals("ERR_SYNC_TIMEOUT", scrubbed.extras!!["safe_code"])
    }

    @Test
    fun scrubBreadcrumbStripsQueryStringsTokensAndCustomerFields() {
        val breadcrumb = Breadcrumb().apply {
            message = "HTTP POST Bearer tok1234567890"
            setData("url", "https://api.dagara.id/api/v1/customers?phone=08123456789")
            setData("Authorization", "Bearer abcdef")
            setData("customerName", "Bu Ani")
            setData("status_code", 200)
        }

        val scrubbed = SentryEventScrubber.scrubBreadcrumb(breadcrumb)

        assertFalse(scrubbed.message!!.contains("tok1234567890"))
        assertEquals("https://api.dagara.id/api/v1/customers", scrubbed.data["url"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.data["Authorization"])
        assertEquals(SentryEventScrubber.REDACTED, scrubbed.data["customerName"])
        assertEquals(200, scrubbed.data["status_code"])
    }
}
