package com.tbterminal.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.v1.TerminalDeviceHistoryItem
import com.tbterminal.app.ui.components.AppAlertDialog
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.TbError
import com.tbterminal.app.ui.theme.TbGreen
import com.tbterminal.app.ui.theme.TbGreenLight
import com.tbterminal.app.ui.theme.TbOutline
import com.tbterminal.app.ui.theme.TbSurfaceMuted
import com.tbterminal.app.ui.theme.TbText
import com.tbterminal.app.ui.theme.TbTextMuted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun TerminalDeviceHistoryDialog(
    terminalCode: String,
    timezone: String,
    items: List<TerminalDeviceHistoryItem>,
    isLoading: Boolean,
    errorMessage: String?,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        title = "Riwayat Perangkat • Kode $terminalCode",
        onDismiss = onDismiss,
        confirmText = "Tutup",
        onConfirm = onDismiss,
        dismissText = null,
        dialogTestTag = "terminal-device-history-dialog",
        confirmTestTag = "terminal-device-history-close",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontSize = 12.sp,
                    color = TbError,
                    modifier = Modifier.testTag("terminal-device-history-error"),
                )
            }
            if (isLoading && items.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Brand,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Memuat riwayat perangkat...", fontSize = 12.sp, color = TbTextMuted)
                }
            } else if (items.isEmpty() && errorMessage.isNullOrBlank()) {
                Text(
                    text = "Belum ada riwayat perangkat untuk terminal ini.",
                    fontSize = 12.sp,
                    color = TbTextMuted,
                    modifier = Modifier.testTag("terminal-device-history-empty"),
                )
            } else {
                items.forEach { item ->
                    val isCurrent = item.validTo.isNullOrBlank()
                    Surface(
                        color = TbSurfaceMuted,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isCurrent) TbGreen else TbOutline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.deviceId,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TbText,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isCurrent) {
                                    Surface(
                                        color = TbGreenLight,
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text(
                                            text = "Aktif saat ini",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TbGreen,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Mulai: ${formatHistoryTimestamp(item.validFrom, timezone)}",
                                fontSize = 11.sp,
                                color = TbTextMuted,
                            )
                            Text(
                                text = if (isCurrent) {
                                    "Selesai: Masih aktif"
                                } else {
                                    "Selesai: ${formatHistoryTimestamp(item.validTo, timezone)}"
                                },
                                fontSize = 11.sp,
                                color = TbTextMuted,
                            )
                            val actor = item.changedByName?.takeIf { it.isNotBlank() }
                                ?: item.changedBy?.takeIf { it.isNotBlank() }
                                ?: "-"
                            Text(
                                text = "Diubah oleh: $actor",
                                fontSize = 11.sp,
                                color = TbTextMuted,
                            )
                        }
                    }
                }
                if (hasMore) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = onLoadMore,
                        enabled = !isLoading,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("terminal-device-history-load-more"),
                    ) {
                        Text(
                            text = if (isLoading) "Memuat..." else "Muat lagi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand,
                        )
                    }
                }
            }
        }
    }
}

private val DEVICE_HISTORY_LOCALE: Locale = Locale.forLanguageTag("id-ID")
private val DEVICE_HISTORY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", DEVICE_HISTORY_LOCALE)

internal fun formatHistoryTimestamp(isoString: String?, timezone: String): String {
    val raw = isoString?.trim()?.takeIf { it.isNotEmpty() } ?: return "-"
    return runCatching {
        val zone = runCatching { ZoneId.of(timezone.ifBlank { "Asia/Jakarta" }) }
            .getOrElse { ZoneId.of("Asia/Jakarta") }
        Instant.parse(raw).atZone(zone).format(DEVICE_HISTORY_FORMATTER)
    }.getOrElse { raw }
}
