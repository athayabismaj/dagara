package id.dagara.app.ui.cash.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.text.NumberFormat
import java.util.Locale

private val Rose50 = FieldErrorColor.copy(alpha = 0.08f)
private val RoseBorder = FieldErrorColor.copy(alpha = 0.35f)

private fun formatIDR(value: Long): String {
    return NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID")).format(value)
}

private fun parseAmount(input: String): Long {
    val parsed = parseWholeRupiahInput(input)?.toLong()
    if (parsed != null) return parsed.coerceAtLeast(0L)
    val clean = input.substringBefore(',').filter { it.isDigit() }
    return clean.toLongOrNull() ?: 0L
}

internal fun applyPettyCashQuickChip(currentInput: String, addVal: Long): String {
    return formatIDR(parseAmount(currentInput) + addVal)
}

/**
 * Bottom Sheet Modal Kas Keluar & Kas Masuk (Petty Cash).
 * Dibuat persis sesuai desain mockup HTML terbaru:
 * - Top Grab Handle Bar
 * - Header dengan judul "Kas Keluar & Kas Masuk" dan subjudul dinamis
 * - Underline Tab Navigation Switcher (Kas Keluar merah rose vs Kas Masuk hijau forest)
 * - Pilihan Kategori Cepat (berbeda untuk keluar dan masuk)
 * - Input Nominal (Rp) dengan chips cepat (+10rb, +20rb, +50rb, +100rb)
 * - Input Catatan / Alasan
 * - Stacked Native Mobile Action Buttons (Simpan Pengeluaran / Simpan Kas Masuk & Batal)
 */
@Composable
fun PettyCashDialog(
    selectedType: CashMovementType = CashMovementType.CASH_OUT,
    amountInput: String,
    categoryInput: String,
    descriptionInput: String,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    /** Catatan ini sudah dikirim dan jawabannya belum pasti: isinya terkunci, tombolnya memeriksa lagi. */
    isUncertain: Boolean = false,
    onTypeChanged: (CashMovementType) -> Unit,
    onAmountChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val isCashIn = selectedType == CashMovementType.CASH_IN

    val categoriesKeluar = remember {
        listOf("Bensin Armada", "Air / Galon", "Konsumsi Toko", "ATK & Lakban", "Lainnya")
    }
    val categoriesMasuk = remember {
        listOf("Tambah Modal Kembalian", "Setoran Brankas", "Titipan Kasir", "Lainnya")
    }
    val currentCategories = if (isCashIn) categoriesMasuk else categoriesKeluar

    AppSheetModal(
        title = "Kas keluar & kas masuk",
        subtitle = if (isCashIn) {
            "Catat kas masuk atau penambahan modal laci"
        } else {
            "Catat petty cash atau mutasi uang laci"
        },
        onDismiss = { if (!isSubmitting) onDismiss() },
        dismissOnClickOutside = !isSubmitting,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = if (isUncertain) "Periksa lagi" else if (!isCashIn) "Simpan pengeluaran" else "Simpan kas masuk",
                onPrimaryClick = onConfirm,
                secondaryText = if (isUncertain) "Tutup" else "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = !isSubmitting,
                secondaryEnabled = !isSubmitting,
                isLoading = isSubmitting,
                isDestructive = !isCashIn
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Underline Tab Navigation Switcher
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = OwnerDivider,
                    thickness = 1.dp
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Tab Kas Keluar
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !isUncertain) {
                                onTypeChanged(CashMovementType.CASH_OUT)
                            }
                            .padding(top = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = null,
                                tint = if (!isCashIn) FieldErrorColor else Muted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Kas keluar",
                                style = ownerTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = if (!isCashIn) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (!isCashIn) FieldErrorColor else Muted
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (!isCashIn) FieldErrorColor else Color.Transparent)
                        )
                    }

                    // Tab Kas Masuk
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !isUncertain) {
                                onTypeChanged(CashMovementType.CASH_IN)
                            }
                            .padding(top = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = null,
                                tint = if (isCashIn) Brand else Muted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Kas masuk",
                                style = ownerTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = if (isCashIn) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isCashIn) Brand else Muted
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (isCashIn) Brand else Color.Transparent)
                        )
                    }
                }
            }

            // 2. Kategori Cepat
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pilih kategori",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )

                val chunkCount = if (isCashIn) 2 else 3
                currentCategories.chunked(chunkCount).forEach { rowCategories ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowCategories.forEach { cat ->
                            val isSelected = categoryInput.equals(cat, ignoreCase = true)
                            val (chipBg, chipBorder, chipText) = if (!isCashIn) {
                                if (isSelected) Triple(Rose50, RoseBorder, FieldErrorColor)
                                else Triple(SurfaceWhite, OwnerBorder, Ink)
                            } else {
                                if (isSelected) Triple(BrandTint, Brand.copy(alpha = 0.45f), Brand)
                                else Triple(SurfaceWhite, OwnerBorder, Ink)
                            }

                            Surface(
                                enabled = !isUncertain,
                                onClick = {
                                    onCategoryChanged(cat)
                                    if (descriptionInput.isBlank() || currentCategories.any { descriptionInput.equals(it, ignoreCase = true) }) {
                                        onDescriptionChanged(cat)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = cat,
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = chipText
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Nominal Input (Rp)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nominal (Rp)",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OwnerBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Rp",
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Muted
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = amountInput,
                            onValueChange = onAmountChanged,
                            enabled = !isUncertain,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            textStyle = ownerTextStyle(
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                                tabularNumbers = true
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Quick Chips (+10rb, +20rb, +50rb, +100rb)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        10_000L to "+10rb",
                        20_000L to "+20rb",
                        50_000L to "+50rb",
                        100_000L to "+100rb"
                    ).forEach { (addVal, label) ->
                        Surface(
                            enabled = !isUncertain,
                            onClick = {
                                onAmountChanged(applyPettyCashQuickChip(amountInput, addVal))
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = ChipBg,
                            border = BorderStroke(1.dp, OwnerBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Ink
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 4. Catatan / Alasan (Opsional)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Catatan / alasan (opsional)",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OwnerBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        if (descriptionInput.isEmpty()) {
                            Text(
                                text = "Alasan atau rincian mutasi kas...",
                                style = ownerTextStyle(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Muted
                                )
                            )
                        }
                        BasicTextField(
                            value = descriptionInput,
                            onValueChange = onDescriptionChanged,
                            enabled = !isUncertain,
                            minLines = 2,
                            maxLines = 4,
                            textStyle = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal,
                                color = Ink
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Error Message (jika ada)
            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Rose50,
                    border = BorderStroke(1.dp, RoseBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = FieldErrorColor
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
