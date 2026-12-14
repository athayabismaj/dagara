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
import id.dagara.app.ui.products.ProductDetailUiState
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
class OwnerDetailProdukScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUpCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testLoader = ImageLoader.Builder(context)
            .dispatcher(Dispatchers.Main.immediate)
            .components {
                add(SampleDetailPhotoFetcherFactory(context))
            }
            .build()
        Coil.setImageLoader(testLoader)
    }

    @After
    fun tearDownCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Coil.setImageLoader { CoilImageLoaderFactory.create(context) }
    }

    private fun sampleWithPhoto() = sampleReferenceOwnerProductDetail().let { detail ->
        detail.copy(product = detail.product.copy(photoUrl = "sample://besi"))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerDetailProdukPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukScreen(
                    uiState = ProductDetailUiState(detail = sampleWithPhoto(), isLoading = false),
                    onBack = {},
                    onRetry = {},
                    onEditClick = {},
                    onPrintTagClick = {},
                    onPhotoClick = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_detail_produk_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerDetailProdukTablet() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukScreen(
                    uiState = ProductDetailUiState(detail = sampleWithPhoto(), isLoading = false),
                    onBack = {},
                    onRetry = {},
                    onEditClick = {},
                    onPrintTagClick = {},
                    onPhotoClick = {},
                    onNavSelect = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_detail_produk_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    private inner class SampleDetailPhotoFetcherFactory(
        private val context: Context
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "sample") return null
            return Fetcher {
                DrawableResult(
                    drawable = BitmapDrawable(context.resources, drawSteelBitmap()),
                    isSampled = false,
                    dataSource = DataSource.MEMORY_CACHE
                )
            }
        }
    }

    private fun drawSteelBitmap(): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#ECEFF1") }
        val bar1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#455A64") }
        val bar2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#78909C") }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        canvas.drawRoundRect(RectF(26f, 24f, 44f, 104f), 6f, 6f, bar1)
        canvas.drawRoundRect(RectF(55f, 18f, 73f, 104f), 6f, 6f, bar2)
        canvas.drawRoundRect(RectF(84f, 24f, 102f, 104f), 6f, 6f, bar1)
        return bitmap
    }
}
