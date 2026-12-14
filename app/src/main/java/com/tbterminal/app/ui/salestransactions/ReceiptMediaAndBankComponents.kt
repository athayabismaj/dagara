package com.tbterminal.app.ui.salestransactions

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.tbterminal.app.TbTerminalApplication
import com.tbterminal.app.data.media.BackendMediaUrlResolver
import com.tbterminal.app.data.media.ReceiptMediaKind
import com.tbterminal.app.data.remote.dto.ReceiptBankAccountDto
import com.tbterminal.app.data.sync.catalog.CatalogSyncRepository
import com.tbterminal.app.ui.common.ReceiptIdentityUi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Menampilkan gambar media struk (logo/QRIS) yang memprioritaskan file cache lokal
 * agar tetap muncul saat perangkat OFFLINE, lalu fallback ke URL backend terautentikasi saat online.
 */
@Composable
internal fun OfflineCapableReceiptImage(
    localFile: File?,
    remoteUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallback: @Composable () -> Unit = {},
) {
    val fileSignature = remember(localFile) {
        localFile?.let { "${it.absolutePath}:${it.lastModified()}:${it.length()}" }
    }
    val localBitmapState = produceState<Bitmap?>(initialValue = null, key1 = fileSignature) {
        value = if (localFile != null && localFile.isFile && localFile.length() > 0L) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(localFile.absolutePath) }.getOrNull()
            }
        } else {
            null
        }
    }
    val localBitmap = localBitmapState.value
    val resolvedRemote = remember(remoteUrl) { BackendMediaUrlResolver.resolveUrl(remoteUrl) }

    when {
        localBitmap != null -> {
            Image(
                bitmap = localBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier,
            )
        }
        resolvedRemote != null -> {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(resolvedRemote)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier,
                loading = { fallback() },
                error = { fallback() },
            )
        }
        else -> fallback()
    }
}

@Composable
internal fun ReceiptLogoOrEmblem(
    receiptIdentity: ReceiptIdentityUi,
    maxHeight: Dp = 56.dp,
    maxWidth: Dp = 160.dp,
    emblem: @Composable () -> Unit,
) {
    val shouldShowLogo = receiptIdentity.showLogoOnReceipt &&
        (receiptIdentity.logoFile != null || !receiptIdentity.receiptLogoUrl.isNullOrBlank())
    if (shouldShowLogo) {
        Box(
            modifier = Modifier.padding(bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            OfflineCapableReceiptImage(
                localFile = receiptIdentity.logoFile,
                remoteUrl = receiptIdentity.receiptLogoUrl,
                contentDescription = "Logo toko",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(8.dp)),
                fallback = emblem,
            )
        }
    } else {
        emblem()
    }
}

@Composable
internal fun ReceiptBankAndQrisFooter(
    receiptIdentity: ReceiptIdentityUi,
    modifier: Modifier = Modifier,
) {
    val hasBanks = receiptIdentity.bankAccounts.isNotEmpty()
    val hasQris = receiptIdentity.qrisFile != null || !receiptIdentity.qrisUrl.isNullOrBlank()
    if (!hasBanks && !hasQris) return

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (hasBanks) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Pembayaran transfer:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF404944),
                    textAlign = TextAlign.Center,
                )
                receiptIdentity.bankAccounts.forEach { account ->
                    Text(
                        text = "${account.bankName} ${account.accountNumber}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF131B2E),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "a.n. ${account.accountHolder}",
                        fontSize = 10.5.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (hasQris) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Scan QRIS untuk pembayaran:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF404944),
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                ) {
                    OfflineCapableReceiptImage(
                        localFile = receiptIdentity.qrisFile,
                        remoteUrl = receiptIdentity.qrisUrl,
                        contentDescription = "QRIS statis toko",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(132.dp),
                    )
                }
            }
        }
    }
}

