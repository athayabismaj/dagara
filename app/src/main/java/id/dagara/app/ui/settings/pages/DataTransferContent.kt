package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Pilihan memasukkan dan mengunduh data. `null` = akun ini tidak boleh membuka halamannya. */
@Composable
internal fun ColumnScope.DataTransferContent(onImport: (() -> Unit)?, onExport: (() -> Unit)?, colors: DagaraColorTokens) {
    if (onImport != null) {
        SettingsCard(
            title = "Impor data",
            description = "Masukkan banyak produk, pelanggan, supplier, atau saldo awal sekaligus dari berkas.",
            colors = colors,
        ) {
            SettingsOutlineButton("Buka Impor data", onImport, colors, Modifier.fillMaxWidth().testTag("data-transfer-import"))
        }
    }
    if (onExport != null) {
        SettingsCard(
            title = "Ekspor data",
            description = "Unduh laporan untuk dibuka di Excel.",
            colors = colors,
        ) {
            SettingsOutlineButton("Buka Ekspor data", onExport, colors, Modifier.fillMaxWidth().testTag("data-transfer-export"))
        }
    }
}

@Composable
internal fun DataTransferRoute(host: SettingsPageHost, onImport: (() -> Unit)?, onExport: (() -> Unit)?) {
    val colors = rememberDagaraColors()
    host.Frame("Impor & ekspor data", colors) { DataTransferContent(onImport, onExport, colors) }
}

@Preview(widthDp = 412, heightDp = 500)
@Composable
private fun DataTransferPreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Impor & ekspor data", sidebar = null, colors = colors, onBack = {}) {
            DataTransferContent({}, {}, colors)
        }
    }
}
