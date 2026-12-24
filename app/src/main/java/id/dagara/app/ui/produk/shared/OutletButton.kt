package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.barangmasuk.OutletPickerSheet

/** Tombol teks berpanah yang membuka lembar pilihan, mis. periode atau outlet. */
@Composable
internal fun ProdukDropdownButton(
    label: String,
    description: String,
    testTag: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** `true` bila induknya sudah memberi jarak kiri. */
    isFlush: Boolean = false,
    onClick: () -> Unit,
) = Row(
    modifier = modifier
        .clip(RoundedCornerShape(8.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }
        .heightIn(min = 48.dp)
        .padding(start = if (isFlush) 0.dp else 4.dp, end = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
) {
    Text(
        text = label,
        style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
    )
    Icon(
        imageVector = KeuanganIcons.ChevronDown,
        contentDescription = null,
        tint = colors.teksKedua,
        modifier = Modifier.size(16.dp),
    )
}

/** Pemilih outlet; tidak tampil bila hanya ada satu outlet. [selectedId] = outlet asal angka yang tampil. */
@Composable
internal fun OutletChoiceButton(
    outlets: List<OutletSummary>,
    selectedId: String?,
    isTablet: Boolean,
    tagPrefix: String,
    colors: DagaraColorTokens,
    onSelect: (String) -> Unit,
) {
    if (outlets.size < 2) return
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val name = outlets.firstOrNull { it.id == selectedId }?.name
    ProdukDropdownButton(
        label = name?.let { "Outlet $it" } ?: "Pilih outlet",
        description = name?.let { "Ganti outlet, sekarang $it" } ?: "Pilih outlet",
        testTag = "$tagPrefix-outlet",
        colors = colors,
        onClick = { isOpen = true },
    )
    if (isOpen) {
        OutletPickerSheet(
            outlets = outlets,
            selectedId = selectedId,
            isTablet = isTablet,
            colors = colors,
            onDismiss = { isOpen = false },
            title = "Pilih outlet",
        ) { id ->
            isOpen = false
            onSelect(id)
        }
    }
}
