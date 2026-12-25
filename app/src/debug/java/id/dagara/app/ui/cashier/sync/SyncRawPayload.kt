package id.dagara.app.ui.cashier.sync

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.ui.theme.LocalDagaraColors

/** Isi kiriman mentah, hanya di aplikasi debug untuk pengembang. */
@Composable
internal fun SyncRawPayloadButton(item: CashierSyncItemUi, onShare: (String) -> Unit) {
    val payload = item.payloadJson?.takeIf(String::isNotBlank) ?: return
    TextButton(onClick = { onShare(payload) }) {
        Text("Data mentah (pengembang)", color = LocalDagaraColors.current.teksKedua)
    }
}
