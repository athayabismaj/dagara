package id.dagara.app.ui.piutang.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Receivable
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.WHATSAPP_NOT_OPENED
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.openWhatsApp
import id.dagara.app.ui.common.whatsAppOpenedNotif
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.rememberCopiedFlag
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DetailKeyValueList
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.keuangan.shared.segmentPillStyle
import id.dagara.app.ui.piutang.WhatsAppMessageFormat
import id.dagara.app.ui.piutang.buildPiutangWhatsAppMessage
import id.dagara.app.ui.piutang.copyTextToClipboard
import id.dagara.app.ui.piutang.daysOverdue
import id.dagara.app.ui.piutang.parseWhatsAppFormattedText
import id.dagara.app.ui.piutang.whatsAppDigits
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Immutable
internal data class PiutangWhatsAppTarget(
    val customerId: String,
    val customerName: String,
    val customerPhone: String?,
    val totalRemaining: Long,
    val unpaidCount: Long,
    val nearestDueDate: String?,
    val unpaidInvoices: List<Receivable>,
)

@Composable
internal fun PiutangWhatsAppSheet(
    targets: List<PiutangWhatsAppTarget>,
    initialCustomerId: String? = null,
    today: LocalDate,
    isTablet: Boolean,
    isLoadingInvoices: Boolean = false,
    hasInvoiceProblem: Boolean = false,
    /** Petunjuk untuk pelanggan tanpa nomor. */
    phoneHint: String? = null,
    colors: DagaraColorTokens,
    onSelectCustomer: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val notifCenter = LocalNotifCenter.current
    val copied = rememberCopiedFlag()
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val bankAccounts = LocalReceiptIdentity.current.bankAccounts

    var selectedId by remember(initialCustomerId) {
        mutableStateOf(initialCustomerId)
    }
    val selected = targets.firstOrNull { it.customerId == selectedId } ?: targets.firstOrNull()
    var format by remember(selected?.customerId) { mutableStateOf(WhatsAppMessageFormat.RINGKAS) }

    LaunchedEffect(selected?.customerId) {
        selected?.customerId?.let(onSelectCustomer)
    }

    val areDetailsMissing = format == WhatsAppMessageFormat.RINCIAN_NOTA && selected?.unpaidInvoices?.isEmpty() == true
    val messageText = remember(selected, format, storeName, bankAccounts) {
        if (selected == null) "" else {
            buildPiutangWhatsAppMessage(
                customerName = selected.customerName,
                storeName = storeName,
                totalRemaining = selected.totalRemaining,
                unpaidInvoices = selected.unpaidInvoices,
                nearestDueDate = selected.nearestDueDate,
                format = format,
                bankAccounts = bankAccounts,
                unpaidCount = selected.unpaidCount,
            )
        }
    }

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "piutang-wa-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tagih via WhatsApp",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "piutang-wa-close",
            )
        }

        if (selected == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.hijau, modifier = Modifier.size(28.dp))
                }
                Text(
                    text = "Semua piutang lunas",
                    style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                )
                Text(
                    text = "Belum ada tagihan pelanggan yang perlu diingatkan saat ini.",
                    style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                )
            }
            return@AdaptiveSheetContainer
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            if (targets.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { item ->
                        val active = item.customerId == selected.customerId
                        Surface(
                            color = if (active) colors.pilihanTerpilih else colors.permukaan,
                            shape = RoundedCornerShape(18.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) colors.tautan else colors.garisHeader,
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .clickable(role = Role.RadioButton) { selectedId = item.customerId }
                                .testTag("piutang-wa-pick-${item.customerId}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    text = item.customerName,
                                    style = keuanganTextStyle(
                                        13.sp,
                                        18.sp,
                                        if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        if (active) colors.tautan else colors.teks,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Kepala pelanggan tanpa kartu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = nameInitials(selected.customerName),
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selected.customerName,
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = selected.customerPhone?.takeIf(String::isNotBlank) ?: "Nomor belum diisi",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        maxLines = 1,
                    )
                }
            }

            if (phoneHint != null && whatsAppDigits(selected.customerPhone) == null) {
                Text(
                    text = phoneHint,
                    style = keuanganTextStyle(14.sp, 20.sp, color = colors.teks),
                    modifier = Modifier.padding(bottom = 8.dp).testTag("piutang-wa-tanpa-nomor"),
                )
            }

            val isOverdue = daysOverdue(selected.nearestDueDate, today) > 0L
            val dueText = parseLocalDate(selected.nearestDueDate)?.let(::formatDateWithYear) ?: "-"
            DetailKeyValueList(
                rows = listOf(
                    "Sisa piutang" to formatRupiahFull(selected.totalRemaining),
                    "Nota belum lunas" to "${selected.unpaidCount} nota",
                    "Tempo terdekat" to dueText,
                ),
                isTablet = false,
                colors = colors,
                emphasizedIndices = setOf(0),
                valueColorOverride = if (isOverdue) mapOf(2 to colors.merah) else emptyMap(),
                verticalPadding = 9.dp,
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Format pesan",
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            // Segmen Ringkas | Rincian nota
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.disentuh)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                WhatsAppMessageFormat.entries.forEach { option ->
                    val active = format == option
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .segmentPillStyle(active = active, colors = colors)
                            .clickable(role = Role.RadioButton) { format = option }
                            .semantics {
                                role = Role.RadioButton
                                this.selected = active
                            }
                            .testTag("piutang-wa-format-${option.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            style = keuanganTextStyle(
                                14.sp,
                                20.sp,
                                FontWeight.SemiBold,
                                if (active) colors.teks else colors.teksKedua,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pratinjau pesan",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !areDetailsMissing, role = Role.Button) {
                            copyTextToClipboard(context, "Pesan tagihan", messageText)
                            copied.mark()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("piutang-wa-copy"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (copied.isCopied) KeuanganIcons.Check else KeuanganIcons.Copy,
                        contentDescription = null,
                        tint = colors.teks,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (copied.isCopied) "Disalin" else "Salin",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                    )
                }
            }

            // Kotak pratinjau tanpa garis, latar kolom, maks 320dp, merender *tebal* tanpa *
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.disentuh)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("piutang-wa-preview"),
            ) {
                if (areDetailsMissing && hasInvoiceProblem && !isLoadingInvoices) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Rincian nota belum bisa dimuat.",
                            style = keuanganTextStyle(14.sp, 21.sp, color = colors.teks),
                        )
                        KasirOutlineButton("Coba lagi", { onSelectCustomer(selected.customerId) }, "piutang-wa-coba-lagi", colors)
                    }
                } else if (areDetailsMissing) {
                    Text(
                        text = "Memuat rincian nota…",
                        style = keuanganTextStyle(14.sp, 21.sp, color = colors.teksKedua),
                    )
                } else {
                    Text(
                        text = parseWhatsAppFormattedText(messageText),
                        style = keuanganTextStyle(14.sp, 21.sp, FontWeight.Normal, colors.teks),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = "Kirim ke WhatsApp",
                enabled = messageText.isNotBlank() && !areDetailsMissing,
                colors = colors,
                icon = KeuanganIcons.Chat,
                onClick = {
                    val opened = openWhatsApp(context, whatsAppDigits(selected.customerPhone), messageText)
                    notifCenter?.show(if (opened) whatsAppOpenedNotif(selected.customerPhone.orEmpty()) else WHATSAPP_NOT_OPENED)
                    onDismiss()
                },
                testTag = "piutang-wa-send",
            )
        }
    }
}
