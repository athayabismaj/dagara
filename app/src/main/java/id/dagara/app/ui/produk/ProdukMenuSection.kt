package id.dagara.app.ui.produk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors

/** Kartu Produk: latar kartu, garis 1, sudut 12. */
@Composable
internal fun ProdukCard(
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(ProdukDimens.sudutKartu),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        content()
    }
}

/** Grup menu: judul 16/24 tebal 700, 12 di atas kartu. */
@Composable
internal fun ProdukMenuGroup(
    group: ProdukMenuGroupModel,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onRowClick: (ProdukActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().testTag("produk-grup-${group.key}")) {
        Text(
            text = group.title,
            style = produkTextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
            modifier = Modifier
                .padding(bottom = 12.dp)
                .semantics { heading() },
        )
        ProdukCard(colors = colors) {
            ProdukMenuRows(
                rows = group.rows,
                isTablet = isTablet,
                colors = colors,
                onRowClick = onRowClick,
            )
        }
    }
}

@Composable
internal fun ProdukMenuRows(
    rows: List<ProdukMenuRowModel>,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onRowClick: (ProdukActionId) -> Unit,
) {
    Column {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(thickness = 1.dp, color = colors.garis)
            }
            ProdukMenuRow(
                row = row,
                isTablet = isTablet,
                colors = colors,
                onClick = { onRowClick(row.id) },
            )
        }
    }
}

/**
 * Baris menu: tinggi min 64 (tablet 68), isi 12/12/12/16 (tablet 12/16/12/20), ikon 20 tanpa kotak,
 * jarak 14, nama 15/22 tebal 600, jarak 2, keterangan 13/18 satu baris, panah 20. Disentuh: latar `disentuh`.
 */
@Composable
internal fun ProdukMenuRow(
    row: ProdukMenuRowModel,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isTablet) ProdukDimens.tinggiBarisTablet else ProdukDimens.tinggiBarisHP)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = 12.dp,
                bottom = 12.dp,
            )
            .testTag("produk-baris-${row.id.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = row.icon,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(ProdukDimens.ikonBaris),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = produkTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = row.subtitle,
                style = produkTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.teksKedua,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = ProdukIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Preview(name = "Grup Produk - terang", widthDp = 390)
@Composable
internal fun ProdukMenuGroupLightPreview() {
    Box(modifier = Modifier.background(LightDagaraColors.latar).padding(16.dp)) {
        ProdukMenuGroup(
            group = buildProdukMenuGroups().first(),
            isTablet = false,
            colors = LightDagaraColors,
            onRowClick = {},
        )
    }
}

@Preview(name = "Grup Produk - gelap", widthDp = 390)
@Composable
internal fun ProdukMenuGroupDarkPreview() {
    Box(modifier = Modifier.background(DarkDagaraColors.latar).padding(16.dp)) {
        ProdukMenuGroup(
            group = buildProdukMenuGroups().last(),
            isTablet = false,
            colors = DarkDagaraColors,
            onRowClick = {},
        )
    }
}
