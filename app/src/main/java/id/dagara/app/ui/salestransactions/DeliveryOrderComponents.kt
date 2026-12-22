package id.dagara.app.ui.salestransactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.OwnerHeaderDropdownCapsule
import id.dagara.app.ui.dashboard.owner.OwnerSelectorDialog
import id.dagara.app.ui.dashboard.owner.OwnerSelectorOptionSpec
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.cssLineBoxHeight
import id.dagara.app.ui.dashboard.owner.formatIndonesianDateShort
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.salestransactions.formatOwnerReceiptDateTime
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val DeliveryWibZone = ZoneId.of("Asia/Jakarta")
private val DeliveryPlaceholderColor = Color(0xFF8A938E)
private val DeliveryCheckboxBorderColor = Color(0xFFC9D0CC)
private val DeliverySigLineColor = Color(0xFFC9D0CC)
private val DeliveryVoidBg = Color(0xFFFFF5F6)
private val DeliveryVoidBorder = Color(0xFFF5C6D3)

internal val DeliveryFleetOptions = listOf(
    "Pick-up toko",
    "Truk engkel",
    "Motor viar",
    "Ambil sendiri"
)

internal val DeliveryInstructionPresets = listOf(
    "Hubungi sebelum tiba",
    "Barang pecah belah",
    "Turunkan di samping proyek"
)

/**
 * Ikon SVG garis (viewBox 24x24, stroke 1.8dp, round cap & join) tepat seperti mockup HTML Surat Jalan.
 */
internal object DeliveryOrderIcons {

    val Pencil: ImageVector by lazy {
        deliveryStrokeIcon(
            name = "DeliveryPencil",
            paths = listOf(
                "M4 20h4L19 9l-4-4L4 16z",
                "M13.5 6.5l4 4"
            )
        )
    }

    val Eye: ImageVector by lazy {
        deliveryStrokeIcon(
            name = "DeliveryEye",
            paths = listOf(
                "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z",
                "M9.2 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0"
            )
        )
    }

    val DocumentPdf: ImageVector by lazy {
        deliveryStrokeIcon(
            name = "DeliveryDocumentPdf",
            paths = listOf(
                "M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z",
                "M14 3v5h5",
                "M9 13h6",
                "M9 17h6"
            )
        )
    }

    val Printer: ImageVector by lazy {
        deliveryStrokeIcon(
            name = "DeliveryPrinter",
            paths = listOf(
                "M7 9V4h10v5",
                roundedRectPath(4f, 9f, 16f, 7f, 2f),
                "M7 14h10v6H7z"
            )
        )
    }

    val ChatBubble: ImageVector by lazy {
        deliveryStrokeIcon(
            name = "DeliveryChatBubble",
            paths = listOf("M4 20l1.3-3.9A8 8 0 1 1 8 19z")
        )
    }

    private fun roundedRectPath(x: Float, y: Float, w: Float, h: Float, r: Float): String {
        val right = x + w
        val bottom = y + h
        return "M${x + r},$y L${right - r},$y A$r,$r 0 0,1 $right,${y + r} " +
            "L$right,${bottom - r} A$r,$r 0 0,1 ${right - r},$bottom " +
            "L${x + r},$bottom A$r,$r 0 0,1 $x,${bottom - r} " +
            "L$x,${y + r} A$r,$r 0 0,1 ${x + r},$y Z"
    }

