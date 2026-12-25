package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.cashier.session.components.CashierBukaShiftView
import id.dagara.app.ui.theme.DagaraTheme

@Preview(name = "Fase 1 - Shift Belum Dibuka (Buka Shift Screen)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PreviewCashierBukaShiftScreen() {
    DagaraTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFF8FAF9)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                CashierBukaShiftView(
                    cashierName = "Budi Santoso",
                    terminalName = "Terminal Barokah Jaya",
                    openingCashInput = "200000",
                    onOpeningCashChanged = {},
                    onOpenSession = {},
                    isSubmitting = false
                )
            }
        }
    }
}
