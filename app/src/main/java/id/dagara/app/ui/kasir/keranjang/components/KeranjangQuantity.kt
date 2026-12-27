package id.dagara.app.ui.kasir.keranjang.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.TypedQuantity
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.checkout.typeQuantity
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.KeranjangRow
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal

/**
 * Alat pemindai mengetik seperti keyboard. Bila kasir memindai saat kolom jumlah sedang diisi, angka barcode terlanjur masuk;
 * [undo] mengembalikan kolom itu ke isi sebelum pindaian.
 */
internal class QuantityTypingGuard {
    private var activeUndo: ((keystrokes: Int) -> Unit)? = null

    fun begin(undo: (keystrokes: Int) -> Unit) {
        activeUndo = undo
    }

    fun end(undo: (keystrokes: Int) -> Unit) {
        if (activeUndo === undo) activeUndo = null
    }

    /** `false` bila tidak ada kolom jumlah yang sedang diisi. */
    fun undo(code: String): Boolean {
        val undo = activeUndo ?: return false
        undo(code.length)
        return true
    }
}

/** Keterangan di bawah kolom jumlah; [isMeaning] = arti angkanya, bukan kesalahan. */
internal data class QuantityNote(val text: String, val isMeaning: Boolean)

private fun TypedQuantity.note(): QuantityNote? =
    message?.let { QuantityNote(it, isMeaning = false) } ?: meaning?.let { QuantityNote(it, isMeaning = true) }

/** Tombol kurang, kolom jumlah yang bisa diketik, dan tombol tambah. Di jumlah 1 ke bawah, tombol kurang menghapus barang. */
@Composable
internal fun KeranjangStepper(
    row: KeranjangRow,
    enabled: Boolean,
    guard: QuantityTypingGuard,
    onStep: (Int) -> Unit,
    onType: (BigDecimal) -> Unit,
    onTyped: () -> Unit,
    onMessage: (QuantityNote?) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    // Jumlah yang sedang diketik diselesaikan dulu, baru ditambah atau dikurangi.
    fun step(by: Int) {
        focusManager.clearFocus()
        onStep(by)
    }
    val removes = row.quantity <= BigDecimal.ONE
    Row(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(colors.hover),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(
            icon = if (removes) OwnerIcons.Trash else OwnerIcons.Minus,
            description = if (removes) "Hapus ${row.name}" else "Kurangi ${row.name}",
            enabled = enabled,
            testTag = "keranjang-kurang-${row.cartItemId}",
            colors = colors,
            onClick = { step(-1) },
        )
        QuantityField(row, enabled, guard, onType, onTyped, onMessage, colors)
        StepButton(
            icon = OwnerIcons.Plus,
            description = "Tambah ${row.name}",
            enabled = enabled,
            testTag = "keranjang-tambah-${row.cartItemId}",
            colors = colors,
            onClick = { step(1) },
        )
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, testTag: String, colors: DagaraColorTokens, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) colors.teks else colors.teksContoh, modifier = Modifier.size(20.dp))
    }
}

/**
 * Selama diisi, kolom ini memegang tulisannya sendiri: "2," belum jumlah, dan kolom kosong tidak menghapus barang. Begitu
 * selesai, tulisannya kembali mengikuti keranjang.
 */
@Composable
private fun QuantityField(
    row: KeranjangRow,
    enabled: Boolean,
    guard: QuantityTypingGuard,
    onType: (BigDecimal) -> Unit,
    onTyped: () -> Unit,
    onMessage: (QuantityNote?) -> Unit,
    colors: DagaraColorTokens,
) {
    val focusManager = LocalFocusManager.current
    var field by remember(row.cartItemId) { mutableStateOf(TextFieldValue(row.quantity.toQuantityText())) }
    var isFocused by remember { mutableStateOf(false) }
    val history = remember(row.cartItemId) { mutableListOf<Pair<String, BigDecimal>>() }
    val currentRow by rememberUpdatedState(row)
    val currentOnType by rememberUpdatedState(onType)
    val currentOnTyped by rememberUpdatedState(onTyped)
    val currentOnMessage by rememberUpdatedState(onMessage)

    fun read(text: String) = typeQuantity(field.text, text, currentRow.unitFactor, currentRow.baseUnitName)

    val undo: (Int) -> Unit = remember(row.cartItemId) {
        { keystrokes ->
            // Jumlah di keranjang ikut dikembalikan: kolom yang sedang kosong tidak punya jumlah untuk dibaca ulang.
            val (before, quantity) = history.getOrNull((history.size - keystrokes).coerceAtLeast(0))
                ?: (currentRow.quantity.toQuantityText() to currentRow.quantity)
            history.clear()
            field = TextFieldValue(before, TextRange(before.length))
            currentOnType(quantity)
            currentOnMessage(null)
        }
    }

    // Ketikan pertama mengganti angka lama.
    LaunchedEffect(isFocused) { if (isFocused) field = field.copy(selection = TextRange(0, field.text.length)) }
    LaunchedEffect(row.quantity, isFocused) { if (!isFocused) field = TextFieldValue(row.quantity.toQuantityText()) }
    DisposableEffect(guard, undo) { onDispose { guard.end(undo) } }

    BasicTextField(
        value = field,
        onValueChange = { typed ->
            if (typed.text == field.text) {
                field = typed
                return@BasicTextField
            }
            history += field.text to currentRow.quantity
            val read = read(typed.text)
            val isRefused = read.text == field.text
            field = if (isRefused) field else TextFieldValue(read.text, TextRange(typed.selection.end.coerceAtMost(read.text.length)))
            currentOnMessage(read.note())
            if (!isRefused) read.quantity?.let(currentOnType)
        },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        cursorBrush = SolidColor(colors.fokus),
        textStyle = berandaTextStyle(
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) colors.teks else colors.teksKedua,
            tabularNumbers = true,
        ).copy(textAlign = TextAlign.Center),
        modifier = Modifier
            .widthIn(min = 44.dp, max = 104.dp)
            .width(IntrinsicSize.Max)
            .onFocusChanged {
                if (it.isFocused == isFocused) return@onFocusChanged
                isFocused = it.isFocused
                history.clear()
                if (it.isFocused) {
                    guard.begin(undo)
                } else {
                    guard.end(undo)
                    currentOnMessage(null)
                    currentOnTyped()
                }
            }
            .semantics { contentDescription = "Jumlah ${row.name}" }
            .testTag("keranjang-jumlah-${row.cartItemId}"),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(vertical = 4.dp)
                    .then(
                        if (isFocused) {
                            Modifier.background(colors.permukaan, RoundedCornerShape(8.dp)).border(2.dp, colors.fokus, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { inner() }
        },
    )
}
