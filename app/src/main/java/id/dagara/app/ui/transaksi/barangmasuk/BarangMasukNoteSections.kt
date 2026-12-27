package id.dagara.app.ui.transaksi.barangmasuk

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.produk.harga.moneyStyle
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormCard
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukPickerField
import id.dagara.app.ui.produk.shared.ProdukSectionHeader
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.produk.shared.ProdukTextLink
import java.time.temporal.ChronoUnit

private val textStyle = ProdukFieldStyle(keyboardType = KeyboardType.Text)

/** Supplier, outlet tujuan, nomor nota, dan tanggal diterima. */
@Composable
internal fun NoteSection(content: BarangMasukContent) = with(content) {
    var picksOutlet by rememberSaveable { mutableStateOf(false) }
    var picksDate by rememberSaveable { mutableStateOf(false) }
    val check = state.check
    Column {
        ProdukSectionHeader(title = "Nota", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            ProdukPickerField(
                label = "Supplier",
                value = form.supplier?.name,
                placeholder = "Pilih supplier",
                onClick = { actions.picker.onOpen(PurchasePicker.SUPPLIER) },
                colors = colors,
                testTag = "barang-masuk-supplier",
                enabled = enabled,
                error = check.supplier.shown,
                linkLabel = "Tambah baru".takeIf { actions.picker.onAddSupplier != null },
                onLinkClick = { actions.picker.onAddSupplier?.invoke() },
            )
            if (state.showsOutlet) {
                ProdukPickerField(
                    label = "Outlet",
                    value = state.outlets.firstOrNull { it.id == form.outletId }?.name,
                    placeholder = "Pilih outlet tujuan",
                    onClick = { picksOutlet = true },
                    colors = colors,
                    testTag = "barang-masuk-outlet",
                    enabled = enabled,
                    error = check.outlet.shown,
                )
            } else if (state.isOutletFailed) {
                Column {
                    ProdukFieldNote(
                        "Daftar outlet gagal dimuat. Barangnya masuk ke outlet akun ini.",
                        colors.teksKedua,
                        Modifier.padding(bottom = 4.dp).testTag("barang-masuk-outlet-gagal"),
                    )
                    ProdukTextLink("Muat lagi", enabled, colors, "barang-masuk-outlet-muat-lagi", actions.onRetryOutlets)
                }
            }
            ProdukFormField(
                label = "Nomor nota supplier (opsional)",
                value = form.invoiceNo,
                onValueChange = { typed -> edit { it.copy(invoiceNo = typed.take(MAX_INVOICE_LENGTH)) } },
                colors = colors,
                testTag = "barang-masuk-nomor",
                style = textStyle.copy(placeholder = "Contoh: INV-1203"),
                enabled = enabled,
                inputModifier = Modifier.catchEnter(onEnter),
                onScanned = onEnter,
            )
            ProdukPickerField(
                label = "Tanggal diterima",
                value = form.receivedOn?.let { if (it == state.today) "Hari ini, ${formatDateWithYear(it)}" else formatDateWithYear(it) },
                placeholder = "Pilih tanggal",
                onClick = { picksDate = true },
                colors = colors,
                testTag = "barang-masuk-tanggal",
                enabled = enabled,
                error = check.date.shown,
            )
        }
    }
    if (picksDate && enabled) {
        DatePickModal(
            initialDate = form.receivedOn ?: state.today,
            maxDate = state.today,
            onDismiss = { picksDate = false },
            onConfirm = { date ->
                picksDate = false
                edit { it.copy(date = date.toString()) }
            },
        )
    }
    if (picksOutlet && enabled) {
        OutletPickerSheet(state.outlets, form.outletId, isTablet, colors, onDismiss = { picksOutlet = false }) { id ->
            picksOutlet = false
            edit { it.copy(outletId = id) }
        }
    }
}