    private fun deliveryStrokeIcon(
        name: String,
        paths: List<String>,
        strokeWidth: Float = 1.8f
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        val brush = SolidColor(Color.Black)
        paths.forEach { d ->
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = brush,
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }
}

@Immutable
internal data class DeliveryOrderAccess(
    val isAllowed: Boolean,
    val isOwnerShell: Boolean,
    val canPrintThermal: Boolean,
    val canPrintPdf: Boolean,
    val canSendWhatsApp: Boolean
)

internal fun resolveDeliveryOrderAccess(role: String): DeliveryOrderAccess {
    val allowed = AppAccessPolicy.can(role, AppCapability.ALL_TRANSACTIONS) ||
        AppAccessPolicy.can(role, AppCapability.OWN_TRANSACTIONS)
    return DeliveryOrderAccess(
        isAllowed = allowed,
        isOwnerShell = isOwnerPersona(role),
        canPrintThermal = allowed,
        canPrintPdf = allowed,
        canSendWhatsApp = allowed
    )
}

/**
 * State formulir Surat Jalan.
 *
 * TODO: Pisahkan field `fleet` dan `driverName` langsung di [DeliveryOrderFormatter] / serializer catatan
 * `[PENGIRIMAN]` serta sinkronkan template `drawSuratJalan` (PDF) dan `buildDeliveryOrderBytes` (thermal)
 * agar memakai struktur pratinjau Surat Jalan terbaru setelah konfirmasi perubahan format cetak.
 *
 * TODO: Pertimbangkan menyembunyikan atau menandai opsional `Alamat kirim`, `Nama sopir`, `Nomor polisi`,
 * dan `Ongkos kirim` saat armada `"Ambil sendiri"` dipilih (belum ada aturan di desain final).
 */
@Immutable
internal data class DeliveryOrderDraft(
    val recipientName: String,
    val recipientPhone: String,
    val deliveryAddress: String,
    val fleet: String,
    val driverName: String,
    val vehiclePlate: String,
    val deliveryFeeInput: String,
    val specialInstructions: String
) {
    fun toDeliveryOrderData(): DeliveryOrderFormatter.DeliveryOrderData =
        DeliveryOrderFormatter.DeliveryOrderData(
            recipientName = recipientName.trim(),
            recipientPhone = recipientPhone.trim(),
            address = deliveryAddress.trim(),
            courier = combineFleetAndDriver(fleet = fleet, driverName = driverName),
            vehiclePlate = normalizeVehiclePlateInput(vehiclePlate).trim(),
            deliveryFeeText = formatDeliveryFeeDisplay(deliveryFeeInput),
            specialInstructions = specialInstructions.trim()
        )

    companion object {
        fun fromTransaction(transaction: CashTransactionDetail): DeliveryOrderDraft {
            val parsed = DeliveryOrderFormatter.parseDeliveryInfo(transaction.notes)
            val (fleet, driver) = resolveFleetAndDriverFromParsed(parsed.courier)
            val rawCustomer = transaction.customerName?.trim().orEmpty()
            val prefilledRecipient = if (
                rawCustomer.isNotEmpty() && !rawCustomer.equals("Pelanggan Umum", ignoreCase = true)
            ) {
                rawCustomer
            } else {
                ""
            }
            return DeliveryOrderDraft(
                recipientName = prefilledRecipient,
                recipientPhone = parsed.recipientPhone.orEmpty().trim(),
                deliveryAddress = parsed.address.orEmpty().trim(),
                fleet = fleet,
                driverName = driver,
                vehiclePlate = normalizeVehiclePlateInput(parsed.vehiclePlate.orEmpty()).trim(),
                deliveryFeeInput = parsed.deliveryFeeText
                    .orEmpty()
                    .let(::formatRupiahThousandsInput)
                    .takeUnless { it == "0" }
                    .orEmpty(),
                specialInstructions = parsed.specialInstructions.orEmpty().trim()
            )
        }
    }
}

internal fun resolveInitialDeliveryOrderTab(notes: String?): Int {
    val parsed = DeliveryOrderFormatter.parseDeliveryInfo(notes)
    return if (parsed.address.isNullOrBlank()) 0 else 1
}

internal fun normalizeFleetLabel(raw: String): String {
    val trimmed = raw.trim()
    val matched = DeliveryFleetOptions.firstOrNull { it.equals(trimmed, ignoreCase = true) }
    if (matched != null) return matched
    val lower = trimmed.lowercase(Locale.ROOT)
    return when {
        "pick-up" in lower || "pickup" in lower -> "Pick-up toko"
        "engkel" in lower -> "Truk engkel"
        "viar" in lower || "motor" in lower -> "Motor viar"
        "ambil sendiri" in lower -> "Ambil sendiri"
        else -> "Pick-up toko"
    }
}

// TODO: Hapus heuristik pemisahan armada vs sopir setelah catatan [PENGIRIMAN] menyimpan field terpisah.
internal fun resolveFleetAndDriverFromParsed(rawCourier: String?): Pair<String, String> {
    val trimmed = rawCourier?.trim().orEmpty()
    if (trimmed.isEmpty()) return "Pick-up toko" to ""

    val bulletSplit = trimmed.split("·", limit = 2)
    if (bulletSplit.size == 2) {
        return normalizeFleetLabel(bulletSplit[0]) to bulletSplit[1].trim()
    }

    val lower = trimmed.lowercase(Locale.ROOT)
    val matchedKnown = DeliveryFleetOptions.any { option ->
        when (option) {
            "Pick-up toko" -> "pick-up" in lower || "pickup" in lower
            "Truk engkel" -> "engkel" in lower
            "Motor viar" -> "viar" in lower || "motor" in lower
            "Ambil sendiri" -> "ambil sendiri" in lower
            else -> false
        }
    }
    return if (matchedKnown) {
        normalizeFleetLabel(trimmed) to ""
    } else {
        "Pick-up toko" to trimmed
    }
}

internal fun combineFleetAndDriver(fleet: String, driverName: String): String {
    val cleanFleet = normalizeFleetLabel(fleet)
    val cleanDriver = driverName.trim()
    return if (cleanDriver.isEmpty()) cleanFleet else "$cleanFleet · $cleanDriver"
}

internal fun normalizeVehiclePlateInput(raw: String): String =
    raw.uppercase(Locale.ROOT)

internal fun formatRupiahThousandsInput(raw: String): String {
    val digitsOnly = raw.filter(Char::isDigit)
    if (digitsOnly.isEmpty()) return ""
    val normalized = digitsOnly.trimStart('0').ifEmpty { "0" }
    return normalized
        .reversed()
        .chunked(3)
        .joinToString(".")
        .reversed()
}

internal fun formatDeliveryFeeDisplay(rawDigitsOrFormatted: String): String {
    val formatted = formatRupiahThousandsInput(rawDigitsOrFormatted)
    return if (formatted.isEmpty() || formatted == "0") "" else "Rp $formatted"
}

internal fun appendUniqueQuickInstruction(current: String, preset: String): String {
    val cleanPreset = preset.trim()
    if (cleanPreset.isEmpty()) return current
    val existingTokens = current
        .split(',', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (existingTokens.any { it.equals(cleanPreset, ignoreCase = true) }) {
        return current
    }
    val trimmedCurrent = current.trimEnd { it == ',' || it.isWhitespace() }
    return if (trimmedCurrent.isEmpty()) {
        cleanPreset
    } else {
        "$trimmedCurrent, $cleanPreset"
    }
}

internal fun formatDeliveryNoteDateShort(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "-"
    runCatching {
        return formatIndonesianDateShort(
            OffsetDateTime.parse(trimmed).atZoneSameInstant(DeliveryWibZone).toLocalDate()
        )
    }
    runCatching {
        return formatIndonesianDateShort(
            Instant.parse(trimmed).atZone(DeliveryWibZone).toLocalDate()
        )
    }
    runCatching {
        return formatIndonesianDateShort(LocalDateTime.parse(trimmed).toLocalDate())
    }
    runCatching {
        return formatIndonesianDateShort(LocalDate.parse(trimmed.take(10)))
    }
    return trimmed
}

internal fun formatDeliveryItemQty(quantity: BigDecimal): String =
    if (quantity.stripTrailingZeros().scale() <= 0) {
        quantity.setScale(0, RoundingMode.HALF_UP).toPlainString()
    } else {
        quantity.stripTrailingZeros().toPlainString()
    }

internal fun resolvePreviewRecipientName(
    draftRecipientName: String,
    transactionCustomerName: String?
): String = draftRecipientName.trim().ifBlank {
    transactionCustomerName?.trim()?.takeIf { it.isNotEmpty() } ?: "Pelanggan Umum"
}

internal fun resolvePreviewAddressDisplay(
    address: String,
    fleet: String
): Pair<String, Boolean> {
    val cleanAddress = address.trim()
    return when {
        cleanAddress.isNotEmpty() -> cleanAddress to false
        fleet.trim().equals("Ambil sendiri", ignoreCase = true) -> "Diambil di toko" to false
        else -> "Belum diisi" to true
    }
}

internal fun resolvePreviewRecipientSignatureName(
    draftRecipientName: String,
    transactionCustomerName: String?
): String {
    val explicit = draftRecipientName.trim()
    if (explicit.isNotEmpty()) return explicit
    val fromTransaction = transactionCustomerName?.trim().orEmpty()
    return if (
        fromTransaction.isNotEmpty() && !fromTransaction.equals("Pelanggan Umum", ignoreCase = true)
    ) {
        fromTransaction
    } else {
        ""
    }
}

internal fun buildDeliveryItemsSummary(items: List<CashTransactionItem>): String {
    if (items.isEmpty()) return "0 jenis"
    val totalQty = items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.quantity) }
    val qtyText = formatDeliveryItemQty(totalQty)
    val unitLabel = resolveSummaryTotalUnitLabel(items = items, fallback = "unit")
    return "${items.size} jenis · $qtyText $unitLabel"
}

