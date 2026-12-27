package id.dagara.app.ui.kasir.keranjang.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Customer
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.label
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.dashboard.owner.OwnerConfirmActionDialog
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirHeaderIcon
import id.dagara.app.ui.kasir.jual.KasirMenuRow
import id.dagara.app.ui.kasir.keranjang.KeranjangActions
import id.dagara.app.ui.kasir.keranjang.RincianKind
import id.dagara.app.ui.kasir.keranjang.RincianRow
import id.dagara.app.ui.kasir.shared.initialsOf
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/** "Kontraktor · 0812-5505-1005" atau "Biasa". */
internal fun Customer.kindText(): String = if (isContractor) "Kontraktor" else "Biasa"

internal fun Customer.summaryText(): String =
    listOfNotNull(
        kindText(),
        phone?.trim()?.takeIf(String::isNotEmpty),
        "Belum terkirim".takeIf { isUnsent },
    ).joinToString(" · ")

@Composable
internal fun CustomerAvatar(customer: Customer?, colors: DagaraColorTokens) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(if (customer == null) colors.hover else colors.permukaan, CircleShape)
            .then(if (customer == null) Modifier else Modifier.border(1.dp, colors.garisKolom, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (customer == null) {
            Icon(OwnerIcons.UserSingle, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(18.dp))
        } else {
            Text(
                initialsOf(customer.name),
                style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = colors.teks),
            )
        }
    }
}

/** Baris pelanggan. Tanpa [onClick] hanya untuk dibaca. */
@Composable
internal fun KeranjangCustomerCard(
    customer: Customer?,
    onClick: (() -> Unit)?,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** Berada di dalam kartu lain. */
    isInset: Boolean = false,
    enabled: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CustomerAvatar(customer, colors)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    customer?.name ?: "Pelanggan umum",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                )
                val detail = customer?.summaryText() ?: if (onClick != null) "Ketuk untuk pilih pelanggan" else "Harga retail"
                Text(detail, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true))
            }
            if (onClick != null) {
                Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(18.dp))
            }
        }
    }
    val shape = RoundedCornerShape(12.dp)
    val border = if (isInset) null else BorderStroke(1.dp, colors.garis)
    val container = if (isInset) colors.disentuh else colors.permukaan
    val tagged = modifier.fillMaxWidth().testTag("keranjang-pelanggan")
    if (onClick != null) {
        Surface(onClick = onClick, enabled = enabled, shape = shape, color = container, border = border, modifier = tagged, content = content)
    } else {
        Surface(shape = shape, color = container, border = border, modifier = tagged, content = content)
    }
}

/** Label kecil di atas satu kelompok kartu. */
@Composable
internal fun KeranjangSectionLabel(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Text(
        text,
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.teksKedua),
        modifier = modifier.semantics { heading() },
    )
}

/** Subtotal sampai pembulatan. Tanpa [actions] hanya untuk dibaca. */
@Composable
internal fun KeranjangRincian(
    rows: List<RincianRow>,
    actions: KeranjangActions?,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shown = if (actions == null) rows.filter { it.value != null } else rows
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth().testTag("keranjang-rincian"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            shown.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                RincianLine(row, actions, enabled, colors)
            }
        }
    }
}

@Composable
private fun RincianLine(row: RincianRow, actions: KeranjangActions?, enabled: Boolean, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("keranjang-rincian-${row.kind.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            row.label,
            style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true),
            modifier = Modifier.weight(1f),
        )
        if (row.kind == RincianKind.NOTA_DISCOUNT && actions != null) {
            KeranjangLink(
                label = row.value ?: "Tambah diskon",
                description = row.value?.let { "Diskon nota $it, ubah" } ?: "Tambah diskon nota",
                enabled = enabled,
                testTag = "keranjang-diskon-nota",
                colors = colors,
                onClick = { actions.onOpenDiscount(DiscountTarget.Nota) },
                color = if (row.value != null && row.needsApproval) colors.teksPeringatan else colors.teks,
            )
        } else {
            Text(
                row.value ?: "—",
                textAlign = TextAlign.End,
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = colors.teks, tabularNumbers = true),
            )
        }
    }
}

/** Menu di kanan atas Keranjang. Mengosongkan selalu ditanya dulu. */
@Composable
internal fun KeranjangMenu(kindCount: Int, canSaveQuotation: Boolean, canClear: Boolean, actions: KeranjangActions, colors: DagaraColorTokens) {
    var isOpen by remember { mutableStateOf(false) }
    var isClearing by rememberSaveable { mutableStateOf(false) }
    Box {
        KasirHeaderIcon(
            icon = OwnerIcons.MenuGrid,
            description = "Menu keranjang",
            tint = colors.teks,
            testTag = "keranjang-menu",
            onClick = { isOpen = true },
        )
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            containerColor = colors.permukaan,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.garis),
        ) {
            KasirMenuRow("Simpan sebagai penawaran", ProdukIcons.Document, "keranjang-menu-penawaran", colors, enabled = canSaveQuotation) {
                isOpen = false
                actions.onSaveQuotation()
            }
            KasirMenuRow("Kosongkan keranjang", OwnerIcons.Trash, "keranjang-menu-kosongkan", colors, enabled = canClear) {
                isOpen = false
                isClearing = true
            }
        }
    }
    if (isClearing) {
        OwnerConfirmActionDialog(
            title = "Kosongkan keranjang?",
            message = "$kindCount barang dihapus dari keranjang.",
            confirmLabel = "Kosongkan",
            isDanger = true,
            colors = colors,
            onDismiss = { isClearing = false },
            onConfirm = {
                isClearing = false
                actions.onClear()
            },
        )
    }
}
