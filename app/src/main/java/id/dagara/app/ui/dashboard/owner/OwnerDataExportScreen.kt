package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.CsvDelimiterOption
import id.dagara.app.data.model.DataExportJob
import id.dagara.app.data.model.ExportCsvType
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.components.notifications.NotifOnce
import id.dagara.app.ui.export.DataExportUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate

@Composable
internal fun OwnerDataExportScreen(
    uiState: DataExportUiState,
    onDateRangeChanged: (LocalDate, LocalDate) -> Unit,
    onExportCsv: (ExportCsvType) -> Unit,
    onDismissFeedback: () -> Unit,
    onBack: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    onDelimiterSelected: (CsvDelimiterOption) -> Unit = {},
    onRequestFullExport: () -> Unit = {},
    onRefreshFullExportStatus: (String) -> Unit = {},
    onDownloadFullExport: (DataExportJob) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showFilterModal by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .testTag("owner-data-export-screen"),
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        val periodLabel = remember(uiState.startDate, uiState.endDate) {
            formatLaporanPeriodChipLabel(uiState.startDate, uiState.endDate)
        }

        OwnerSecondaryLazyDetailScaffold(
            title = "Ekspor data",
            listTestTag = "data-export-lazy-list",
            topBar = {
                DataExportTopBar(
                    periodLabel = periodLabel,
                    filterExpanded = showFilterModal,
                    onBack = onBack,
                    onOpenFilter = { showFilterModal = true },
                )
            },
            summaryContent = { heroIsTablet ->
                DataExportHeroContent(
                    startDate = uiState.startDate,
                    endDate = uiState.endDate,
                    isTablet = heroIsTablet,
                )
            },
            onNavSelect = onNavSelect,
            activeNavDestination = DashboardNavDestination.MENU,
        ) { heroIsTablet ->
            val sidePad = if (heroIsTablet) 0.dp else 21.dp

            item(key = "data-export-section-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = sidePad, end = sidePad, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Berkas CSV tersedia",
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                        ),
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Ubah periode",
                        style = ownerTextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand,
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { showFilterModal = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("data-export-change-period"),
                    )
                }
            }

            item(key = "data-export-delimiter-card") {
                CsvDelimiterSelectorCard(
                    selectedDelimiter = uiState.delimiter,
                    onSelectDelimiter = onDelimiterSelected,
                    modifier = Modifier.padding(start = sidePad, end = sidePad, bottom = 14.dp),
                )
            }

            item(key = "data-export-list-card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad)
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp)),
                ) {
                    ExportCsvType.entries.forEachIndexed { index, type ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 68.dp, end = 16.dp)
                                    .height(1.dp)
                                    .background(OwnerDivider),
                            )
                        }
                        DataExportCsvRow(
                            type = type,
                            delimiter = uiState.delimiter,
                            isExportingThis = uiState.exportingType == type,
                            isAnyExporting = uiState.isExporting,
                            onClick = { onExportCsv(type) },
                        )
                    }
                }
            }

            item(key = "full-data-export-card") {
                Spacer(modifier = Modifier.height(16.dp))
                OwnerFullDataExportSection(
                    jobs = uiState.dataExports,
                    isLoading = uiState.isLoadingFullExports,
                    isRequesting = uiState.isRequestingFullExport,
                    isPolling = uiState.isPollingStatus,
                    downloadingExportId = uiState.downloadingExportId,
                    featureDisabled = uiState.fullExportFeatureDisabled,
                    onRequestExport = onRequestFullExport,
                    onRefreshStatus = onRefreshFullExportStatus,
                    onDownloadZip = onDownloadFullExport,
                    modifier = Modifier.padding(horizontal = sidePad),
                )
            }

            item(key = "data-export-info-footer") {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = sidePad)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChipBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "Berkas diunduh dalam format CSV (UTF-8) dan dapat dibuka di Microsoft Excel atau Google Sheets. Pastikan perangkat terhubung ke server saat mengunduh.",
                        style = ownerTextStyle(
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted,
                        ),
                    )
                }
            }
        }

        NotifOnce(uiState.exportMessage.takeUnless { uiState.isError }, onDismissFeedback) {
            Notif(NotifKind.BERHASIL, "Berkas tersimpan", it)
        }
        val exportError = uiState.exportMessage?.takeIf { uiState.isError && it.isNotBlank() }
        if (exportError != null) {
            FailureBox(
                message = exportError,
                colors = rememberDagaraColors(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp, start = 20.dp, end = 20.dp)
                    .zIndex(99f),
                testTag = "data-export-feedback",
                onClose = onDismissFeedback,
            )
        }

        if (showFilterModal) {
            OwnerLaporanFilterModal(
                startDate = uiState.startDate,
                endDate = uiState.endDate,
                isTablet = isTablet,
                onSelectDateRange = onDateRangeChanged,
                onDismiss = { showFilterModal = false },
            )
        }
    }
}

