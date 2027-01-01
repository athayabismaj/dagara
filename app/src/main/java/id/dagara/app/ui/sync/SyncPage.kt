package id.dagara.app.ui.sync

import id.dagara.app.data.remote.UserFacingErrorMapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.sync.OtherUserUncertain
import id.dagara.app.ui.cashier.sync.CashierSyncUiState
import id.dagara.app.ui.cashier.sync.SyncRawPayloadButton
import id.dagara.app.ui.components.OfflineSessionAgeBanner
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.settings.ProfilePrimaryButton
import id.dagara.app.ui.settings.pages.SettingsCard
import id.dagara.app.ui.settings.pages.SettingsHint
import id.dagara.app.ui.settings.pages.SettingsLabel
import id.dagara.app.ui.settings.pages.SettingsLoading
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.settings.pages.SettingsWarning
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun ColumnScope.SyncPageContent(
    state: CashierSyncUiState,
    colors: DagaraColorTokens,
    onSendNow: () -> Unit,
    onCheckConnection: () -> Unit,
    onShare: (CashierSyncItemUi) -> Unit,
    onShareRawPayload: (CashierSyncItemUi, String) -> Unit,
    /** `null` = akun ini tidak memutuskan data yang perlu ditinjau. */
    onOpenReviews: (() -> Unit)?,
    /** `null` = belum diketahui, misalnya saat offline. */
    reviewCount: Int? = null,
    /** Membuka keputusan yang sudah lewat; hanya untuk yang boleh memutuskan. */
    onOpenReviewHistory: (() -> Unit)? = onOpenReviews,
) {
    if (state.isInitialLoading) {
        SettingsLoading(colors)
        return
    }
    val (unsent, finished) = state.items.partition { it.status.isUnsent() }

    // Data akun lain di HP ini juga hilang bila aplikasinya dihapus.
    val keepApp = unsent.isNotEmpty() || state.otherUsersPendingSyncCount > 0 || state.otherUsersUncertain.isNotEmpty() ||
        state.hasUncertainRecords

    SyncStatusCard(state, unsent.size, keepApp, colors, onSendNow, onCheckConnection)
    state.offlineSessionAgeAlert?.let { OfflineSessionAgeBanner(alert = it, modifier = Modifier.fillMaxWidth()) }
    state.clockWarning?.let { SettingsWarning(it.message, colors, Modifier.testTag("sync-clock-warning")) }
    if (onOpenReviews != null) {
        if (reviewCount != null && reviewCount > 0) ReviewCard(reviewCount, onOpenReviews, colors)
        OtherUsersUncertainCard(state.otherUsersUncertain, colors)
    }
    if (unsent.isNotEmpty()) {
        SettingsCard(title = "Belum terkirim", colors = colors, modifier = Modifier.testTag("sync-unsent")) {
            SyncItems(unsent, colors, isOwner = onOpenReviews != null, onShare, onShareRawPayload)
        }
    }
    if (finished.isNotEmpty() || onOpenReviewHistory != null) {
        HistoryCard(finished, colors) {
            if (onOpenReviewHistory != null) {
                SettingsOutlineButton(
                    "Lihat keputusan lama", onOpenReviewHistory, colors, Modifier.fillMaxWidth().testTag("sync-review-history"),
                )
            }
            if (finished.isNotEmpty()) SyncItems(finished, colors, isOwner = onOpenReviews != null, onShare, onShareRawPayload)
        }
    }
}

