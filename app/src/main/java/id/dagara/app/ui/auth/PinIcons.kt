package id.dagara.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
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

@Composable
internal fun PinCircleCheckIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val checkPath = remember { PathParser().parsePathString("M8.25 12.25L10.75 14.75L15.75 9.75").toPath() }
    Canvas(modifier = modifier.size(LoginDimens.ikonPesan)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawCircle(
                color = color,
                radius = 9.25f,
                center = Offset(12f, 12f),
                style = stroke,
            )
            drawPath(path = checkPath, color = color, style = stroke)
        }
    }
}

@Composable
internal fun PinDeleteIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val bodyPath = remember {
        PathParser().parsePathString("M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7z").toPath()
    }
    val cross1Path = remember { PathParser().parsePathString("M12.5 9.5l5 5").toPath() }
    val cross2Path = remember { PathParser().parsePathString("M17.5 9.5l-5 5").toPath() }

    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = bodyPath, color = color, style = stroke)
            drawPath(path = cross1Path, color = color, style = stroke)
            drawPath(path = cross2Path, color = color, style = stroke)
        }
    }
}
