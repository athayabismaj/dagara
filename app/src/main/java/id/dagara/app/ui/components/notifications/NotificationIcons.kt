package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
private fun NotificationLucideIcon(
    paths: List<String>,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    circleCenterRadius: Pair<Offset, Float>? = null,
) {
    val parsedPaths = remember(paths) {
        paths.map { PathParser().parsePathString(it).toPath() }
    }
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.then(semanticsModifier)) {
        val scale = size.width / 24f
        val stroke = Stroke(
            width = 2f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            circleCenterRadius?.let { (center, radius) ->
                drawCircle(
                    color = tint,
                    radius = radius,
                    center = center,
                    style = stroke,
                )
            }
            parsedPaths.forEach { path ->
                drawPath(path = path, color = tint, style = stroke)
            }
        }
    }
}

@Composable
fun NotificationCheckCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf("M9 12l2 2 4-4"),
        circleCenterRadius = Offset(12f, 12f) to 10f,
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationCloudOffIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf(
            "M2 2l20 20",
            "M5.782 5.782A7 7 0 0 0 9 19h8.5a4.5 4.5 0 0 0 1.307-.193",
            "M21.532 16.5A4.5 4.5 0 0 0 17.5 10h-1.79A7.008 7.008 0 0 0 10 5.07",
        ),
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationAlertCircleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf(
            "M12 8v4",
            "M12 16h.01",
        ),
        circleCenterRadius = Offset(12f, 12f) to 10f,
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationRefreshCwIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf(
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        ),
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationInfoIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf(
            "M12 16v-4",
            "M12 8h.01",
        ),
        circleCenterRadius = Offset(12f, 12f) to 10f,
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationChevronRightIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    NotificationLucideIcon(
        paths = listOf("M9 18l6-6-6-6"),
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

@Composable
fun NotificationCloseIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = "Tutup",
) {
    NotificationLucideIcon(
        paths = listOf(
            "M18 6L6 18",
            "M6 6l12 12",
        ),
        tint = tint,
        contentDescription = contentDescription,
        modifier = modifier,
    )
}