@Composable
private fun SyncStatusCard(
    state: CashierSyncUiState,
    unsentCount: Int,
    keepApp: Boolean,
    colors: DagaraColorTokens,
    onSendNow: () -> Unit,
    onCheckConnection: () -> Unit,
) {
    SettingsCard(
        title = syncStatusSentence(unsentCount),
        description = state.lastSuccessfulSyncAtMillis?.takeIf { it > 0L }?.let { "Terakhir terkirim ${formatSyncTime(it)}" }
            ?: "Belum pernah mengirim data dari HP ini",
        colors = colors,
        modifier = Modifier.testTag("sync-status"),
    ) {
        if (keepApp) SettingsWarning(KEEP_APP_WARNING, colors, Modifier.testTag("sync-keep-app"))
        ProfilePrimaryButton(
            text = "Sinkronkan sekarang",
            loadingText = "Sedang mengirim…",
            isLoading = state.isSyncing,
            enabled = true,
            colors = colors,
            onClick = onSendNow,
            modifier = Modifier.fillMaxWidth(),
            testTag = "sync-send-now",
        )
        state.feedbackMessage?.takeIf(String::isNotBlank)?.let { message ->
            Text(
                text = message,
                style = profileTextStyle(13.sp, 18.sp, FontWeight.Medium, if (state.isFeedbackError) colors.merah else colors.hijau),
                modifier = Modifier.testTag("sync-feedback"),
            )
        }
        if (!state.isServerOnline) {
            SettingsWarning(
                text = if (state.isInternetOnline) {
                    "${UserFacingErrorMapper.TROUBLE} Data tersimpan aman di HP ini dan terkirim sendiri."
                } else {
                    "${UserFacingErrorMapper.NO_INTERNET} Data tersimpan aman di HP ini dan terkirim sendiri."
                },
                colors = colors,
            )
            SettingsOutlineButton(
                text = "Periksa koneksi",
                onClick = onCheckConnection,
                colors = colors,
                modifier = Modifier.fillMaxWidth().testTag("sync-check-connection"),
            )
        }
        if (state.otherUsersPendingSyncCount > 0) {
            SettingsHint(
                "${state.otherUsersPendingSyncCount} data milik akun lain di HP ini terkirim setelah pemilik akunnya masuk.",
                colors,
            )
        }
    }
}

internal const val KEEP_APP_WARNING = "Jangan hapus aplikasi atau datanya sampai semua terkirim."

internal fun syncStatusSentence(unsentCount: Int): String =
    if (unsentCount == 0) "Semua data sudah terkirim" else "$unsentCount data belum terkirim"

/** Data dari semua HP kasir yang menunggu keputusan pemilik; daftarnya di halaman Perlu ditinjau. */
@Composable
private fun ReviewCard(count: Int, onOpen: () -> Unit, colors: DagaraColorTokens) {
    SettingsCard(
        title = "Perlu ditinjau",
        description = "$count data dari kasir menunggu keputusanmu.",
        colors = colors,
        modifier = Modifier.testTag("sync-reviews"),
    ) {
        SettingsOutlineButton("Buka Perlu ditinjau", onOpen, colors, Modifier.fillMaxWidth().testTag("sync-open-reviews"))
    }
}

/** Yang sudah selesai, dilipat sampai dibuka: terkirim, atau diputuskan pemilik tidak dicatat. */
@Composable
private fun HistoryCard(items: List<CashierSyncItemUi>, colors: DagaraColorTokens, content: @Composable () -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    SettingsCard(colors = colors, modifier = Modifier.testTag("sync-history")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { isOpen = !isOpen }
                .semantics { stateDescription = if (isOpen) "Terbuka" else "Terlipat" }
                .testTag("sync-history-toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SettingsLabel("Riwayat", colors)
                SettingsHint(historySummary(items).ifEmpty { "Keputusan Perlu ditinjau yang sudah lewat" }, colors)
            }
            Icon(
                imageVector = OwnerIcons.ChevronDown,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(20.dp).rotate(if (isOpen) 180f else 0f),
            )
        }
        if (isOpen) content()
    }
}

internal fun historySummary(items: List<CashierSyncItemUi>): String {
    val sent = items.count { it.status == CashierSyncItemStatus.SYNCED }
    val notRecorded = items.size - sent
    return listOfNotNull(
        "$sent data sudah terkirim".takeIf { sent > 0 },
        "$notRecorded data tidak dicatat".takeIf { notRecorded > 0 },
    ).joinToString(", ")
}

