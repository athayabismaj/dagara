package id.dagara.app.ui.dashboard.owner

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.request.Options
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.media.CoilImageLoaderFactory
import id.dagara.app.ui.dashboard.owner.PelangganFooterStatus
import id.dagara.app.ui.products.ALL_PRODUCT_CATEGORIES
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDaftarProdukScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUpCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testLoader = ImageLoader.Builder(context)
            .dispatcher(Dispatchers.Main.immediate)
            .components {
                add(SampleProductPhotoFetcherFactory(context))
            }
            .build()
        Coil.setImageLoader(testLoader)
    }

    @After
    fun tearDownCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Coil.setImageLoader { CoilImageLoaderFactory.create(context) }
    }

    private fun sampleProductsWithThumbnails() = sampleReferenceOwnerProducts().map { item ->
        when (item.productId) {
            "p1", "p2", "p3", "p5" -> item.copy(photoUrl = "sample://${item.productId}")
            else -> item
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h1064dp-mdpi")
    fun captureOwnerDaftarProdukPhone() {
        val sample = sampleProductsWithThumbnails()
        val summary = computeOwnerProductSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            categoryCount = 12
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDaftarProdukDataScreen(
                    summary = summary,
                    products = sample,
                    panelTitle = "Semua produk",
                    sortLabel = "Urut: Nama A\u2013Z",
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddProductClick = {},
                    onImportProductClick = {},
                    onBatchPrintClick = {},
                    onProductClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }
        val output = File("build/roborazzi/owner_daftar_produk_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDaftarProdukTablet() {
        val sample = sampleProductsWithThumbnails()
        val summary = computeOwnerProductSummary(
            displayedProducts = sample,
            totalLoadedSourceCount = sample.size,
            totalProductsFromServer = 128L,
            categoryCount = 12
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDaftarProdukDataScreen(
                    summary = summary,
                    products = sample,
                    panelTitle = "Semua produk",
                    sortLabel = "Urut: Nama A\u2013Z",
                    footerStatus = PelangganFooterStatus.END_OF_LIST,
                    hasMorePages = false,
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onAddProductClick = {},
                    onImportProductClick = {},
                    onBatchPrintClick = {},
                    onProductClick = {},
                    onLoadMore = {},
                    onRetryLoadMore = {},
                    onNavSelect = {},
                    autoFocusSearch = false
                )
            }
        }
        val output = File("build/roborazzi/owner_daftar_produk_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDaftarProdukEmptyPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                val spec = ownerProductEmptySpec(searchQuery = "", isFiltered = false)
                OwnerDaftarProdukScreen(
                    summary = OwnerProductSummaryUiState(),
                    isSearchExpanded = false,
                    searchQuery = "",
                    isFiltered = false,
                    onBack = {},
                    onOpenSearch = {},
                    onCloseSearch = {},
                    onSearchChanged = {},
                    onOpenFilter = {},
                    onNavSelect = {},
                    centerPanelContent = true,
                    autoFocusSearch = false,
                    panelContent = {
                        EmptyState(
                            icon = spec.icon,
                            iconContainerColor = SurfaceWhite,
                            iconTint = Brand,
                            title = spec.title,
                            description = spec.description,
                            showAddButton = true,
                            onAddCustomerClick = {},
                            buttonTestTag = spec.actionTestTag,
                            buttonLabel = spec.actionLabel ?: "Tambah produk"
                        )
                    }
                )
            }
        }
        val output = File("build/roborazzi/owner_daftar_produk_empty_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDaftarProdukFilterPhone() {
        val categories = listOf(
            ALL_PRODUCT_CATEGORIES,
            "Semen & Perekat",
            "Besi & Baja",
            "Cat & Pelapis",
            "Keramik & Granit",
            "Pipa & Sanitasi"
        )
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDaftarProdukFilterModal(
                    availableCategories = categories,
                    selectedCategory = "Semen & Perekat",
                    selectedStatus = ProductStatusFilter.ACTIVE,
                    selectedStock = ProductStockFilter.LOW_STOCK,
                    selectedSort = ProductSortOrder.STOCK_ASC,
                    onDismiss = {},
                    onApplyFilter = { _, _, _, _ -> }
                )
            }
        }
        val output = File("build/roborazzi/owner_daftar_produk_filter_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    private inner class SampleProductPhotoFetcherFactory(
        private val context: Context
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "sample") return null
            val key = data.host.orEmpty()
            return Fetcher {
                DrawableResult(
                    drawable = BitmapDrawable(context.resources, createSampleProductBitmap(key)),
                    isSampled = false,
                    dataSource = DataSource.MEMORY_CACHE
                )
            }
        }
    }

    private fun createSampleProductBitmap(key: String): Bitmap {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (key) {
            "p1" -> {
                // Sak semen hangat
                bgPaint.color = android.graphics.Color.parseColor("#EAE3D2")
                accentPaint.color = android.graphics.Color.parseColor("#1D6F52")
                detailPaint.color = android.graphics.Color.parseColor("#C8B89A")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(18f, 14f, 78f, 82f), 10f, 10f, detailPaint)
                canvas.drawRect(22f, 36f, 74f, 54f, accentPaint)
            }
            "p2" -> {
                // Besi beton metalik
                bgPaint.color = android.graphics.Color.parseColor("#ECEFF1")
                accentPaint.color = android.graphics.Color.parseColor("#455A64")
                detailPaint.color = android.graphics.Color.parseColor("#78909C")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(20f, 22f, 32f, 76f), 4f, 4f, accentPaint)
                canvas.drawRoundRect(RectF(42f, 18f, 54f, 76f), 4f, 4f, detailPaint)
                canvas.drawRoundRect(RectF(64f, 22f, 76f, 76f), 4f, 4f, accentPaint)
            }
            "p3" -> {
                // Kaleng cat tembok biru-hijau
                bgPaint.color = android.graphics.Color.parseColor("#E3F2FD")
                accentPaint.color = android.graphics.Color.parseColor("#1565C0")
                detailPaint.color = android.graphics.Color.parseColor("#FFCA28")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(22f, 24f, 74f, 78f), 8f, 8f, accentPaint)
                canvas.drawRect(22f, 24f, 74f, 34f, detailPaint)
            }
            else -> {
                // Keramik lantai grid
                bgPaint.color = android.graphics.Color.parseColor("#F5F5F4")
                accentPaint.color = android.graphics.Color.parseColor("#D6D3D1")
                detailPaint.color = android.graphics.Color.parseColor("#FFFFFF")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRect(14f, 14f, 44f, 44f, detailPaint)
                canvas.drawRect(52f, 14f, 82f, 44f, accentPaint)
                canvas.drawRect(14f, 52f, 44f, 82f, accentPaint)
                canvas.drawRect(52f, 52f, 82f, 82f, detailPaint)
            }
        }
        return bitmap
    }
}
