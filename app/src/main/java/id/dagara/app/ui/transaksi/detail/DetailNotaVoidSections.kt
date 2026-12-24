package id.dagara.app.ui.transaksi.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.PurchaseVoid
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.detail.components.DetailKeyValueCard
import id.dagara.app.ui.transaksi.detail.components.DetailSectionTitle
import java.time.LocalDate

/** Siapa membatalkan nota ini, kapan, dan alasannya. */
@Composable
internal fun DetailNotaVoidInfo(
    void: PurchaseVoid,
    today: LocalDate,
    colors: DagaraColorTokens,
) {
    Column(
        modifier = Modifier.testTag("detail-nota-void-info"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailSectionTitle(title = "Pembatalan", colors = colors)
        DetailKeyValueCard(
            rows = buildList {
                void.voidNumber.takeIf(String::isNotBlank)?.let { add("No. pembatalan" to it) }
                void.reason.takeIf(String::isNotBlank)?.let { add("Alasan" to it) }
                void.voidedByName.takeIf(String::isNotBlank)?.let { add("Dibatalkan oleh" to it) }
                void.voidedAt.takeIf(String::isNotBlank)?.let { add("Waktu" to formatRelativeDateTime(it, today)) }
            },
            colors = colors,
        )
    }
}