@Composable
internal fun PaymentSection(content: BarangMasukContent) = with(content) {
    val payment = form.payment()
    val isTempo = form.method == PayMethod.TEMPO
    val note = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua)
    Column {
        ProdukSectionHeader(title = "Pembayaran", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            MethodChoice(content, "Metode", PayMethod.entries, form.method, "barang-masuk-metode") { method ->
                edit { it.copy(method = method) }
            }
            if (isTempo) DownPaymentFields(content, payment) else PaidField(content, payment)
            val paidWith = if (isTempo) form.downPaymentMethod.takeIf { payment.paid > 0L } else form.method
            if (paidWith == PayMethod.CASH) {
                Text(
                    "Kas laci tidak berkurang otomatis. Catat Pengeluaran kas bila uangnya diambil dari laci.",
                    style = note,
                    modifier = Modifier.testTag("barang-masuk-kas-laci"),
                )
            }
            if (isTempo || payment.remaining > 0L) DueField(content)
            if (payment.remaining > 0L) {
                Text(
                    text = "Sisa ${formatRupiahFull(payment.remaining)} jadi hutang ke ${form.supplier?.name ?: "supplier"}.",
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                    modifier = Modifier.testTag("barang-masuk-sisa"),
                )
            }
            ProdukFormField(
                label = "Catatan (opsional)",
                value = form.notes,
                onValueChange = { typed -> edit { it.copy(notes = typed.take(MAX_NOTES_LENGTH)) } },
                colors = colors,
                testTag = "barang-masuk-catatan",
                style = textStyle.copy(placeholder = "Contoh: restok gudang utama", singleLine = false),
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun MethodChoice(
    content: BarangMasukContent,
    label: String,
    options: List<PayMethod>,
    selected: PayMethod?,
    testTag: String,
    onSelect: (PayMethod) -> Unit,
) = with(content) {
    Column {
        Text(
            text = label,
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ProdukSegmented<PayMethod?>(
            options = options.map { it to it.label },
            selected = selected,
            enabled = enabled,
            colors = colors,
            testTag = testTag,
            onSelect = { if (it != null) onSelect(it) },
        )
    }
}

@Composable
private fun PaidField(content: BarangMasukContent, payment: PaymentSummary) = with(content) {
    ProdukFormField(
        label = "Jumlah dibayar",
        value = form.paid ?: payment.total.takeIf { it > 0L }?.toString().orEmpty(),
        onValueChange = { typed -> edit { it.copy(paid = typed) } },
        colors = colors,
        testTag = "barang-masuk-dibayar",
        style = moneyStyle.copy(placeholder = "0"),
        enabled = enabled,
        error = state.check.paid.shown,
        inputModifier = Modifier.catchEnter(onEnter),
        onScanned = onEnter,
        linkLabel = "Bayar penuh".takeIf { form.paid != null },
        onLinkClick = { edit { it.copy(paid = null) } },
    )
}

@Composable
private fun DownPaymentFields(content: BarangMasukContent, payment: PaymentSummary) = with(content) {
    ProdukFormField(
        label = "Uang muka (DP), opsional",
        value = form.downPayment,
        onValueChange = { typed -> edit { it.copy(downPayment = typed) } },
        colors = colors,
        testTag = "barang-masuk-dp",
        style = moneyStyle.copy(placeholder = "0"),
        enabled = enabled,
        error = state.check.paid.shown,
        inputModifier = Modifier.catchEnter(onEnter),
        onScanned = onEnter,
    )
    if (payment.paid > 0L) {
        MethodChoice(
            content = content,
            label = "DP dibayar lewat",
            options = PayMethod.entries - PayMethod.TEMPO,
            selected = form.downPaymentMethod,
            testTag = "barang-masuk-dp-lewat",
            onSelect = { method -> edit { it.copy(downPaymentMethod = method) } },
        )
    }
}

@Composable
private fun DueField(content: BarangMasukContent) = with(content) {
    var picksDue by rememberSaveable { mutableStateOf(false) }
    val received = form.receivedOn
    val due = form.dueOn
    ProdukPickerField(
        label = "Jatuh tempo",
        value = due?.let(::formatDateWithYear),
        placeholder = "Pilih tanggal",
        onClick = { picksDue = true },
        colors = colors,
        testTag = "barang-masuk-jatuh-tempo",
        enabled = enabled,
        error = state.check.due.shown,
        helper = {
            if (form.isDuePassed(state.today)) {
                ProdukFieldNote(
                    "Jatuh tempo ini sudah lewat. Hutangnya langsung tercatat lewat jatuh tempo.",
                    colors.teksPeringatan,
                    Modifier.testTag("barang-masuk-tempo-lewat"),
                    FontWeight.Medium,
                )
            } else if (received != null && due != null) {
                val days = ChronoUnit.DAYS.between(received, due)
                ProdukFieldNote(if (days == 0L) "Di hari barang diterima" else "$days hari dari tanggal diterima", colors.teksKedua)
            }
        },
    )
    if (picksDue && enabled && received != null) {
        DatePickModal(
            initialDate = due ?: received,
            maxDate = received.plusDays(MAX_DUE_DAYS),
            onDismiss = { picksDue = false },
            onConfirm = { date ->
                picksDue = false
                edit { it.copy(dueDate = date.toString()) }
            },
        )
    }
}