/** Untuk pemilik: siapa yang perlu masuk di HP ini, tanpa menyebut isi catatannya. */
@Composable
private fun OtherUsersUncertainCard(users: List<OtherUserUncertain>, colors: DagaraColorTokens) {
    if (users.isEmpty()) return
    SettingsCard(title = "Belum pasti di akun lain", colors = colors, modifier = Modifier.testTag("sync-other-uncertain")) {
        users.forEach { SettingsWarning(it.explain(), colors) }
    }
}

internal fun OtherUserUncertain.explain(): String {
    val who = userName ?: "Akun lain"
    val login = userName ?: "pemilik akunnya"
    val age = if (count == 1) "sudah $oldestAgeDays hari" else "yang terlama sudah $oldestAgeDays hari"
    return "$who punya $count catatan belum pasti di HP ini, $age. Minta $login masuk di HP ini, buka Sinkronisasi, " +
        "lalu ikuti petunjuk Periksa lagi."
}

@Composable
private fun SyncItems(
    items: List<CashierSyncItemUi>,
    colors: DagaraColorTokens,
    isOwner: Boolean,
    onShare: (CashierSyncItemUi) -> Unit,
    onShareRawPayload: (CashierSyncItemUi, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = colors.garis)
            SyncItemRow(item, colors, isOwner, onShare, onShareRawPayload)
        }
    }
}

@Composable
private fun SyncItemRow(
    item: CashierSyncItemUi,
    colors: DagaraColorTokens,
    isOwner: Boolean,
    onShare: (CashierSyncItemUi) -> Unit,
    onShareRawPayload: (CashierSyncItemUi, String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("sync-item-${item.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SettingsLabel(item.title, colors)
                SettingsHint(item.summary.replace("Rp ", "Rp\u00A0"), colors)
            }
            SyncStatusPill(item, colors)
        }
        SettingsHint(
            text = listOfNotNull(
                formatSyncTime(item.createdAtMillis),
                "sudah ${item.ageDays} hari".takeIf { item.ageDays > 0 },
                item.documentNumber?.takeIf { it.isNotBlank() && it !in item.summary },
            ).joinToString(" · "),
            colors = colors,
        )
        item.blockedByLabel?.takeIf(String::isNotBlank)?.let { SettingsHint("Menunggu data ini terkirim dulu: $it", colors) }
        if (item.blockingCount > 0) SettingsHint("${item.blockingCount} data lain menunggu data ini", colors)

        val advice = when {
            item.isConflict && !isOwner -> listOfNotNull(item.failureReason, "Hubungi pemilik.").joinToString(" ")
            else -> item.failureReason
        }
        if (!advice.isNullOrBlank()) {
            Text(
                text = advice,
                style = profileTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (item.status == CashierSyncItemStatus.FAILED) colors.merah else colors.teksPeringatan,
                ),
            )
        }
        if (item.isShareable()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsOutlineButton("Bagikan ringkasan", { onShare(item) }, colors, Modifier.testTag("sync-share-${item.id}"))
                SyncRawPayloadButton(item = item, onShare = { onShareRawPayload(item, it) })
            }
        }
    }
}

@Composable
private fun SyncStatusPill(item: CashierSyncItemUi, colors: DagaraColorTokens) {
    val (background, content) = when (item.status) {
        CashierSyncItemStatus.FAILED -> colors.latarMerah to colors.merah
        CashierSyncItemStatus.SYNCED -> colors.latarHijau to colors.hijau
        CashierSyncItemStatus.SENDING, CashierSyncItemStatus.NOT_RECORDED -> colors.disentuh to colors.teksKedua
        CashierSyncItemStatus.PENDING,
        CashierSyncItemStatus.NEEDS_CHECK,
        CashierSyncItemStatus.WAITING_OWNER -> colors.latarKuning to colors.teksPeringatan
    }
    Pill(item.statusLabel(), background, content)
}