internal data class PdfReceiptMediaSnapshot(
    val showLogoOnReceipt: Boolean = false,
    val logoBitmap: Bitmap? = null,
    val qrisBitmap: Bitmap? = null,
    val bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
)

internal fun loadPdfReceiptMediaSnapshot(context: Context): PdfReceiptMediaSnapshot {
    val container = (context.applicationContext as? TbTerminalApplication)?.appContainer ?: return PdfReceiptMediaSnapshot()
    return runCatching {
        runBlocking(Dispatchers.IO) {
            val extras = container.localAppSettingsDataSource.getReceiptIdentityExtras()
            val tenantId = container.sessionManager.readSessionUser()?.tenantId
                ?: container.localAppSettingsDataSource.getActiveTenantId()
            val outletId = extras.outletId
            val logoBmp = if (extras.showLogoOnReceipt && !outletId.isNullOrBlank()) {
                container.receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.LOGO)
                    ?.let { BitmapFactory.decodeFile(it.absolutePath) }
            } else null
            val qrisBmp = if (!outletId.isNullOrBlank()) {
                container.receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.QRIS)
                    ?.let { BitmapFactory.decodeFile(it.absolutePath) }
            } else null
            PdfReceiptMediaSnapshot(
                showLogoOnReceipt = extras.showLogoOnReceipt,
                logoBitmap = logoBmp,
                qrisBitmap = qrisBmp,
                bankAccounts = CatalogSyncRepository.decodeBankAccounts(extras.bankAccountsJson),
            )
        }
    }.getOrDefault(PdfReceiptMediaSnapshot())
}

internal fun drawPdfHeaderLogoIfPresent(
    canvas: Canvas,
    logoBitmap: Bitmap?,
    left: Float,
    topY: Float,
    maxWidth: Float = 54f,
    maxHeight: Float = 28f,
): Float {
    if (logoBitmap == null || logoBitmap.width <= 0 || logoBitmap.height <= 0) return 0f
    val scale = minOf(maxWidth / logoBitmap.width.toFloat(), maxHeight / logoBitmap.height.toFloat())
    val drawW = (logoBitmap.width * scale).coerceAtLeast(10f)
    val drawH = (logoBitmap.height * scale).coerceAtLeast(10f)
    val dst = RectF(left, topY, left + drawW, topY + drawH)
    canvas.drawBitmap(logoBitmap, Rect(0, 0, logoBitmap.width, logoBitmap.height), dst, null)
    return drawW + 8f
}

internal fun drawPdfPaymentTransferAndQris(
    canvas: Canvas,
    snapshot: PdfReceiptMediaSnapshot,
    left: Float,
    startY: Float,
    maxWidth: Float,
    maxY: Float,
): Float {
    var y = startY
    val labelPaint = Paint().apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 7f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    val valuePaint = Paint().apply {
        color = android.graphics.Color.rgb(71, 85, 105)
        textSize = 6.5f
        typeface = Typeface.DEFAULT
        isAntiAlias = true
    }
    if (snapshot.bankAccounts.isNotEmpty() && y + 18f < maxY) {
        canvas.drawText("REKENING TRANSFER:", left, y, labelPaint)
        y += 9f
        snapshot.bankAccounts.take(3).forEach { account ->
            if (y + 9f < maxY) {
                canvas.drawText("${account.bankName} ${account.accountNumber} (a.n. ${account.accountHolder})".take(46), left, y, valuePaint)
                y += 9f
            }
        }
        y += 2f
    }
    val qris = snapshot.qrisBitmap
    if (qris != null && qris.width > 0 && qris.height > 0 && y + 66f < maxY) {
        canvas.drawText("SCAN QRIS:", left, y, labelPaint)
        y += 4f
        val size = minOf(56f, maxWidth)
        val dst = RectF(left, y, left + size, y + size)
        canvas.drawBitmap(qris, Rect(0, 0, qris.width, qris.height), dst, null)
        y += size + 6f
    }
    return y
}
