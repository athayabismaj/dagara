package id.dagara.app.ui.transaksi.faktur

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas

/**
 * Halaman Faktur penjualan A5 sesuai SPESIFIKASI.md poin 18.
 * Pratinjau kertas A5 selalu putih dengan tinta hitam, memakai fungsi gambar tunggal
 * [InvoiceA5Renderer.drawPage] yang sama persis dengan output PDF & PrintManager.
 */
@Composable
internal fun FakturPenjualanScreen(
    data: InvoiceA5Data,
    onBack: () -> Unit,
    onSharePdf: () -> Unit,
    onPrintPdf: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
    fontsOverride: InvoiceA5Fonts? = null,
    failure: String? = null,
    onCloseFailure: () -> Unit = {},
) {
    val context = LocalContext.current
    val fonts = remember(context, fontsOverride) { fontsOverride ?: InvoiceA5Fonts.loadFrom(context) }
    val plan = remember(data, fonts) { InvoiceA5Renderer.planDocument(data, fonts) }
    var zoomed by remember { mutableStateOf(false) }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("faktur-a5-screen"),
    ) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) 32.dp else 16.dp
        val basePaperWidth = minOf(maxWidth - (gutter * 2), 620.dp).coerceAtLeast(240.dp)
        val displayPaperWidth = if (!isTablet && zoomed) basePaperWidth * 1.55f else basePaperWidth

        Column(modifier = Modifier.fillMaxSize()) {
            // Header putih tetap
            Surface(
                color = colors.headerSidebarBilahBawah,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(start = if (isTablet) 22.dp else 6.dp, end = gutter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTablet) 8.dp else 4.dp),
                    ) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "faktur-a5-back-btn",
                        )
                        Text(
                            text = "Faktur penjualan",
                            style = keuanganTextStyle(
                                fontSize = if (isTablet) 20.sp else 17.sp,
                                lineHeight = if (isTablet) 28.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                }
            }

            failure?.let {
                FailureBox(it, colors, Modifier.padding(start = gutter, end = gutter, top = 12.dp), "faktur-a5-failure", onClose = onCloseFailure)
            }

            // Baris info ukuran kertas A5 & jumlah halaman + tombol Perbesar/Kecilkan di HP
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = gutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Ukuran kertas A5 · ${plan.pageCount} halaman",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                    modifier = Modifier.testTag("faktur-a5-page-info"),
                )
                if (!isTablet) {
                    Row(
                        modifier = Modifier
                            .clickable(role = Role.Button) { zoomed = !zoomed }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("faktur-a5-zoom-toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (zoomed) Icons.Outlined.ZoomOut else Icons.Outlined.ZoomIn,
                            contentDescription = null,
                            tint = colors.tautan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (zoomed) "Kecilkan" else "Perbesar",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.tautan),
                        )
                    }
                }
            }

            // Area pratinjau kertas A5 putih (tetap putih di mode gelap!)
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(vScroll)
                    .then(if (!isTablet && zoomed) Modifier.horizontalScroll(hScroll) else Modifier)
                    .padding(horizontal = gutter, vertical = 4.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    val renderScale = if (isTablet || zoomed) 2.5f else 2.2f
                    for (pageIndex in 0 until plan.pageCount) {
                        val pageBitmap = remember(plan, pageIndex, fonts, renderScale) {
                            renderInvoiceA5PageBitmap(plan, pageIndex, fonts, renderScale)
                        }
                        Surface(
                            color = Color.White,
                            border = BorderStroke(1.dp, if (colors.isDark) colors.garisHeader else Color(0xFFD0D5DD)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .width(displayPaperWidth)
                                .aspectRatio(InvoiceA5PageSpec.PAGE_WIDTH_PT / InvoiceA5PageSpec.PAGE_HEIGHT_PT)
                                .testTag("faktur-a5-page-$pageIndex"),
                        ) {
                            Image(
                                bitmap = pageBitmap.asImageBitmap(),
                                contentDescription = "Pratinjau faktur A5 halaman ${pageIndex + 1} dari ${plan.pageCount}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            // Bilah bawah: Bagikan (kiri) dan Cetak PDF (utama)
            Surface(
                color = colors.permukaan,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = gutter, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onSharePdf,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.garisHeader),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("faktur-a5-share-btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    tint = colors.teks,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Bagikan",
                                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
                                )
                            }
                            Button(
                                onClick = onPrintPdf,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.tombolHijau,
                                    contentColor = colors.teksTombolHijau,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(48.dp)
                                    .testTag("faktur-a5-print-btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Cetak PDF",
                                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksTombolHijau),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun renderInvoiceA5PageBitmap(
    plan: InvoiceA5DocumentPlan,
    pageIndex: Int,
    fonts: InvoiceA5Fonts,
    scale: Float = 2f,
): Bitmap {
    val widthPx = (InvoiceA5PageSpec.PAGE_WIDTH_PT * scale).roundToInt().coerceAtLeast(1)
    val heightPx = (InvoiceA5PageSpec.PAGE_HEIGHT_PT * scale).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.scale(scale, scale)
    InvoiceA5Renderer.drawPage(canvas, plan, pageIndex, fonts)
    return bitmap
}
