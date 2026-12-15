package id.dagara.app.ui.theme

import android.app.Application
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.R
import java.io.File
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
class SplashScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun SplashPreviewSurface() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorResource(id = R.color.splash_background)),
        ) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        setImageResource(R.drawable.splash_icon)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                modifier = Modifier
                    .size(288.dp)
                    .align(Alignment.Center),
            )
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        setImageResource(R.drawable.splash_branding)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 64.dp)
                    .size(width = 200.dp, height = 80.dp),
            )
        }
    }

    private fun captureSplash(name: String) {
        composeRule.setContent {
            SplashPreviewSurface()
        }
        composeRule.waitForIdle()
        val output = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-notnight-mdpi")
    fun captureSplashHpTerang() = captureSplash("splash_hp_terang")

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-mdpi")
    fun captureSplashHpGelap() = captureSplash("splash_hp_gelap")

    @Test
    @Config(qualifiers = "w820dp-h1180dp-night-mdpi")
    fun captureSplashTabletTegakGelap() = captureSplash("splash_tablet_tegak_gelap")

    @Test
    @Config(qualifiers = "w1180dp-h820dp-notnight-mdpi")
    fun captureSplashTabletMendatarTerang() = captureSplash("splash_tablet_mendatar_terang")
}
