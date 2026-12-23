package id.dagara.app.ui.produk.shared

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Header sederhana halaman turunan Produk: tombol kembali dan judul. */
@Composable
internal fun ProdukBackHeader(
    title: String,
    isTablet: Boolean,
    isScrolled: Boolean,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().syncButtonObstacle(SyncObstacleKind.HEADER),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                    .padding(horizontal = if (isTablet) 20.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProdukHeaderIconButton(
                    icon = KeuanganIcons.ChevronLeft,
                    description = "Kembali",
                    colors = colors,
                    onClick = onBack,
                    testTag = "produk-kembali",
                )
                Text(
                    text = title,
                    style = produkTextStyle(
                        fontSize = if (isTablet) 20.sp else 17.sp,
                        lineHeight = if (isTablet) 28.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        }
    }
}

/** Dipakai layar lama yang butuh data produk lengkap: kerangka selama memuat, pesan jelas bila gagal. */
@Composable
internal fun ProdukLoadGate(
    title: String,
    error: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize().background(colors.latar).testTag("produk-memuat")) {
        ProdukBackHeader(title = title, isTablet = false, isScrolled = false, colors = colors, onBack = onBack)
        Box(modifier = Modifier.padding(16.dp)) {
            if (error == null) {
                SkeletonCard(count = 4, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
            } else {
                EmptyStateBlock(
                    icon = ProdukIcons.Package,
                    title = "Produk belum bisa dimuat",
                    message = error,
                    actionLabel = "Coba lagi",
                    onAction = onRetry,
                    colors = colors,
                    actionTestTag = "produk-coba-lagi",
                )
            }
        }
    }
}