@Composable
private fun Pill(text: String, background: Color, content: Color) {
    Text(
        text = text,
        style = profileTextStyle(12.sp, 16.sp, FontWeight.SemiBold, content),
        modifier = Modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

internal fun CashierSyncItemUi.statusLabel(): String = when (status) {
    CashierSyncItemStatus.PENDING -> "Belum terkirim"
    CashierSyncItemStatus.SENDING -> "Sedang dikirim"
    CashierSyncItemStatus.FAILED -> "Gagal terkirim"
    CashierSyncItemStatus.NEEDS_CHECK -> if (isPendingSubmission) "Belum pasti tersimpan" else "Perlu ditinjau"
    CashierSyncItemStatus.WAITING_OWNER -> "Menunggu pemilik"
    CashierSyncItemStatus.NOT_RECORDED -> "Tidak dicatat"
    CashierSyncItemStatus.SYNCED -> "Terkirim"
}

private fun CashierSyncItemStatus.isUnsent(): Boolean =
    this != CashierSyncItemStatus.SYNCED && this != CashierSyncItemStatus.NOT_RECORDED

private fun CashierSyncItemUi.isShareable(): Boolean = queueId != null &&
    (status == CashierSyncItemStatus.FAILED || status == CashierSyncItemStatus.WAITING_OWNER ||
        status == CashierSyncItemStatus.NEEDS_CHECK)

private fun formatSyncTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(SYNC_TIME)

private val SYNC_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))

internal val previewSyncState = CashierSyncUiState(
    isInitialLoading = false,
    isServerOnline = true,
    lastSuccessfulSyncAtMillis = 1_795_000_000_000L,
    pendingCount = 1,
    failedCount = 1,
    needsCheckCount = 1,
    otherUsersPendingSyncCount = 2,
    items = listOf(
        CashierSyncItemUi(
            id = "queue-1",
            kind = CashierSyncItemKind.TRANSACTION,
            title = "Penjualan",
            summary = "TRX-261128-01-0007 · Rp 125.000 (Lunas)",
            createdAtMillis = 1_795_000_000_000L,
            status = CashierSyncItemStatus.FAILED,
            failureReason = "Data ini belum bisa diterima. Buka Bantuan & info.",
            queueId = 1L,
            errorCode = "VALIDATION_ERROR",
        ),
        CashierSyncItemUi(
            id = "queue-2",
            kind = CashierSyncItemKind.TRANSACTION,
            title = "Penjualan",
            summary = "TRX-261128-01-0008 · Rp 1.250.000 (Tempo)",
            createdAtMillis = 1_795_000_600_000L,
            status = CashierSyncItemStatus.WAITING_OWNER,
            failureReason = "Harga produk sudah berubah. Minta pemilik meninjau transaksi ini.",
            queueId = 2L,
            errorCode = "OFFLINE_PRICE_CONFLICT",
        ),
        CashierSyncItemUi(
            id = "queue-3",
            kind = CashierSyncItemKind.CLOSE_CASH_SESSION,
            title = "Tutup shift",
            summary = "Kas fisik akhir Rp 875.000",
            createdAtMillis = 1_795_001_200_000L,
            status = CashierSyncItemStatus.PENDING,
            blockedByLabel = "Penjualan · TRX-261128-01-0007",
            queueId = 3L,
        ),
        CashierSyncItemUi(
            id = "queue-4",
            kind = CashierSyncItemKind.TRANSACTION,
            title = "Penjualan",
            summary = "TRX-261128-01-0006 · Rp 310.000 (Lunas)",
            createdAtMillis = 1_794_999_000_000L,
            status = CashierSyncItemStatus.SYNCED,
            queueId = 4L,
        ),
    ),
)

@Preview(widthDp = 412, heightDp = 1100)
@Composable
private fun SyncPagePreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Sinkronisasi", sidebar = null, colors = colors, onBack = {}) {
            SyncPageContent(previewSyncState, colors, {}, {}, {}, { _, _ -> }, null)
        }
    }
}