@Composable
private fun DataExportTopBar(
    periodLabel: String,
    filterExpanded: Boolean,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val startOutsetPx = 12.dp.roundToPx()
                val expandedWidth = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth + startOutsetPx
                } else {
                    constraints.maxWidth
                }
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = if (constraints.hasFixedWidth) expandedWidth else 0,
                        maxWidth = expandedWidth,
                        minHeight = constraints.minHeight,
                        maxHeight = constraints.maxHeight,
                    )
                )
                val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                layout(layoutWidth, placeable.height) {
                    placeable.placeRelative(x = -startOutsetPx, y = 0)
                }
            }
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBack,
                )
                .semantics { contentDescription = "Kembali" }
                .testTag("data-export-back-btn"),
            contentAlignment = Alignment.Center,
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronLeft,
                tint = OnBrand,
                size = 24.dp,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            var maxTitleWidthPx by remember { mutableIntStateOf(0) }
            val titleSize = remember(maxTitleWidthPx, density.fontScale) {
                if (maxTitleWidthPx <= 0) {
                    18.sp
                } else {
                    pickFittingSingleLineFontSize(
                        candidatesSp = listOf(18f, 16f, 15f, 14f),
                        maxWidthPx = maxTitleWidthPx,
                    ) { candidate ->
                        textMeasurer.measure(
                            text = "Ekspor data",
                            style = ownerTextStyle(
                                fontSize = candidate,
                                lineHeight = (candidate.value * 1.22f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                                letterSpacing = (-0.01).em,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        ).size.width
                    }
                }
            }
            Text(
                text = "Ekspor data",
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = (titleSize.value * 1.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { maxTitleWidthPx = it.width }
                    .semantics { heading() },
            )
        }

        OwnerHeaderDropdownCapsule(
            label = periodLabel,
            expanded = filterExpanded,
            contentDescription = "Periode ekspor: $periodLabel",
            testTag = "data-export-open-filter",
            onClick = onOpenFilter,
        )
    }
}

@Composable
private fun DataExportHeroContent(
    startDate: String,
    endDate: String,
    isTablet: Boolean,
) {
    val rangeText = remember(startDate, endDate) {
        formatLaporanRangeText(startDate, endDate)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "PERIODE EKSPOR",
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerOnGreenMuted,
                letterSpacing = 0.04.em,
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = rangeText,
            style = ownerTextStyle(
                fontSize = if (isTablet) 20.sp else 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                color = OnBrand,
                tabularNumbers = true,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("data-export-hero-range"),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${ExportCsvType.entries.size} berkas CSV siap diunduh · Format kompatibel Excel",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenMuted,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DataExportCsvRow(
    type: ExportCsvType,
    delimiter: CsvDelimiterOption,
    isExportingThis: Boolean,
    isAnyExporting: Boolean,
    onClick: () -> Unit,
) {
    val scopeNote = if (type.supportsDateRange) {
        "Mengikuti periode · Pemisah ${delimiter.shortLabel}"
    } else {
        "Data master saat ini · Pemisah ${delimiter.shortLabel}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(enabled = !isAnyExporting, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("data-export-item-${type.slug}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isExportingThis) BrandTint else SurfaceWhite)
                .border(1.dp, if (isExportingThis) Brand.copy(alpha = 0.4f) else OwnerBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (isExportingThis) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Brand,
                )
            } else {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Download,
                    tint = Brand,
                    size = 18.dp,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = type.label,
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = type.description,
                style = ownerTextStyle(
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = scopeNote,
                style = ownerTextStyle(
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Brand,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isExportingThis) {
            Text(
                text = "Memproses...",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Brand,
                ),
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ChipBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "CSV",
                        style = ownerTextStyle(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Muted,
                        ),
                    )
                }
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronRight,
                    tint = Muted,
                    size = 18.dp,
                )
            }
        }
    }
}

@Preview(name = "Ekspor Data - Ponsel", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun OwnerDataExportPhonePreview() {
    DagaraTheme {
        OwnerDataExportScreen(
            uiState = DataExportUiState(
                startDate = "2026-11-05",
                endDate = "2026-12-04",
            ),
            onDateRangeChanged = { _, _ -> },
            onExportCsv = {},
            onDismissFeedback = {},
            onBack = {},
            onNavSelect = {},
        )
    }
}

@Preview(name = "Ekspor Data - Tablet", showBackground = true, widthDp = 1024, heightDp = 768)
@Composable
private fun OwnerDataExportTabletPreview() {
    DagaraTheme {
        OwnerDataExportScreen(
            uiState = DataExportUiState(
                startDate = "2026-11-05",
                endDate = "2026-12-04",
            ),
            onDateRangeChanged = { _, _ -> },
            onExportCsv = {},
            onDismissFeedback = {},
            onBack = {},
            onNavSelect = {},
        )
    }
}
