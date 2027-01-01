package id.dagara.app.ui.settings

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.AuthTenantDto
import id.dagara.app.data.remote.dto.DocumentSettingsResponseDto
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.dto.SettingsOutletDto
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.dto.UpdateSettingsV1RequestDto
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.OutletV1Dto
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.UpdateOutletV1RequestDto
import id.dagara.app.data.remote.v1.UpdateTenantProfileV1RequestDto
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Meniru server: `PUT /outlets/{id}` mengosongkan alamat, telepon, dan teks struk yang tidak dikirim. */
internal class FakeSettingsServer : SettingsV1Api {
    var isDown = false
    var failOutletUpdate = false
    var settingsPuts = 0
    var outletPuts = 0
    var tenantPuts = 0
    var businessName = "Maju Jaya"
    var logoUrl: String? = null

    private fun ensureUp() {
        if (isDown) throw java.io.IOException("connect timed out")
    }
    var settings = SettingsDataDto(
        tenantId = "ten-1",
        cashierDiscountLimitPct = 15.0,
        taxEnabled = true,
        taxRate = 11.0,
        npwp = "01.234",
        offlinePinValidDays = 30,
        managerApprovalTtlMinutes = 12,
        outlet = SettingsOutletDto(
            id = "out-1",
            code = "01",
            name = "TB Lama",
            address = "Jl. Lama 1",
            phone = "0812",
            branchLabel = "Cabang Utara",
            receiptHeader = "Header lama",
            receiptFooter = "Footer lama",
            showLogoOnReceipt = true,
        ),
    )

    override suspend fun getSettings(): Response<ApiEnvelope<SettingsDataDto>> {
        ensureUp()
        return Response.success(ApiEnvelope(data = settings))
    }

    override suspend fun updateSettings(request: UpdateSettingsV1RequestDto): Response<ApiEnvelope<SettingsDataDto>> {
        settingsPuts++
        settings = settings.copy(
            cashierDiscountLimitPct = request.cashierDiscountLimitPct,
            taxEnabled = request.taxEnabled,
            taxRate = request.taxRate,
            taxMode = request.taxMode,
            taxLabel = request.taxLabel,
            npwp = request.npwp,
            cashRoundingUnit = request.cashRoundingUnit,
            cashRoundingRule = request.cashRoundingRule,
            offlinePinValidDays = request.offlinePinValidDays,
            managerApprovalTtlMinutes = request.managerApprovalTtlMinutes,
        )
        return Response.success(ApiEnvelope(data = settings))
    }

    override suspend fun getDocumentSettings(): Response<ApiEnvelope<DocumentSettingsResponseDto>> = error("unused")
    override suspend fun updateDocumentSettings(request: JsonObject): Response<ApiEnvelope<DocumentSettingsResponseDto>> =
        error("unused")
    override suspend fun updateTenantProfile(request: UpdateTenantProfileV1RequestDto): Response<ApiEnvelope<AuthTenantDto>> {
        ensureUp()
        tenantPuts++
        businessName = request.name
        return Response.success(
            ApiEnvelope(data = AuthTenantDto(id = "ten-1", code = "MAJU", name = businessName, timezone = "Asia/Jakarta", status = "ACTIVE")),
        )
    }
    override suspend fun getMyTerminal(deviceId: String?): Response<ApiEnvelope<TerminalV1Dto?>> = error("unused")

    val outlets = object : OutletV1Api {
        override suspend fun updateOutlet(id: String, request: UpdateOutletV1RequestDto): Response<ApiEnvelope<OutletV1Dto>> {
            if (failOutletUpdate) throw java.io.IOException("connect timed out")
            ensureUp()
            outletPuts++
            val outlet = settings.outlet.copy(
                name = request.name,
                address = request.address,
                phone = request.phone,
                receiptHeader = request.receiptHeader,
                receiptFooter = request.receiptFooter,
                showLogoOnReceipt = request.showLogoOnReceipt ?: settings.outlet.showLogoOnReceipt,
                branchLabel = request.branchLabel ?: settings.outlet.branchLabel,
            )
            settings = settings.copy(outlet = outlet)
            return Response.success(
                ApiEnvelope(
                    data = OutletV1Dto(
                        id = id,
                        code = outlet.code,
                        name = outlet.name,
                        address = outlet.address,
                        phone = outlet.phone,
                        branchLabel = outlet.branchLabel,
                        receiptHeader = outlet.receiptHeader,
                        receiptFooter = outlet.receiptFooter,
                        showLogoOnReceipt = outlet.showLogoOnReceipt,
                    ),
                ),
            )
        }

        override suspend fun listOutlets(): Response<ApiEnvelope<List<OutletV1Dto>>> = error("unused")
        override suspend fun getOutlet(id: String): Response<ApiEnvelope<OutletV1Dto>> = error("unused")
        override suspend fun uploadReceiptLogo(id: String, file: MultipartBody.Part): Response<ApiEnvelope<OutletV1Dto>> {
            ensureUp()
            logoUrl = "/api/v1/outlets/$id/receipt-logo"
            settings = settings.copy(outlet = settings.outlet.copy(receiptLogoUrl = logoUrl))
            val outlet = settings.outlet
            return Response.success(
                ApiEnvelope(
                    data = OutletV1Dto(id = id, name = outlet.name, showLogoOnReceipt = outlet.showLogoOnReceipt, receiptLogoUrl = logoUrl),
                ),
            )
        }
        override suspend fun downloadReceiptLogo(id: String, ifNoneMatch: String?): Response<ResponseBody> = notFound()
        override suspend fun deleteReceiptLogo(id: String): Response<Unit> {
            ensureUp()
            logoUrl = null
            settings = settings.copy(outlet = settings.outlet.copy(receiptLogoUrl = null))
            return Response.success(Unit)
        }
        override suspend fun uploadQris(id: String, file: MultipartBody.Part): Response<ApiEnvelope<OutletV1Dto>> =
            error("unused")
        override suspend fun downloadQris(id: String, ifNoneMatch: String?): Response<ResponseBody> = notFound()
        override suspend fun deleteQris(id: String): Response<Unit> = error("unused")

        private fun notFound(): Response<ResponseBody> =
            Response.error(404, "{}".toResponseBody("application/json".toMediaType()))
    }
}
