package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Judul bagian di atas kartu, dengan [note] biasa atau tautan [linkLabel] di kanan. */
@Composable
internal fun ProdukSectionHeader(
    title: String,
    colors: DagaraColorTokens,
    note: String? = null,
    linkLabel: String? = null,
    linkEnabled: Boolean = true,
    linkTestTag: String = "",
    onLinkClick: () -> Unit = {},
) {
    // Tinggi baris mengikuti teks; tautan punya area sentuh 48 tanpa menambah jarak yang terlihat.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(with(LocalDensity.current) { 18.sp.toDp() }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
        )
        if (note != null) {
            Text(
                text = note,
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        if (linkLabel != null) SectionLink(linkLabel, linkEnabled, colors, onLinkClick, linkTestTag)
    }
}

@Composable
private fun SectionLink(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .requiredHeight(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua))
        Icon(
            imageVector = ProdukIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(16.dp),
        )
    }
}
