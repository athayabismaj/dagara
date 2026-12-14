package id.dagara.app.data.remote

import id.dagara.app.data.remote.v1.ProductPriceTierV1Dto
import id.dagara.app.data.remote.v1.ProductV1Dto
import id.dagara.app.data.sync.SyncErrorCategory
import id.dagara.app.data.sync.SyncErrorClassifier
import java.math.BigDecimal
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoApiEnvelopeAndErrorParserTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun deserializesSuccessEnvelopeWithWholeRupiahLongAndDecimalQuantity() {
        val raw = """
            {
              "data": {
                "id": "prod-1",
                "sku": "SEM-001",
                "name": "Semen 50kg",
                "priceRetail": 68500,
                "priceContractor": 66000,
                "minStock": "12.500",
                "secondaryUnitFactor": "40",
                "priceTiers": [
                  { "id": "t-1", "minQty": "10.25", "unitPrice": 64000 }
                ],
                "updatedAt": "2026-12-09T05:00:00Z"
              },
              "meta": {
                "requestId": "req-123",
                "total": 1
              }
            }
        """.trimIndent()

        val decoded = json.decodeFromString(ApiEnvelope.serializer(ProductV1Dto.serializer()), raw)
        val product = decoded.data!!

        assertEquals(68500L, product.priceRetail)
        assertEquals(BigDecimal("12.500"), product.minStock)
        assertEquals(BigDecimal("40"), product.secondaryUnitFactor)
        assertEquals(ProductPriceTierV1Dto("t-1", BigDecimal("10.25"), 64000L), product.priceTiers.single())
        assertEquals("req-123", decoded.meta?.get("requestId")?.toString()?.trim('"'))
        assertEquals(1L, decoded.paginationMeta()?.total)
    }

    @Test
    fun parsesGoErrorEnvelopeAndMapsPolicyCodesWithoutTextMatching() {
        val planLimit = ApiErrorParser.parse(
            httpStatus = 409,
            rawBody = """
                {
                  "error": {
                    "code": "PLAN_LIMIT_REACHED",
                    "message": "Outlet quota exceeded",
                    "details": {
                      "resource": "outlets",
                      "current": 3,
                      "limit": 3,
                      "retryable": false
                    }
                  },
                  "requestId": "req-plan-1"
                }
            """.trimIndent(),
        )
        assertEquals(ApiErrorCodes.PLAN_LIMIT_REACHED, planLimit.code)
        assertEquals("req-plan-1", planLimit.requestId)
        assertEquals("outlets", planLimit.planLimitResource)
        assertEquals(3L, planLimit.planLimitCurrent)
        assertEquals(3L, planLimit.planLimitMax)
        assertEquals(false, planLimit.retryable)
        val planMessage = UserFacingErrorMapper.message(
            httpStatus = 409,
            code = planLimit.code,
            backendMessage = planLimit.message,
            parsedError = planLimit,
        )
        assertTrue(planMessage.contains("outlets"))
        assertTrue(planMessage.contains("3/3"))

        val tenantSel = ApiErrorParser.parse(
            httpStatus = 409,
            rawBody = """
                {
                  "error": {
                    "code": "TENANT_SELECTION_REQUIRED",
                    "message": "Pilih usaha",
                    "details": {
                      "tenants": [
                        {"id": "t1", "code": "toko1", "name": "Toko Jaya", "status": "ACTIVE"},
                        {"id": "t2", "code": "toko2", "name": "Toko Makmur", "status": "ACTIVE"}
                      ]
                    }
                  }
                }
            """.trimIndent(),
        )
        assertEquals(ApiErrorCodes.TENANT_SELECTION_REQUIRED, tenantSel.code)
        assertEquals(2, tenantSel.tenants.size)
        assertEquals("toko2", tenantSel.tenants[1].code)
        assertEquals("Toko Makmur", tenantSel.tenants[1].name)

        val pinLocked = ApiErrorParser.parse(
            httpStatus = 423,
            rawBody = """
                {
                  "error": {
                    "code": "PIN_LOCKED",
                    "message": "locked",
                    "details": {
                      "retryAfterSeconds": 120,
                      "lockedUntil": "2026-12-09T10:02:00Z"
                    }
                  }
                }
            """.trimIndent(),
        )
        assertEquals(ApiErrorCodes.PIN_LOCKED, pinLocked.code)
        assertEquals(120L, pinLocked.retryAfterSeconds)
        assertEquals("2026-12-09T10:02:00Z", pinLocked.lockedUntil)

        val retryHeaderFallback = ApiErrorParser.parse(
            httpStatus = 423,
            rawBody = """{"error":{"code":"PIN_LOCKED","message":"locked"}}""",
            retryAfterHeader = "45",
        )
        assertEquals(45L, retryHeaderFallback.retryAfterSeconds)

        val maxAttempts = ApiErrorParser.parse(
            httpStatus = 403,
            rawBody = """{"error":{"code":"PIN_MAX_ATTEMPTS_EXCEEDED","message":"max"}}""",
        )
        assertTrue(maxAttempts.forceLogout)
        assertEquals(ApiErrorCodes.PIN_MAX_ATTEMPTS_EXCEEDED, maxAttempts.code)
    }

    @Test
    fun misleadingErrorMessagesDoNotOverrideCodeBasedClassification() {
        val misleadingNetwork = ApiErrorParser.parse(
            httpStatus = 422,
            rawBody = """{"error":{"code":"VALIDATION_ERROR","message":"koneksi internet timeout server offline"}}""",
        )
        assertEquals(ApiErrorCodes.VALIDATION_ERROR, misleadingNetwork.code)
        assertFalse(UserFacingErrorMapper.isNetworkErrorCode(misleadingNetwork.code))

        val businessRuleTextOn503 = SyncErrorClassifier.classify(
            httpCode = 422,
            message = "violates business rule in database",
            errorCode = "VALIDATION_ERROR",
            retryable = false,
        )
        assertEquals(SyncErrorCategory.VALIDATION, businessRuleTextOn503.category)

        val retryableTrue = SyncErrorClassifier.classify(
            httpCode = 400,
            message = "anything",
            errorCode = "TEMP_GATEWAY",
            retryable = true,
        )
        assertEquals(SyncErrorCategory.NETWORK, retryableTrue.category)

        assertNull(
            ApiErrorParser.parse(426, """{"error":{"code":"APP_UPDATE_REQUIRED","message":"Perbarui"}}""")
                .planLimitResource
        )
    }
}
