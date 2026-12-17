package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite

internal data class OwnerNavEntry(
    val destination: DashboardNavDestination,
    val label: String,
    val icon: ImageVector,
    val backofficeTag: String
)

internal val ownerNavEntries = listOf(
    OwnerNavEntry(DashboardNavDestination.BERANDA, "Beranda", OwnerIcons.Home, "nav-HOME"),
    OwnerNavEntry(DashboardNavDestination.TRANSAKSI, "Transaksi", OwnerIcons.Receipt, "nav-TRANSACTIONS"),
    OwnerNavEntry(DashboardNavDestination.KEUANGAN, "Keuangan", OwnerIcons.Wallet, "nav-FINANCE"),
    OwnerNavEntry(DashboardNavDestination.STOK, "Produk", OwnerIcons.Box, "nav-STOCK")
)

/**
 * Menu bawah ponsel (4 tab: Beranda, Transaksi, Keuangan, Produk).
 */
@Composable
internal fun OwnerPhoneBottomNav(
    activeDestination: DashboardNavDestination,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = LightDagaraColors,
) {
    OwnerRedesignedBottomNav(
        activeDestination = if (activeDestination == DashboardNavDestination.MENU) null else activeDestination,
        colors = colors,
        onNavSelect = onNavSelect,
        modifier = modifier,
    )
}

/**
 * Menu samping tablet (rail lebar 88dp, logo toko 40x40, 5 menu tanpa pil penanda seperti versi HP).
 */
@Composable
internal fun OwnerTabletNavRail(
    activeDestination: DashboardNavDestination,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val topPaddingDp = (statusBarTopDp + 16.dp).coerceAtLeast(40.dp)

    Column(
        modifier = modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(SurfaceWhite)
            .navigationBarsPadding()
            .padding(top = topPaddingDp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = 20.dp)
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerHeroGreen),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Storefront,
                tint = OnBrand,
                size = 20.dp
            )
        }

        ownerNavEntries.forEach { entry ->
            val selected = entry.destination == activeDestination
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .heightIn(min = 64.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onNavSelect(entry.destination) }
                    )
                    .testTag(entry.backofficeTag),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier.size(width = 56.dp, height = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = entry.icon,
                        tint = if (selected) OwnerGreenInk else OwnerTextMuted,
                        size = 22.dp
                    )
                }

                Text(
                    text = entry.label,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) OwnerGreenInk else OwnerTextMuted
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
