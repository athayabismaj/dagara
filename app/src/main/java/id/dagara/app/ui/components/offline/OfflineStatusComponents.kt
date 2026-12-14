package id.dagara.app.ui.components.offline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val OFFLINE_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
private val OFFLINE_LABEL_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.forLanguageTag("id-ID"))

/**
 * Memformat timestamp epoch milidetik ke format ringkas `DD MMM HH:mm` (WIB).
 */
fun formatOfflineTimestamp(timestampMillis: Long): String {
    return Instant.ofEpochMilli(timestampMillis)
        .atZone(OFFLINE_WIB_ZONE)
        .format(OFFLINE_LABEL_FORMATTER)
}

/**
 * Badge penanda diskon katalog yang tetap berlaku saat transaksi dibuat offline.
 */
@Composable
fun CatalogDiscountOfflineBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("badge-catalog-discount"),
        shape = RoundedCornerShape(999.dp),
        color = BrandTint,
        border = BorderStroke(1.dp, Brand.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.LocalOffer,
                contentDescription = null,
                tint = Brand,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = "Diskon katalog",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Brand,
            )
        }
    }
}

/**
 * Baris info sisa batas kredit dari cache lokal pelanggan.
 */
@Composable
fun CachedCreditLimitInfoRow(
    remainingLimit: BigDecimal,
    cachedAtMillis: Long,
    modifier: Modifier = Modifier,
) {
    val infoText = "Batas kredit: ${remainingLimit.toRupiahText()} · data per ${formatOfflineTimestamp(cachedAtMillis)}"
    Surface(
        modifier = modifier.testTag("cached-credit-limit-row"),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CreditCard,
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = infoText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF334155),
            )
        }
    }
}

/**
 * Badge penanda pelanggan baru yang dibuat saat offline dan belum tersinkron ke server.
 */
@Composable
fun UnsyncedCustomerBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("badge-unsynced-customer"),
        shape = RoundedCornerShape(999.dp),
        color = OwnerAmberBg,
        border = BorderStroke(1.dp, OwnerAmberInk.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = OwnerAmberInk,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = "Belum tersinkron",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerAmberInk,
            )
        }
    }
}

/**
 * Label ringkas penanda waktu pembaruan cache offline ("Data per DD MMM HH:mm" atau string terformat).
 */
@Composable
fun OfflineDataTimestampLabel(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF64748B),
) {
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = modifier,
    )
}

@Composable
fun OfflineDataTimestampLabel(
    timestampMillis: Long,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF64748B),
) {
    OfflineDataTimestampLabel(
        label = "Data per ${formatOfflineTimestamp(timestampMillis)}",
        modifier = modifier,
        color = color,
    )
}
