package id.dagara.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

@Composable
internal fun PinBackArrowIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shaft = remember { PathParser().parsePathString("M19 12H5").toPath() }
    val head = remember { PathParser().parsePathString("M12 19L5 12L12 5").toPath() }
    Canvas(modifier = modifier.size(24.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = shaft, color = color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path = head, color = color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun PinChevronDownIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val chevron = remember { PathParser().parsePathString("M6 9L12 15L18 9").toPath() }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = chevron, color = color, style = stroke)
        }
    }
}

@Composable
internal fun PinSwitchAccountIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val outline = remember {
        PathParser().parsePathString("M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4").toPath()
    }
    val arrow = remember { PathParser().parsePathString("M16 17l5-5-5-5").toPath() }
    val line = remember { PathParser().parsePathString("M21 12H9").toPath() }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = outline, color = color, style = stroke)
            drawPath(path = arrow, color = color, style = stroke)
            drawPath(path = line, color = color, style = stroke)
        }
    }
}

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

@Composable
internal fun PinLockIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shacklePath = remember {
        PathParser().parsePathString("M7 11V7a5 5 0 0 1 10 0v4").toPath()
    }
    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawRoundRect(
                color = color,
                topLeft = Offset(5f, 11f),
                size = Size(14f, 10f),
                cornerRadius = CornerRadius(2f, 2f),
                style = stroke,
            )
            drawPath(path = shacklePath, color = color, style = stroke)
            drawCircle(color = color, radius = 1.2f, center = Offset(12f, 16f))
        }
    }
}
