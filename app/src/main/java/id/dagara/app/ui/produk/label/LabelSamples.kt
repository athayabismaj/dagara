package id.dagara.app.ui.produk.label

import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJob
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.data.printer.label.LabelOwner
import id.dagara.app.data.printer.label.LabelQueue
import id.dagara.app.domain.pricing.PricingSettings
import java.math.BigDecimal

/** Contoh data untuk preview dan screenshot. */
internal fun sampleLabelProducts(): List<LabelProduct> = listOf(
    LabelProduct("p1", "Acian Instan MU-301 40kg", "SMN-005", "Sak", "Semen & Perekat", LabelRetail(108_000, 108_000)),
    LabelProduct("p2", "Asbes Gelombang Kecil 180x105", "ATP-005", "Lembar", "Atap & Seng", LabelRetail(58_000, 52_200)),
    LabelProduct("p3", "Baja Ringan Kanal C75 0.75mm 6m", "BSI-004", "Batang", "Besi & Baja", LabelRetail(105_000, 105_000)),
    LabelProduct("p4", "Balok Meranti 6x12 4m", "KYU-005", "Batang", "Kayu & Triplek", LabelRetail(165_000, 165_000)),
    LabelProduct("p5", "Bata Ringan Hebel 10cm", "PSR-005", "Pcs", "Pasir & Agregat", LabelRetail(9_500, 9_500)),
    LabelProduct("p6", "Batu Belah Pondasi", "PSR-004", "Kubik", "Pasir & Agregat", LabelRetail(295_000, 295_000)),
)

internal fun sampleLabelStore() = LabelStore(
    "Toko Bangunan Demo · Pusat",
    PricingSettings(taxEnabled = true, taxRate = BigDecimal("11"), taxLabel = "PPN"),
)

internal fun sampleCetakLabel() = CetakLabelState(
    isOpen = true,
    data = LabelData(sampleLabelProducts()[1], sampleLabelStore(), loadedAtMillis = 0),
)

internal fun sampleLabelMassal(step: LabelStep = LabelStep.CHOOSE) = LabelMassalState(
    step = step,
    isLoading = false,
    products = sampleLabelProducts(),
    store = sampleLabelStore(),
    selectedIds = setOf("p1", "p2", "p3"),
    copies = 2,
    specialCopies = if (step == LabelStep.ARRANGE) mapOf("p3" to 5) else emptyMap(),
)

internal fun sampleLabelJob(
    sent: Int = 3,
    status: LabelJobStatus = LabelJobStatus.STOPPED,
    error: PrinterErrorReason? = null,
): LabelJob {
    val store = sampleLabelStore()
    val items = sampleLabelProducts().take(3).map { it.toQueueItem(store, withPrice = true, copies = 5) }
    return LabelJob(LabelOwner("t1", "u1"), LabelQueue("q1", 0, store.name, asImage = true, items, sent), status, error)
}
