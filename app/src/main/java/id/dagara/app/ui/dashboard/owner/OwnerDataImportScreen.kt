package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.repository.v1.CsvImportPreviewData
import id.dagara.app.data.repository.v1.CsvImportRowError
import id.dagara.app.data.repository.v1.CsvImportType
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.csvimport.CsvImportUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun OwnerDataImportScreen(
    uiState: CsvImportUiState,
    onSelectType: (CsvImportType) -> Unit,
    onSelectOutlet: (String) -> Unit,
    onDownloadTemplateClick: () -> Unit,
    onPickCsvClick: () -> Unit,
    onCommitImportClick: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    Box(modifier = modifier.fillMaxSize()) {
        OwnerSecondaryLazyDetailScaffold(
            title = "Impor data",
            listTestTag = "data-import-list",
            topBar = {
                OwnerSecondaryBackTopBar(
                    title = "Impor data",
                    onBack = onBack,
                    backTestTag = "data-import-back-btn",
                )
            },
            summaryContent = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = uiState.selectedType.label,
                        style = ownerTextStyle(18.sp, 24.sp, FontWeight.SemiBold, OnBrand),
                    )
                    Text(
                        text = "Unduh template, periksa pratinjau baris, lalu konfirmasi impor.",
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, OwnerOnGreenMuted),
                    )
                }
            },
            onNavSelect = onNavSelect,
            activeNavDestination = DashboardNavDestination.MENU,
            modifier = Modifier.testTag("owner-data-import-screen"),
        ) {
            item(key = "type-selector") {
                SectionTitle(text = "Jenis data CSV")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CsvImportType.entries.forEach { type ->
                        val active = uiState.selectedType == type
                        Box(
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) BrandTint else SurfaceWhite)
                                .border(1.dp, if (active) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                                .clickable(role = Role.Tab) { onSelectType(type) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("import-type-${type.apiSlug}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = type.label,
                                style = ownerTextStyle(
                                    13.sp,
                                    18.sp,
                                    if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    if (active) Brand else Ink,
                                ),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (uiState.selectedType == CsvImportType.PRODUCTS && uiState.outlets.size > 1) {
                item(key = "outlet-selector") {
                    ImportOutletChipStrip(
                        outlets = uiState.outlets,
                        selectedOutletId = uiState.selectedOutletId,
                        onSelectOutlet = onSelectOutlet,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            item(key = "actions") {
                ImportActionButtonsRow(
                    isDownloadingTemplate = uiState.isDownloadingTemplate,
                    isPreviewing = uiState.isPreviewing,
                    onDownloadTemplateClick = onDownloadTemplateClick,
                    onPickCsvClick = onPickCsvClick,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (uiState.selectedFileName != null) {
                item(key = "selected-file") {
                    Text(
                        text = buildString {
                            append("Berkas: ${uiState.selectedFileName}")
                            uiState.detectedEncoding?.let { append(" ($it \u2192 UTF-8)") }
                        },
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Muted),
                        modifier = Modifier.testTag("import-selected-file"),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            val preview = uiState.preview
            if (preview != null) {
                item(key = "preview-summary") {
                    ImportPreviewSummaryCard(preview = preview)
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (preview.errors.isNotEmpty()) {
                    item(key = "errors-header") {
                        Text(
                            text = "Daftar error baris (${preview.errors.size})",
                            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, FieldErrorColor),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    items(
                        items = preview.errors,
                        key = { "${it.row}-${it.identifier}-${it.message.hashCode()}" },
                    ) { error ->
                        ImportRowErrorCard(error = error)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                if (uiState.canCommit) {
                    item(key = "commit-button") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brand)
                                .clickable(enabled = !uiState.isCommitting, role = Role.Button, onClick = onCommitImportClick)
                                .testTag("import-commit-button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (uiState.isCommitting) "Mengimpor data..." else "Impor sekarang (${preview.validRows} baris)",
                                style = ownerTextStyle(15.sp, 20.sp, FontWeight.SemiBold, OnBrand),
                            )
                        }
                    }
                }
            }
        }

        NotifOnce(uiState.successMessage, onDismissMessage) { Notif(NotifKind.BERHASIL, "Impor selesai", it) }
        val importError = uiState.errorMessage
        if (!importError.isNullOrBlank()) {
            FailureBox(
                message = importError,
                colors = rememberDagaraColors(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f),
                onClose = onDismissMessage,
            )
        }
    }
}

@Composable
private fun ImportActionButtonsRow(
    isDownloadingTemplate: Boolean,
    isPreviewing: Boolean,
    onDownloadTemplateClick: () -> Unit,
    onPickCsvClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                .clickable(enabled = !isDownloadingTemplate, role = Role.Button, onClick = onDownloadTemplateClick)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("import-download-template-btn"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isDownloadingTemplate) "Mengunduh..." else "Unduh template",
                style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Ink),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandTint)
                .border(1.dp, Brand, RoundedCornerShape(14.dp))
                .clickable(enabled = !isPreviewing, role = Role.Button, onClick = onPickCsvClick)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("import-pick-file-btn"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isPreviewing) "Memeriksa..." else "Pilih berkas CSV",
                style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Brand),
            )
        }
    }
}

@Composable
private fun ImportPreviewSummaryCard(preview: CsvImportPreviewData) {
    val hasErrors = preview.invalidRows > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, if (hasErrors) FieldErrorColor.copy(alpha = 0.4f) else OwnerBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("import-preview-summary"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (hasErrors) "Ada baris bermasalah" else "Pratinjau valid",
            style = ownerTextStyle(15.sp, 20.sp, FontWeight.SemiBold, if (hasErrors) FieldErrorColor else Brand),
        )
        Text(
            text = "Total ${preview.totalRows} baris \u00B7 Valid ${preview.validRows} \u00B7 Error ${preview.invalidRows}",
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink, tabularNumbers = true),
        )
        if (preview.openingCount > 0) {
            Text(
                text = "Termasuk ${preview.openingCount} baris saldo awal stok.",
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
            )
        }
    }
}

@Composable
private fun ImportRowErrorCard(error: CsvImportRowError) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(FieldErrorColor.copy(alpha = 0.06f))
            .border(1.dp, FieldErrorColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("import-row-error-${error.row}"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val header = if (error.identifier.isNotBlank()) {
            "Baris ${error.row} (${error.identifier})"
        } else {
            "Baris ${error.row}"
        }
        Text(text = header, style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, FieldErrorColor))
        Text(text = error.messageUnderRowHeader(), style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink))
    }
}

private val ROW_PREFIX = Regex("""^Baris (\d+)[,:]\s*""")

/** Nomor baris sudah ada di kepala kartunya, jadi dibuang dari pesan bila barisnya memang sama. */
private fun CsvImportRowError.messageUnderRowHeader(): String {
    val prefix = ROW_PREFIX.find(message)?.takeIf { it.groupValues[1] == row.toString() } ?: return message
    return message.substring(prefix.range.last + 1).replaceFirstChar(Char::uppercaseChar).ifBlank { message }
}

@Composable
private fun ImportOutletChipStrip(
    outlets: List<OutletSummary>,
    selectedOutletId: String?,
    onSelectOutlet: (String) -> Unit,
) {
    if (outlets.size <= 1) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        outlets.forEach { outlet ->
            val selected = outlet.id == selectedOutletId
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) BrandTint else SurfaceWhite)
                    .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                    .clickable(role = Role.Tab) { onSelectOutlet(outlet.id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("import-outlet-chip-${outlet.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = outlet.name,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Brand else Ink,
                    ),
                )
            }
        }
    }
}
