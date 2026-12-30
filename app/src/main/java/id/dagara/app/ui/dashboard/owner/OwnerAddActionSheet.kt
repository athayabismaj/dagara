package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import id.dagara.app.ui.components.window.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.theme.DagaraColorTokens

enum class OwnerAddActionId {
    INCOMING_GOODS,
    ADD_PRODUCT,
    ADD_CUSTOMER,
    ADD_SUPPLIER,
    STOCK_OPNAME,
}

internal data class OwnerAddActionOption(
    val id: OwnerAddActionId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

internal fun buildOwnerAddActions(role: String?): List<OwnerAddActionOption> = buildList {
    if (AppAccessPolicy.can(role, AppCapability.PURCHASES)) {
        add(
            OwnerAddActionOption(
                id = OwnerAddActionId.INCOMING_GOODS,
                title = "Catat barang masuk",
                subtitle = "Catat pembelian & tambah stok dari supplier",
                icon = OwnerIcons.SupplierTruck,
            )
        )
    }
    if (AppAccessPolicy.can(role, AppCapability.MANAGE_INVENTORY)) {
        add(
            OwnerAddActionOption(
                id = OwnerAddActionId.ADD_PRODUCT,
                title = "Tambah produk",
                subtitle = "Daftarkan SKU & harga produk baru",
                icon = OwnerIcons.Box,
            )
        )
    }
    if (AppAccessPolicy.can(role, AppCapability.MANAGE_CUSTOMERS)) {
        add(
            OwnerAddActionOption(
                id = OwnerAddActionId.ADD_CUSTOMER,
                title = "Tambah pelanggan",
                subtitle = "Simpan kontak & batas kredit pelanggan",
                icon = OwnerIcons.Customers,
            )
        )
    }
    if (AppAccessPolicy.can(role, AppCapability.SUPPLIERS)) {
        add(
            OwnerAddActionOption(
                id = OwnerAddActionId.ADD_SUPPLIER,
                title = "Tambah supplier",
                subtitle = "Tambahkan pemasok baru ke daftar",
                icon = OwnerIcons.Storefront,
            )
        )
    }
    if (AppAccessPolicy.can(role, AppCapability.MANAGE_INVENTORY)) {
        add(
            OwnerAddActionOption(
                id = OwnerAddActionId.STOCK_OPNAME,
                title = "Sesuaikan stok",
                subtitle = "Catat hasil cek & penyesuaian stok fisik",
                icon = OwnerIcons.DocumentReport,
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OwnerAddActionSheet(
    visible: Boolean,
    role: String?,
    isPhone: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSelectAction: (OwnerAddActionId) -> Unit,
) {
    if (!visible) return
    val options = remember(role) { buildOwnerAddActions(role) }

    if (isPhone) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.permukaan,
            contentColor = colors.teks,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.garis),
                )
            },
        ) {
            OwnerAddActionSheetContent(
                options = options,
                colors = colors,
                onSelectAction = { id ->
                    onDismiss()
                    onSelectAction(id)
                },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .testTag("owner-add-action-dialog"),
            ) {
                OwnerAddActionSheetContent(
                    options = options,
                    colors = colors,
                    onSelectAction = { id ->
                        onDismiss()
                        onSelectAction(id)
                    },
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}

@Composable
private fun OwnerAddActionSheetContent(
    options: List<OwnerAddActionOption>,
    colors: DagaraColorTokens,
    onSelectAction: (OwnerAddActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner-add-action-sheet"),
    ) {
        Text(
            text = "Tambah",
            style = berandaTextStyle(
                fontSize = 18.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Pilih data atau pencatatan pemilik",
            style = berandaTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.teksKedua,
            ),
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (options.isEmpty()) {
            Text(
                text = "Akun ini belum memiliki akses tambah data.",
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.teksKedua,
                ),
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.garis),
            ) {
                Column {
                    options.forEachIndexed { index, option ->
                        if (index > 0) {
                            HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .testTag("owner-add-action-${option.id.name}")
                                .clickable(role = Role.Button) { onSelectAction(option.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = colors.hijau,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.title,
                                    style = berandaTextStyle(
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.teks,
                                    ),
                                )
                                Text(
                                    text = option.subtitle,
                                    style = berandaTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = colors.teksKedua,
                                    ),
                                )
                            }
                            Icon(
                                imageVector = OwnerIcons.ChevronRight,
                                contentDescription = null,
                                tint = colors.teksKedua,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
