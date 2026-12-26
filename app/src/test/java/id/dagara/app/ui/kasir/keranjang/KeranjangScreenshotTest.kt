package id.dagara.app.ui.kasir.keranjang

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CartItemNotice
import id.dagara.app.ui.checkout.CartProduct
import id.dagara.app.ui.checkout.CashierPaymentScreen
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.DiscountSheet
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.recalculateCheckoutState
import id.dagara.app.ui.kasir.pelanggan.PilihPelangganSheet
import id.dagara.app.ui.kasir.pelanggan.TambahPelangganSheet
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val HP = "w390dp-h844dp-xhdpi"
private const val HP_GELAP = "w390dp-h844dp-night-xhdpi"
private const val TEGAK = "w800dp-h1280dp-mdpi"
private const val MENDATAR = "w1280dp-h800dp-mdpi"
private const val MENDATAR_GELAP = "w1280dp-h800dp-night-mdpi"

/** Tangkapan layar Keranjang dan pop up-nya untuk dibandingkan dengan desain; hasilnya di `app/build/roborazzi`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = HP)
class KeranjangScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun pelanggan(id: String, nama: String, kontraktor: Boolean = false, belumTerkirim: Boolean = false, telepon: String? = "0812-5505-1005") =
        Customer(id, nama, telepon, null, kontraktor, BigDecimal.ZERO, 0, true, "", "", isUnsent = belumTerkirim)

    private val cipta = pelanggan("2", "CV Cipta Griya Sejahtera", kontraktor = true)
    private val palet = CartItem(
        "1", "Semen Tiga Roda 50kg", BigDecimal("2560000"), BigDecimal("2"), unitName = "Palet", cartItemId = "1", baseUnitPrice = BigDecimal("64000"),
        baseUnitName = "Sak", secondaryUnitName = "Palet", secondaryUnitFactor = BigDecimal("40"), isSecondaryUnit = true,
    )
    private val barang = listOf(
        palet,
        CartItem("2", "Baja Ringan Kanal C75 0.75mm 6m", BigDecimal("105000"), BigDecimal("12"), unitName = "Batang", cartItemId = "2")
            .copy(discountRequest = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("15")), hasManualDiscountOverride = true, note = "potong 3 meter"),
        CartItem("3", "Kabel NYM 2x1.5", BigDecimal("9500"), BigDecimal("2.5"), unitName = "Meter", cartItemId = "3")
            .copy(notice = CartItemNotice(previousUnitPrice = BigDecimal("9000"))),
    )
    private val isi = CheckoutUiState(
        hasActiveCashSession = true, cashierDiscountLimitPct = BigDecimal("5"), selectedCustomer = cipta,
        taxEnabled = true, taxRate = BigDecimal("11"),
    ).recalculateCheckoutState(barang, CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("50000")))
    private val kurang = isi.copy(cartProducts = mapOf("1" to CartProduct(Product("1", "Semen", BigDecimal("64000"), stockQty = BigDecimal("79")), true)))

    private fun tangkap(nama: String, ketuk: String? = null, isiLayar: @Composable () -> Unit) {
        rule.setContent { DagaraTheme { isiLayar() } }
        rule.waitForIdle()
        if (ketuk != null) rule.onNodeWithTag(ketuk).performClick()
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            "build/roborazzi/keranjang_$nama.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private fun layar(nama: String, state: CheckoutUiState = isi, ketuk: String? = null) =
        tangkap(nama, ketuk) { KeranjangScreen(state, KeranjangActions(), onBack = {}, onScan = {}) }

    @Test fun hp() = layar("hp")
    @Test @Config(qualifiers = HP_GELAP) fun hpGelap() = layar("hp_gelap")
    @Test fun hpKurang() = layar("hp_kurang", kurang)
    @Test @Config(qualifiers = HP_GELAP) fun hpKurangGelap() = layar("hp_kurang_gelap", kurang)
    @Test fun hpBelumPasti() = layar("hp_belum_pasti", isi.copy(activeOrderId = "o", uncertainOrderIds = setOf("o")))
    @Test fun hpKosong() = layar("hp_kosong", CheckoutUiState(hasActiveCashSession = true, heldCarts = parkir))
    @Test fun hpMenu() = layar("hp_menu", ketuk = "keranjang-menu")
    @Test @Config(qualifiers = "w390dp-h844dp-xhdpi", fontScale = 1.3f) fun hpHurufBesar() = layar("hp_huruf_besar", kurang)

    private fun diskon(nama: String, target: DiscountTarget, awal: CheckoutDiscount?, state: CheckoutUiState = isi) =
        tangkap(nama) { DiskonSheet(DiscountSheet(target, awal), state, onSave = { _, _ -> }, onDismiss = {}) }

    private val lima = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("15"))

    @Test fun diskonBarang() = diskon("diskon_barang", DiscountTarget.Item("2"), lima)
    @Test @Config(qualifiers = HP_GELAP) fun diskonBarangGelap() = diskon("diskon_barang_gelap", DiscountTarget.Item("2"), lima)
    @Test fun diskonNota() = diskon("diskon_nota", DiscountTarget.Nota, isi.transactionDiscount)
    @Test fun diskonOffline() = diskon("diskon_offline", DiscountTarget.Item("2"), lima, isi.copy(isOfflineMode = true))
    @Test @Config(qualifiers = MENDATAR) fun diskonTablet() = diskon("diskon_mendatar", DiscountTarget.Item("2"), lima)

    private fun tahan(nama: String) = tangkap(nama) { TahanTransaksiSheet(isi, onHold = {}, onDismiss = {}) }
    @Test fun tahanHp() = tahan("tahan")
    @Test @Config(qualifiers = HP_GELAP) fun tahanGelap() = tahan("tahan_gelap")

    private val jam = Instant.parse("2026-12-26T03:30:00Z")
    private val parkir = listOf(
        HeldCart("a", "Pak Bambang", cipta, barang, null, subtotal = BigDecimal("6000000"), finalTotal = BigDecimal("6000000"), createdAt = jam.toEpochMilli() - 600_000),
        HeldCart("b", "Bu Ratna", null, barang.take(1), null, subtotal = BigDecimal("5120000"), finalTotal = BigDecimal("5120000"), createdAt = jam.toEpochMilli() - 90_000_000),
        HeldCart("c", "Proyek Ruko", null, barang.take(1), null, subtotal = BigDecimal("5120000"), finalTotal = BigDecimal("5120000"), createdAt = jam.toEpochMilli() - 60_000, quotationId = "q"),
    )

    private fun diparkir(nama: String, daftar: List<HeldCart> = parkir) =
        tangkap(nama) { TransaksiDiparkirSheet(daftar, setOf("b"), null, {}, {}, {}, {}, now = jam, zone = ZoneId.of("Asia/Jakarta")) }

    @Test fun diparkirHp() = diparkir("diparkir")
    @Test @Config(qualifiers = HP_GELAP) fun diparkirGelap() = diparkir("diparkir_gelap")

    private val pelanggan = listOf(pelanggan("1", "Bu Ratna", belumTerkirim = true), cipta, pelanggan("3", "Toko Sinar Jaya", telepon = null))

    private fun pilih(nama: String) =
        tangkap(nama) { PilihPelangganSheet(pelanggan, "2", "", isLoading = false, error = null, {}, {}, {}, {}, {}) }

    @Test fun pilihPelanggan() = pilih("pilih_pelanggan")
    @Test @Config(qualifiers = HP_GELAP) fun pilihPelangganGelap() = pilih("pilih_pelanggan_gelap")
    @Test @Config(qualifiers = TEGAK) fun pilihPelangganTablet() = pilih("pilih_pelanggan_tegak")

    private fun tambah(nama: String) = tangkap(nama) { TambahPelangganSheet("Bu Ratna", isSaving = false, error = null, { _, _, _ -> }, {}) }
    @Test fun tambahPelanggan() = tambah("tambah_pelanggan")
    @Test @Config(qualifiers = HP_GELAP) fun tambahPelangganGelap() = tambah("tambah_pelanggan_gelap")

    @Test fun penawaran() = tangkap("penawaran") { SimpanPenawaranSheet(isi, {}, {}, {}, {}, {}) }

    private fun bayar(nama: String) = tangkap(nama) {
        CashierPaymentScreen(
            name = "Andi", role = "KASIR", state = isi, onOpenCustomerPicker = {}, onOpenNotaDiscount = {}, onSelectPayment = {},
            onAmountPaidChanged = {}, onCheckout = {}, onBackToCart = {},
        )
    }
    @Test @Config(qualifiers = MENDATAR) fun bayarMendatar() = bayar("bayar_mendatar")
    @Test @Config(qualifiers = MENDATAR_GELAP) fun bayarMendatarGelap() = bayar("bayar_mendatar_gelap")
    @Test @Config(qualifiers = TEGAK) fun bayarTegak() = bayar("bayar_tegak")
}
