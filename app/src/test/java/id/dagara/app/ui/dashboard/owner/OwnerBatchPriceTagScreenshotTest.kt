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
class OwnerBatchPriceTagScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUpCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testLoader = ImageLoader.Builder(context)
            .dispatcher(Dispatchers.Main.immediate)
            .components {
                add(SampleThumbFetcherFactory(context))
            }
            .build()
        Coil.setImageLoader(testLoader)
    }

    @After
    fun tearDownCoil() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Coil.setImageLoader { CoilImageLoaderFactory.create(context) }
    }

    private fun sampleProducts() = sampleReferenceOwnerProducts().map { item ->
        when (item.productId) {
            "p1", "p2", "p3", "p5" -> item.copy(photoUrl = "sample://${item.productId}")
            else -> item
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureOwnerBatchPriceTagPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerBatchPriceTagModal(
                    products = sampleProducts(),
                    initialSelectedIds = setOf("p1", "p2"),
                    onDismissRequest = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_label_massal_phone.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureOwnerBatchPriceTagTablet() {
        composeRule.setContent {
            TbterminalappTheme {
                OwnerBatchPriceTagModal(
                    products = sampleProducts(),
                    initialSelectedIds = setOf("p1", "p3"),
                    onDismissRequest = {}
                )
            }
        }
        val output = File("build/roborazzi/owner_label_massal_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    private inner class SampleThumbFetcherFactory(
        private val context: Context
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "sample") return null
            val key = data.host.orEmpty()
            return Fetcher {
                DrawableResult(
                    drawable = BitmapDrawable(context.resources, drawThumbBitmap(key)),
                    isSampled = false,
                    dataSource = DataSource.MEMORY_CACHE
                )
            }
        }
    }

    private fun drawThumbBitmap(key: String): Bitmap {
        val size = 80
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (key) {
            "p1" -> {
                bgPaint.color = android.graphics.Color.parseColor("#EAE3D2")
                accentPaint.color = android.graphics.Color.parseColor("#1D6F52")
                detailPaint.color = android.graphics.Color.parseColor("#C8B89A")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(14f, 12f, 66f, 68f), 8f, 8f, detailPaint)
                canvas.drawRect(18f, 30f, 62f, 45f, accentPaint)
            }
            "p2" -> {
                bgPaint.color = android.graphics.Color.parseColor("#ECEFF1")
                accentPaint.color = android.graphics.Color.parseColor("#455A64")
                detailPaint.color = android.graphics.Color.parseColor("#78909C")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(16f, 18f, 26f, 64f), 3f, 3f, accentPaint)
                canvas.drawRoundRect(RectF(35f, 14f, 45f, 64f), 3f, 3f, detailPaint)
                canvas.drawRoundRect(RectF(54f, 18f, 64f, 64f), 3f, 3f, accentPaint)
            }
            "p3" -> {
                bgPaint.color = android.graphics.Color.parseColor("#E3F2FD")
                accentPaint.color = android.graphics.Color.parseColor("#1565C0")
                detailPaint.color = android.graphics.Color.parseColor("#FFCA28")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRoundRect(RectF(18f, 20f, 62f, 65f), 6f, 6f, accentPaint)
                canvas.drawRect(18f, 20f, 62f, 28f, detailPaint)
            }
            else -> {
                bgPaint.color = android.graphics.Color.parseColor("#F5F5F4")
                accentPaint.color = android.graphics.Color.parseColor("#D6D3D1")
                detailPaint.color = android.graphics.Color.parseColor("#FFFFFF")
                canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
                canvas.drawRect(12f, 12f, 37f, 37f, detailPaint)
                canvas.drawRect(43f, 12f, 68f, 37f, accentPaint)
                canvas.drawRect(12f, 43f, 37f, 68f, accentPaint)
                canvas.drawRect(43f, 43f, 68f, 68f, detailPaint)
            }
        }
        return bitmap
    }
}
