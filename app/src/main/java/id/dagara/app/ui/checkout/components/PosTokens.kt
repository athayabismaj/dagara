package id.dagara.app.ui.checkout.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Skala tipografi baku untuk halaman Kasir POS, mengikuti bahasa desain Owner
 * dengan ukuran teks minimum 12sp agar mudah dibaca di toko.
 */
internal object PosTypography {
    fun title(color: Color = OnBrand): TextStyle = ownerTextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        letterSpacing = (-0.01).em
    )

    fun section(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        color = color
    )

    fun itemTitle(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        color = color
    )

    fun body(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        color = color,
        tabularNumbers = true
    )

    fun bodyMedium(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        tabularNumbers = true
    )

    fun supporting(color: Color = OwnerTextMuted): TextStyle = ownerTextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        color = color,
        tabularNumbers = true
    )

    fun caption(
        color: Color = OwnerTextMuted,
        fontWeight: FontWeight = FontWeight.Medium
    ): TextStyle = ownerTextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = fontWeight,
        color = color,
        tabularNumbers = true
    )

    fun price(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 16.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        tabularNumbers = true
    )

    fun total(color: Color = OwnerTextPrimary): TextStyle = ownerTextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        tabularNumbers = true
    )
}

/**
 * Token jarak, radius, dan ukuran sentuh untuk halaman Kasir POS berbasis grid 4/8dp.
 */
internal object PosMetrics {
    val PhoneHorizontalPadding = 16.dp
    val TabletHorizontalPadding = 24.dp
    val SectionGap = 24.dp
    val ItemGap = 12.dp
    val SmallGap = 8.dp
    val SheetRadius = 24.dp
    val CardRadius = 16.dp
    val ControlRadius = 12.dp
    val ThumbnailRadius = 12.dp
    val SearchBarHeight = 48.dp
    val MinTouchTarget = 48.dp
    val CartBarHeight = 56.dp
    val PrimaryButtonHeight = 52.dp
    val PhoneThumbnailSize = 44.dp
    val TabletThumbnailSize = 48.dp
}

private val ShiftTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm")

/**
 * Mengubah timestamp ISO-8601 waktu buka shift menjadi format jam lokal `HH.mm`,
 * atau mengembalikan `null` jika format tidak valid.
 */
internal fun formatShiftOpenedTime(openedAt: String): String? {
    val trimmed = openedAt.trim()
    if (trimmed.isEmpty()) return null
    val zone = ZoneId.systemDefault()
    return runCatching {
        OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).format(ShiftTimeFormatter)
    }.recoverCatching {
        Instant.parse(trimmed).atZone(zone).format(ShiftTimeFormatter)
    }.recoverCatching {
        LocalDateTime.parse(trimmed).format(ShiftTimeFormatter)
    }.getOrNull()
}
