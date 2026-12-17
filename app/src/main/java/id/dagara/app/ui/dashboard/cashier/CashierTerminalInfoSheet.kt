package id.dagara.app.ui.dashboard.cashier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerGreenInk

@Composable
fun CashierTerminalInfoModalSheet(
    userName: String,
    storeName: String = "",
    terminalCode: String = AppBranding.UNREGISTERED_TERMINAL_LABEL,
    syncBadgeCount: Int = 0,
    onSyncDataClick: () -> Unit = {},
    onDismiss: () -> Unit
) {
    id.dagara.app.ui.components.AppSheetModal(
        title = "Detail Terminal Kasir",
        subtitle = "Online · Sinkronisasi Berjalan",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            id.dagara.app.ui.components.AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Tutup",
                onPrimaryClick = onDismiss,
                secondaryText = if (syncBadgeCount > 0) "Sinkron Data ($syncBadgeCount)" else "Sinkron Data",
                onSecondaryClick = {
                    onDismiss()
                    onSyncDataClick()
                },
                secondaryWeight = 1.2f,
                primaryWeight = 1f
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandTint)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STATUS JARINGAN & TERMINAL",
                        style = ownerTextStyle(
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Muted,
                            letterSpacing = 0.5.sp
                        )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ONLINE",
                            style = ownerTextStyle(
                                fontSize = 14.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = OwnerGreenInk
                            )
                        )
                        Text(
                            text = "· Tersambung Cloud Server",
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Muted
                            )
                        )
                    }
                    Text(
                        text = "Transaksi kasir otomatis tersinkronisasi langsung ke cloud dan data stok terintegrasi real-time.",
                        style = ownerTextStyle(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                }
            }

            // List Info Cards
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TerminalDetailRow(
                    label = "Nama Toko",
                    value = storeName.trim().ifBlank { "-" },
                    subValue = ""
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "ID Terminal",
                                style = ownerTextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Muted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$terminalCode ",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink
                                    )
                                )
                                Text(
                                    text = "(Kasir)",
                                    style = ownerTextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Muted
                                    )
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "Versi Aplikasi",
                                style = ownerTextStyle(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Muted
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "v1.0.0 ",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink
                                    )
                                )
                                Text(
                                    text = "(Build 1)",
                                    style = ownerTextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = OwnerGreenInk
                                    )
                                )
                            }
                        }
                    }
                }

                TerminalDetailRow(
                    label = "Perangkat & IP",
                    value = "Terminal Android POS",
                    subValue = "(Online)"
                )

                TerminalDetailRow(
                    label = "Kasir Bertugas",
                    value = userName.ifBlank { "Kasir" },
                    subValue = "(Shift Aktif)"
                )
            }
        }
    }
}

@Composable
private fun TerminalDetailRow(
    label: String,
    value: String,
    subValue: String = ""
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
                if (subValue.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = subValue,
                        style = ownerTextStyle(
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                }
            }
        }
    }
}