/**
 * Kapsul dropdown pengalih Formulir/Pratinjau di kanan header hijau ponsel (gaya seragam
 * dengan pemilih periode di Beranda Owner).
 */
@Composable
internal fun DeliveryOrderModeDropdown(
    activeTab: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLabel = if (activeTab == 0) "Formulir" else "Pratinjau"
    OwnerHeaderDropdownCapsule(
        label = activeLabel,
        expanded = expanded,
        contentDescription = "Tampilan: $activeLabel",
        testTag = "delivery-order-mode-dropdown",
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Sheet pemilih tampilan Formulir atau Pratinjau untuk Surat Jalan ponsel, menggunakan pola
 * bottom sheet yang sama dengan pemilih periode di halaman Beranda.
 */
@Composable
internal fun DeliveryOrderModeSelectorDialog(
    activeTab: Int,
    isTablet: Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    OwnerSelectorDialog(
        title = "Pilih tampilan",
        options = listOf(
            OwnerSelectorOptionSpec(
                value = 0,
                title = "Formulir",
                description = "Isi data penerima, armada, dan pengiriman",
                icon = DeliveryOrderIcons.Pencil,
                testTag = "delivery-order-mode-form"
            ),
            OwnerSelectorOptionSpec(
                value = 1,
                title = "Pratinjau",
                description = "Lihat dokumen Surat jalan siap cetak",
                icon = DeliveryOrderIcons.Eye,
                testTag = "delivery-order-mode-preview"
            )
        ),
        selectedValue = activeTab,
        isTablet = isTablet,
        onSelect = onSelect,
        onDismiss = onDismiss,
        scrimTestTag = "delivery-order-mode-selector-scrim",
        sheetTestTag = "delivery-order-mode-selector-sheet",
        handleTestTag = "delivery-order-mode-selector-handle"
    )
}

@Composable
internal fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = if (singleLine) 52.dp else 88.dp,
    prefixText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    formatNumericWithThousands: Boolean = false,
    testTag: String = ""
) {
    var isFocused by remember { mutableStateOf(false) }
    var numericFieldValue by remember {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    if (formatNumericWithThousands && value != numericFieldValue.text) {
        numericFieldValue = TextFieldValue(value, TextRange(value.length))
    }

    val isNumericOrPhone = keyboardOptions.keyboardType == KeyboardType.Number ||
        keyboardOptions.keyboardType == KeyboardType.Phone
    val inputLineHeight = if (singleLine) 20.sp else 22.sp
    val inputTextStyle = ownerTextStyle(
        fontSize = 16.sp,
        lineHeight = inputLineHeight,
        fontWeight = FontWeight.Normal,
        color = Ink,
        tabularNumbers = isNumericOrPhone || formatNumericWithThousands
    )
    val placeholderTextStyle = ownerTextStyle(
        fontSize = 16.sp,
        lineHeight = inputLineHeight,
        fontWeight = FontWeight.Normal,
        color = DeliveryPlaceholderColor
    )
    val borderColor = if (isFocused) Brand else OwnerBorder
    val borderWidth = if (isFocused) 1.5.dp else 1.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
                .padding(
                    horizontal = 16.dp,
                    vertical = if (singleLine) 12.dp else 15.dp
                ),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
            ) {
                if (prefixText != null) {
                    Text(
                        text = prefixText,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = Muted
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
                ) {
                    if (formatNumericWithThousands) {
                        BasicTextField(
                            value = numericFieldValue,
                            onValueChange = { next ->
                                val rawCursor = next.selection.start.coerceIn(0, next.text.length)
                                val digitsBeforeCursor = next.text
                                    .substring(0, rawCursor)
                                    .count(Char::isDigit)
                                val formatted = formatRupiahThousandsInput(next.text)
                                val nextCursor = if (formatted.isEmpty()) {
                                    0
                                } else {
                                    indexAfterDigits(formatted, digitsBeforeCursor)
                                }
                                numericFieldValue = TextFieldValue(
                                    text = formatted,
                                    selection = TextRange(nextCursor)
                                )
                                onValueChange(formatted)
                            },
                            singleLine = true,
                            textStyle = inputTextStyle,
                            cursorBrush = SolidColor(Brand),
                            keyboardOptions = keyboardOptions,
                            keyboardActions = keyboardActions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
                            decorationBox = { innerTextField ->
                                if (numericFieldValue.text.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        style = placeholderTextStyle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        )
                    } else {
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            singleLine = singleLine,
                            minLines = if (singleLine) 1 else 3,
                            maxLines = if (singleLine) 1 else 6,
                            textStyle = inputTextStyle,
                            cursorBrush = SolidColor(Brand),
                            keyboardOptions = keyboardOptions,
                            keyboardActions = keyboardActions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
                            decorationBox = { innerTextField ->
                                if (value.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        style = placeholderTextStyle,
                                        maxLines = if (singleLine) 1 else 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun indexAfterDigits(formatted: String, targetDigitCount: Int): Int {
    if (targetDigitCount <= 0) return 0
    var seenDigits = 0
    formatted.forEachIndexed { index, ch ->
        if (ch.isDigit()) {
            seenDigits++
            if (seenDigits == targetDigitCount) {
                return index + 1
            }
        }
    }
    return formatted.length
}

/**
 * Chip pilihan armada: latar SELALU putih, terpilih ditandai border brand 2dp + teks brand SemiBold.
 */
@Composable
internal fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderWidth = if (selected) 2.dp else 1.dp
    val borderColor = if (selected) Brand else OwnerBorder
    val textColor = if (selected) Brand else Ink
    val fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceWhite)
            .border(borderWidth, borderColor, RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = fontWeight,
                color = textColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun QuickAddChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "+ $label",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DeliveryOrderVoidNotice(
    isVoided: Boolean,
    isRefunded: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isVoided && !isRefunded) return
    val bg = if (isVoided) DeliveryVoidBg else OwnerAmberBg
    val border = if (isVoided) DeliveryVoidBorder else OwnerAmberInk.copy(alpha = 0.3f)
    val fg = if (isVoided) FieldErrorColor else OwnerAmberInk
    val message = if (isVoided) {
        "Transaksi telah dibatalkan (VOID). Surat jalan hanya berfungsi sebagai arsip pengiriman."
    } else {
        "Transaksi memiliki pengembalian dana (Refund). Pastikan ulang item fisik sebelum barang dilepas."
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("delivery-order-status-banner")
    ) {
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = fg
            )
        )
    }
}

@Composable
internal fun DeliveryOrderFormContent(
    draft: DeliveryOrderDraft,
    onDraftChange: (DeliveryOrderDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("delivery-order-form")
    ) {
        FormSectionTitle(text = "Penerima")
        Spacer(modifier = Modifier.height(16.dp))
        LabeledField(
            label = "Nama penerima",
            value = draft.recipientName,
            onValueChange = { onDraftChange(draft.copy(recipientName = it)) },
            placeholder = "Nama penerima atau mandor",
            testTag = "delivery-field-recipient"
        )
        Spacer(modifier = Modifier.height(16.dp))
        LabeledField(
            label = "Nomor HP",
            value = draft.recipientPhone,
            onValueChange = { onDraftChange(draft.copy(recipientPhone = it)) },
            placeholder = "08xx-xxxx-xxxx",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            testTag = "delivery-field-phone"
        )
        Spacer(modifier = Modifier.height(16.dp))
        LabeledField(
            label = "Alamat kirim",
            value = draft.deliveryAddress,
            onValueChange = { onDraftChange(draft.copy(deliveryAddress = it)) },
            placeholder = "Alamat lengkap tujuan",
            singleLine = false,
            minHeight = 88.dp,
            testTag = "delivery-field-address"
        )

        Spacer(modifier = Modifier.height(32.dp))

        FormSectionTitle(text = "Armada")
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DeliveryFleetOptions.chunked(2).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowOptions.forEach { option ->
                        SelectChip(
                            label = option,
                            selected = draft.fleet.equals(option, ignoreCase = true),
                            onClick = { onDraftChange(draft.copy(fleet = option)) },
                            modifier = Modifier.weight(1f),
                            testTag = "delivery-fleet-${option.lowercase(Locale.ROOT).replace(" ", "-")}"
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            LabeledField(
                label = "Nama sopir",
                value = draft.driverName,
                onValueChange = { onDraftChange(draft.copy(driverName = it)) },
                placeholder = "Nama sopir",
                modifier = Modifier.weight(1f),
                testTag = "delivery-field-driver"
            )
            LabeledField(
                label = "Nomor polisi",
                value = draft.vehiclePlate,
                onValueChange = {
                    onDraftChange(draft.copy(vehiclePlate = normalizeVehiclePlateInput(it)))
                },
                placeholder = "B 1234 XX",
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters
                ),
                modifier = Modifier.weight(1f),
                testTag = "delivery-field-plate"
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        FormSectionTitle(text = "Pengiriman")
        Spacer(modifier = Modifier.height(16.dp))
        LabeledField(
            label = "Ongkos kirim",
            value = draft.deliveryFeeInput,
            onValueChange = { onDraftChange(draft.copy(deliveryFeeInput = it)) },
            placeholder = "0",
            prefixText = "Rp",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            formatNumericWithThousands = true,
            testTag = "delivery-field-fee"
        )
        Spacer(modifier = Modifier.height(16.dp))
        LabeledField(
            label = "Instruksi untuk sopir",
            value = draft.specialInstructions,
            onValueChange = { onDraftChange(draft.copy(specialInstructions = it)) },
            placeholder = "Contoh: bongkar di samping proyek",
            singleLine = false,
            minHeight = 88.dp,
            testTag = "delivery-field-notes"
        )
        Spacer(modifier = Modifier.height(12.dp))
        DeliveryChipWrapRow(
            horizontalSpacing = 8.dp,
            verticalSpacing = 8.dp
        ) {
            DeliveryInstructionPresets.forEachIndexed { index, preset ->
                QuickAddChip(
                    label = preset,
                    onClick = {
                        val updated = appendUniqueQuickInstruction(draft.specialInstructions, preset)
                        if (updated != draft.specialInstructions) {
                            onDraftChange(draft.copy(specialInstructions = updated))
                        }
                    },
                    testTag = "delivery-preset-$index"
                )
            }
        }
    }
}

@Composable
private fun FormSectionTitle(text: String) {
    Text(
        text = text,
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        modifier = Modifier
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )
}

@Composable
private fun DeliveryChipWrapRow(
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val rows = mutableListOf<List<Pair<Placeable, Int>>>()
        var currentRow = mutableListOf<Pair<Placeable, Int>>()
        var currentRowWidth = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else hGap + placeable.width
            if (currentRow.isNotEmpty() && currentRowWidth + neededWidth > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf(placeable to 0)
                currentRowWidth = placeable.width
            } else {
                val x = if (currentRow.isEmpty()) 0 else currentRowWidth + hGap
                currentRow.add(placeable to x)
                currentRowWidth += neededWidth
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val totalHeight = rows.foldIndexed(0) { rowIdx, acc, row ->
            val rowHeight = row.maxOfOrNull { it.first.height } ?: 0
            acc + rowHeight + if (rowIdx > 0) vGap else 0
        }

        layout(width = maxWidth, height = totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIdx, row ->
                if (rowIdx > 0) y += vGap
                val rowHeight = row.maxOfOrNull { it.first.height } ?: 0
                row.forEach { (placeable, x) ->
                    placeable.placeRelative(x = x, y = y)
                }
                y += rowHeight
            }
        }
    }
}

/**
 * Kartu pratinjau Surat Jalan yang dipakai bersama di tab Pratinjau ponsel (border 1dp) dan
 * panel hijau tablet (tanpa border).
 */
@Composable
internal fun DeliveryNotePreview(
    transaction: CashTransactionDetail,
    draft: DeliveryOrderDraft,
    deliveryData: DeliveryOrderFormatter.DeliveryOrderData,
    showBorder: Boolean,
    modifier: Modifier = Modifier
) {
    val receiptNo = transaction.receiptNumber()
    val dateTimeDisplay = remember(transaction.createdAt) {
        formatOwnerReceiptDateTime(transaction.createdAt)
    }
    val recipientDisplay = resolvePreviewRecipientName(
        draftRecipientName = deliveryData.recipientName,
        transactionCustomerName = transaction.customerName
    )
    val recipientPhoneDisplay = deliveryData.recipientPhone.trim()
    val fleetDisplay = draft.fleet.ifBlank { "Pick-up toko" }
    val (addressDisplay, isAddressPlaceholder) = resolvePreviewAddressDisplay(
        address = deliveryData.address,
        fleet = fleetDisplay
    )
    val driverDisplay = draft.driverName.trim()
    val plateDisplay = deliveryData.vehiclePlate.trim()
    val feeDisplay = deliveryData.deliveryFeeText.trim()
    val instructionsDisplay = deliveryData.specialInstructions.trim()
    val itemsSummaryDisplay = remember(transaction.items) {
        buildDeliveryItemsSummary(transaction.items)
    }
    val cashierDisplay = transaction.cashierName?.trim()?.takeIf { it.isNotEmpty() }.orEmpty()
    val recipientSignatureDisplay = resolvePreviewRecipientSignatureName(
        draftRecipientName = deliveryData.recipientName,
        transactionCustomerName = transaction.customerName
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .let { if (showBorder) it.border(1.dp, OwnerBorder, RoundedCornerShape(16.dp)) else it }
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .testTag("delivery-order-preview-doc")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "SURAT JALAN",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Muted,
                    letterSpacing = (12f * 0.08f).sp
                ),
                textAlign = TextAlign.Center
            )
            val doStoreName = LocalStoreIdentity.current.displayStoreName()
            if (doStoreName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = doStoreName,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    ),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "SJ-$receiptNo",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Brand,
                    tabularNumbers = true
                ),
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        PreviewHairlineDivider()
        Spacer(modifier = Modifier.height(6.dp))

        PreviewMetaRow(
            label = "Tanggal terbit",
            value = dateTimeDisplay,
            tabularNumbers = true
        )
        PreviewMetaRow(
            label = "No. faktur",
            value = receiptNo,
            tabularNumbers = true
        )

        Spacer(modifier = Modifier.height(4.dp))
        PreviewHairlineDivider()
        Spacer(modifier = Modifier.height(8.dp))

        PreviewSectionLabel(text = "TUJUAN PENGIRIMAN")
        Spacer(modifier = Modifier.height(2.dp))
        PreviewMetaRow(
            label = "Penerima",
            value = recipientDisplay,
            valueFontWeight = FontWeight.SemiBold
        )
        if (recipientPhoneDisplay.isNotEmpty()) {
            PreviewMetaRow(
                label = "No. HP / WA",
                value = recipientPhoneDisplay,
                tabularNumbers = true
            )
        }
        PreviewMetaRow(
            label = "Alamat kirim",
            value = addressDisplay,
            valueColor = if (isAddressPlaceholder) DeliveryPlaceholderColor else Ink
        )

        Spacer(modifier = Modifier.height(4.dp))
        PreviewHairlineDivider()
        Spacer(modifier = Modifier.height(8.dp))

        PreviewSectionLabel(text = "LOGISTIK & ARMADA")
        Spacer(modifier = Modifier.height(2.dp))
        PreviewMetaRow(
            label = "Armada",
            value = fleetDisplay
        )
        if (driverDisplay.isNotEmpty()) {
            PreviewMetaRow(label = "Sopir", value = driverDisplay)
        }
        if (plateDisplay.isNotEmpty()) {
            PreviewMetaRow(label = "No. polisi", value = plateDisplay)
        }
        if (feeDisplay.isNotEmpty()) {
            PreviewMetaRow(
                label = "Ongkos kirim",
                value = feeDisplay,
                tabularNumbers = true
            )
        }
        if (instructionsDisplay.isNotEmpty()) {
            PreviewMetaRow(label = "Instruksi", value = instructionsDisplay)
        }

        Spacer(modifier = Modifier.height(4.dp))
        PreviewHairlineDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cek · Rincian barang",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Muted
                )
            )
            Text(
                text = "Qty & Satuan",
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Muted
                )
            )
        }

        transaction.items.forEachIndexed { index, item ->
            val unitLabel = item.unitName?.trim()?.takeIf { it.isNotEmpty() } ?: "pcs"
            val qtyText = "${formatDeliveryItemQty(item.quantity)} $unitLabel"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .border(1.5.dp, DeliveryCheckboxBorderColor, RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${index + 1}. ${item.productName}",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = Ink
                        )
                    )
                    item.note?.trim()?.takeIf { it.isNotEmpty() }?.let { note ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Cat: $note",
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Normal,
                                color = Muted
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = qtyText,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    textAlign = TextAlign.End
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        PreviewHairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Total muatan",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
            Text(
                text = itemsSummaryDisplay,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    tabularNumbers = true
                ),
                textAlign = TextAlign.End
            )
        }
        PreviewHairlineDivider()
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SignatureBlock(
                roleLabel = "Kasir",
                signerName = cashierDisplay,
                modifier = Modifier.weight(1f)
            )
            SignatureBlock(
                roleLabel = "Sopir",
                signerName = driverDisplay,
                modifier = Modifier.weight(1f)
            )
            SignatureBlock(
                roleLabel = "Penerima",
                signerName = recipientSignatureDisplay,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Barang diterima dalam kondisi baik dan lengkap.",
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PreviewSectionLabel(text: String) {
    Text(
        text = text,
        style = ownerTextStyle(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Muted,
            letterSpacing = (12f * 0.04f).sp
        )
    )
}

@Composable
private fun PreviewHairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun PreviewMetaRow(
    label: String,
    value: String,
    valueFontWeight: FontWeight = FontWeight.Normal,
    valueColor: Color = Ink,
    tabularNumbers: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            )
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = valueFontWeight,
                color = valueColor,
                tabularNumbers = tabularNumbers
            ),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SignatureBlock(
    roleLabel: String,
    signerName: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = roleLabel,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(38.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(1.dp)
                .background(DeliverySigLineColor)
        )
        if (signerName.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = signerName,
                style = ownerTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

/**
 * Footer aksi tetap di bagian bawah ponsel maupun panel kanan tablet.
 */
@Composable
internal fun ActionFooter(
    access: DeliveryOrderAccess,
    isPrintingThermal: Boolean,
    onPrintPdfClick: () -> Unit,
    onPrintThermalClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryInteraction = remember { MutableInteractionSource() }
    val thermalInteraction = remember { MutableInteractionSource() }
    val waInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (access.canPrintPdf) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brand)
                    .clickable(
                        interactionSource = primaryInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onPrintPdfClick
                    )
                    .padding(horizontal = 16.dp)
                    .testTag("delivery-order-action-pdf"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OwnerVectorIcon(
                        imageVector = DeliveryOrderIcons.DocumentPdf,
                        tint = OnBrand,
                        size = 20.dp
                    )
                    Text(
                        text = "Cetak PDF",
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OnBrand
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (access.canPrintThermal || access.canSendWhatsApp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (access.canPrintThermal) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = thermalInteraction,
                                indication = null,
                                enabled = !isPrintingThermal,
                                role = Role.Button,
                                onClick = onPrintThermalClick
                            )
                            .padding(horizontal = 12.dp)
                            .testTag("delivery-order-action-thermal"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OwnerVectorIcon(
                                imageVector = DeliveryOrderIcons.Printer,
                                tint = Ink,
                                size = 18.dp
                            )
                            Text(
                                text = if (isPrintingThermal) "Mencetak..." else "Cetak thermal",
                                style = ownerTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (access.canSendWhatsApp) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = waInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onWhatsAppClick
                            )
                            .padding(horizontal = 12.dp)
                            .testTag("delivery-order-action-wa"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OwnerVectorIcon(
                                imageVector = DeliveryOrderIcons.ChatBubble,
                                tint = Ink,
                                size = 18.dp
                            )
                            Text(
                                text = "WhatsApp",
                                style = ownerTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeliveryOrderAccessDeniedBlock(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag("delivery-order-access-denied"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Akses Surat Jalan dibatasi",
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Role akun ini tidak memiliki izin membuka Surat Jalan transaksi.",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brand)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onBack
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Kembali",
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}
