package id.dagara.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Satu baris menu Pengaturan. */
@Immutable
internal data class SettingsMenuRow(
    val title: String,
    /** `null` = namanya sudah cukup. */
    val subtitle: String?,
    val icon: ImageVector,
    val testTag: String,
    /** Nilai atau status sekarang. */
    val value: SettingsRowValue? = null,
    /** Merah dan tanpa panah: menanyakan dulu di tempat, bukan membuka halaman. */
    val isDanger: Boolean = false,
    val onClick: () -> Unit,
)

/** Satu fitur: judul dan kartunya sendiri. */
@Immutable
internal data class SettingsMenuGroup(val title: String, val rows: List<SettingsMenuRow>)

internal object SettingsMenuDimens {
    val rowMinHeight = 56.dp
    val titleGap = 8.dp
    val groupGap = 24.dp
    val columnGap = 24.dp
    val columnMinWidth = 360.dp
    val singleMaxWidth = 720.dp
    val doubleMaxWidth = 960.dp
}

/** Jumlah kelompok di kolom kiri: pembagian paling seimbang tanpa mengubah urutan. */
internal fun leftColumnGroupCount(rowCounts: List<Int>): Int {
    if (rowCounts.size < 2) return rowCounts.size
    return (1 until rowCounts.size).minBy { maxOf(rowCounts.take(it).sum(), rowCounts.drop(it).sum()) }
}

/** Menu Pengaturan kedua peran. Dua kolom bila cukup lebar: kiri dibaca dari atas ke bawah, baru kanan. */
@Composable
internal fun SettingsMenu(groups: List<SettingsMenuGroup>, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isDouble = groups.size > 1 &&
            maxWidth >= SettingsMenuDimens.columnMinWidth * 2 + SettingsMenuDimens.columnGap
        if (isDouble) {
            val left = leftColumnGroupCount(groups.map { it.rows.size })
            Row(
                modifier = Modifier.widthIn(max = SettingsMenuDimens.doubleMaxWidth).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsMenuDimens.columnGap),
            ) {
                MenuColumn(groups.take(left), colors, Modifier.weight(1f).testTag("settings-menu-left"))
                MenuColumn(groups.drop(left), colors, Modifier.weight(1f).testTag("settings-menu-right"))
            }
        } else {
            MenuColumn(groups, colors, Modifier.widthIn(max = SettingsMenuDimens.singleMaxWidth).fillMaxWidth())
        }
    }
}

@Composable
private fun MenuColumn(groups: List<SettingsMenuGroup>, colors: DagaraColorTokens, modifier: Modifier) {
    Column(
        // TalkBack membaca satu kolom sampai habis sebelum kolom berikutnya.
        modifier = modifier.semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SettingsMenuDimens.groupGap),
    ) {
        groups.forEach { MenuGroup(it, colors) }
    }
}

@Composable
private fun MenuGroup(group: SettingsMenuGroup, colors: DagaraColorTokens) {
    Column(verticalArrangement = Arrangement.spacedBy(SettingsMenuDimens.titleGap)) {
        Text(
            text = group.title,
            style = berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = colors.teks),
            modifier = Modifier.semantics { heading() }.testTag("settings-group-title-${group.title}"),
        )
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth().testTag("settings-group-card-${group.title}"),
        ) {
            Column {
                group.rows.forEachIndexed { index, row ->
                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    MenuRow(row, colors)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(row: SettingsMenuRow, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier
            .testTag(row.testTag)
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = row.onClick)
            .heightIn(min = SettingsMenuDimens.rowMinHeight)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = row.icon,
            contentDescription = null,
            tint = if (row.isDanger) colors.merah else colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            // Nilai ada di kanan nama; bila tidak muat, turun ke bawahnya, jadi nama tidak pernah terpotong.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.title,
                    style = berandaTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (row.isDanger) colors.merah else colors.teks,
                    ),
                    modifier = Modifier.padding(end = 8.dp),
                )
                row.value?.let { MenuValue(it, colors) }
            }
            row.subtitle?.let {
                Text(
                    text = it,
                    style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.teksKedua),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!row.isDanger) {
            Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
        }
    }
}

/** Titik hanya untuk status; kuning hanya untuk yang perlu diatur atau diputuskan. */
@Composable
private fun MenuValue(value: SettingsRowValue, colors: DagaraColorTokens) {
    val tint = when (value.tone) {
        SettingsRowValue.Tone.PLAIN -> colors.teksKedua
        SettingsRowValue.Tone.OK -> colors.hijau
        SettingsRowValue.Tone.WARNING -> colors.teksPeringatan
        SettingsRowValue.Tone.DANGER -> colors.merah
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (value.tone != SettingsRowValue.Tone.PLAIN) {
            val dot = if (value.tone == SettingsRowValue.Tone.WARNING) colors.kuning else tint
            Box(modifier = Modifier.size(6.dp).background(dot, CircleShape))
        }
        Text(
            text = value.text,
            style = berandaTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = tint),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
