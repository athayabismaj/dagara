package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.DataExportJob
import com.tbterminal.app.data.model.DataExportStatus
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.util.Locale

@Composable
internal fun CsvDelimiterSelectorCard(
    selectedDelimiter: CsvDelimiterOption,
    onSelectDelimiter: (CsvDelimiterOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Pemisah kolom CSV",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CsvDelimiterOption.entries.forEach { option ->
                val selected = option == selectedDelimiter
                val label = if (option == CsvDelimiterOption.SEMICOLON) {
                    "Titik koma ( ; ) · Excel"
                } else {
                    "Koma ( , ) · Standar"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) BrandTint else ChipBg)
                        .border(
                            width = 1.dp,
                            color = if (selected) Brand else OwnerBorder,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable(role = Role.RadioButton) { onSelectDelimiter(option) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("data-export-delimiter-${option.queryValue}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = ownerTextStyle(
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Brand else Ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun OwnerFullDataExportSection(
    jobs: List<DataExportJob>,
    isLoading: Boolean,
    isRequesting: Boolean,
    isPolling: Boolean,
    downloadingExportId: String?,
    featureDisabled: Boolean,
    onRequestExport: () -> Unit,
    onRefreshStatus: (String) -> Unit,
    onDownloadZip: (DataExportJob) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasInProgress = jobs.any { it.status.isInProgress }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("full-data-export-section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ekspor data lengkap (ZIP)",
                    style = ownerTextStyle(
                        fontSize = 15.5.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    ),
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "Mengunduh seluruh arsip data usaha (UU PDP) dalam satu berkas ZIP.",
                    style = ownerTextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                    ),
                )
            }
            if (isPolling || isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Brand,
                )
            }
        }

        if (featureDisabled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChipBg)
                    .padding(12.dp)
                    .testTag("full-data-export-disabled"),
            ) {
                Text(
                    text = "Fitur ekspor data lengkap belum diaktifkan di server ini. Hubungi administrator untuk mengaktifkan penyimpanan ekspor.",
                    style = ownerTextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted,
                    ),
                )
            }
        } else {
            Button(
                onClick = onRequestExport,
                enabled = !isRequesting && !hasInProgress,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .testTag("full-data-export-request-btn"),
            ) {
                if (isRequesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = OnBrand,
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Mengirim permintaan...")
                } else if (hasInProgress) {
                    Text("Pembuatan arsip sedang diproses...")
                } else {
                    Text("Buat arsip ZIP data lengkap")
                }
            }
        }

        if (jobs.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(OwnerDivider))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                jobs.forEach { job ->
                    DataExportJobRow(
                        job = job,
                        isDownloading = downloadingExportId == job.id,
                        onRefresh = { onRefreshStatus(job.id) },
                        onDownload = { onDownloadZip(job) },
                        onRequestNew = onRequestExport,
                    )
                }
            }
        }
    }
}

@Composable
private fun DataExportJobRow(
    job: DataExportJob,
    isDownloading: Boolean,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
    onRequestNew: () -> Unit,
) {
    val (statusLabel, statusBg, statusFg) = when (job.status) {
        DataExportStatus.PENDING -> Triple("Menunggu antrean", ChipBg, Muted)
        DataExportStatus.PROCESSING -> Triple("Sedang disiapkan", BrandTint, Brand)
        DataExportStatus.READY -> Triple("Siap diunduh", Color(0xFFE8F5E9), OwnerGreenInk)
        DataExportStatus.FAILED -> Triple("Gagal", Color(0xFFFDECEA), FieldErrorColor)
        DataExportStatus.EXPIRED -> Triple("Kedaluwarsa", Color(0xFFFFF4E5), OwnerAmberInk)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg.copy(alpha = 0.45f))
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("full-data-export-job-${job.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Arsip ${job.format.ifBlank { "ZIP" }} · ${formatLaporanTimestamp(job.createdAt)}",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                ),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(statusBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = statusLabel,
                    style = ownerTextStyle(
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusFg,
                    ),
                )
            }
        }

        val sizeText = job.sizeBytes?.let(::formatExportSizeBytes)
        val expiresText = job.expiresAt?.let(::formatLaporanTimestamp)
        val detailParts = buildList {
            if (!job.requestedByName.isNullOrBlank()) add("Diminta oleh ${job.requestedByName}")
            if (sizeText != null) add(sizeText)
            if (expiresText != null && job.status == DataExportStatus.READY) add("Berlaku s.d. $expiresText")
        }
        if (detailParts.isNotEmpty()) {
            Text(
                text = detailParts.joinToString(" · "),
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                ),
            )
        }
        if (!job.errorMessage.isNullOrBlank() && job.status == DataExportStatus.FAILED) {
            Text(
                text = job.errorMessage,
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = FieldErrorColor,
                ),
            )
        }

        when (job.status) {
            DataExportStatus.READY -> {
                Button(
                    onClick = onDownload,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .testTag("full-data-export-download-${job.id}"),
                ) {
                    Text(if (isDownloading) "Mengunduh arsip..." else "Simpan arsip ZIP")
                }
            }
            DataExportStatus.PENDING, DataExportStatus.PROCESSING -> {
                OutlinedButton(
                    onClick = onRefresh,
                    border = BorderStroke(1.dp, OwnerBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                ) {
                    Text("Perbarui status sekarang", color = Brand, fontSize = 12.5.sp)
                }
            }
            DataExportStatus.EXPIRED, DataExportStatus.FAILED -> {
                OutlinedButton(
                    onClick = onRequestNew,
                    border = BorderStroke(1.dp, OwnerBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                ) {
                    Text("Buat arsip ulang", color = Brand, fontSize = 12.5.sp)
                }
            }
        }
    }
}

private fun formatExportSizeBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
