package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors

/** Pesanan kasir ini yang belum pasti tersimpan; [onCheck] membuka daftar parkir untuk memeriksanya, kecuali saat aplikasi terkunci. */
@Immutable
internal data class UncertainOrders(val count: Int = 0, val canCheck: Boolean = true, val onCheck: () -> Unit = {})

internal val LocalUncertainOrders = staticCompositionLocalOf { UncertainOrders() }

internal fun uncertainOrdersReminderText(count: Int): String =
    "Masih ada $count pesanan yang belum pasti tersimpan. Periksa dulu supaya barangnya tidak terjual dua kali. " +
        "Catatannya tetap ada di HP ini dan hanya bisa dilanjutkan oleh akun kamu."

/** Ditampilkan sebelum tutup shift dan keluar akun; tidak muncul bila semua pesanan sudah pasti. */
@Composable
internal fun UncertainOrdersReminder(onLeave: () -> Unit, modifier: Modifier = Modifier) {
    val orders = LocalUncertainOrders.current
    if (orders.count <= 0) return
    val colors = LocalDagaraColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.latarKuning)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = if (orders.canCheck) 0.dp else 10.dp)
            .testTag("uncertain-orders-reminder"),
    ) {
        Text(
            text = uncertainOrdersReminderText(orders.count),
            style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksPeringatan),
        )
        if (!orders.canCheck) return@Column
        TextButton(
            onClick = {
                onLeave()
                orders.onCheck()
            },
            colors = ButtonDefaults.textButtonColors(contentColor = colors.teksPeringatan),
            modifier = Modifier.heightIn(min = 48.dp).testTag("uncertain-orders-check"),
        ) {
            Text(
                text = "Periksa dulu",
                style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = colors.teksPeringatan),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UncertainOrdersReminderPreview() {
    DagaraTheme {
        CompositionLocalProvider(LocalUncertainOrders provides UncertainOrders(2)) {
            UncertainOrdersReminder(onLeave = {})
        }
    }
}
