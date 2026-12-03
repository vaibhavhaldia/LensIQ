package com.lensiq.app.feature.camera

import android.graphics.RectF
import androidx.camera.view.PreviewView
import androidx.camera.view.TransformExperimental
import androidx.camera.view.transform.CoordinateTransform
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.lensiq.app.feature.scene.DetectionFrame
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@androidx.annotation.OptIn(
    markerClass = [TransformExperimental::class]
)
@Composable
fun DetectionOverlay(
    frame: DetectionFrame?,
    previewView: PreviewView?,
    modifier: Modifier = Modifier
) {
    val source = frame?.sourceTransform

    val target = previewView?.outputTransform

    val transform = if (
        source != null && target != null
    ) {
        CoordinateTransform(source, target)
    } else {
        null
    }

    val textMeasurer = rememberTextMeasurer(
        cacheSize = 64
    )


    Canvas(
        modifier = modifier.clipToBounds()
    ) {
        val detectionFrame = frame ?: return@Canvas
        val mapper = transform ?: return@Canvas

        detectionFrame.objects.forEach { detection ->

            val box = detection.boundingBox

            val rect = RectF(
                box.left,
                box.top,
                box.right,
                box.bottom
            )

            val intersectsImage = rect.intersect(
                0f,
                0f,
                detectionFrame.imageWidth.toFloat(),
                detectionFrame.imageHeight.toFloat()
            )

            if (intersectsImage) {

                mapper.mapRect(rect)
                val isVisible = rect.intersect(
                    0f,
                    0f,
                    size.width,
                    size.height
                )

                if (isVisible &&
                    rect.width() > 0f &&
                    rect.height() > 0f
                ) {
                    val detectionStyle = confidenceStyle(
                        detection.confidence
                    )

                    val topLeft = Offset(
                        rect.left,
                        rect.top
                    )

                    val boxSize = Size(
                        rect.width(),
                        rect.height()
                    )

                    // Dark outline for contrast
                    drawRect(
                        color = Color.Black.copy(alpha = 0.8f),
                        topLeft = topLeft,
                        size = boxSize,
                        style = Stroke(width = (detectionStyle.strokeWidth + 2.dp).toPx())

                    )

                    // Confidence-based outline
                    drawRect(
                        color = detectionStyle.color,
                        topLeft = topLeft,
                        size = boxSize,
                        style = Stroke(
                            width = detectionStyle.strokeWidth.toPx()
                        )
                    )

                    val confidencePercent =
                        (detection.confidence * 100).roundToInt()

                    val label =
                        "${detection.label} $confidencePercent%"

                    drawDetectionLabel(
                        text = label,
                        rect = rect,
                        textMeasurer = textMeasurer
                    )
                }
            }
        }
    }
}

private data class DetectionStyle(
    val color: Color,
    val strokeWidth: Dp
)

private fun confidenceStyle(
    confidence: Float
): DetectionStyle {
    return when {
        confidence >= 0.70f -> DetectionStyle(
            color = Color(0xFF4ADE80),
            strokeWidth = 3.dp
        )

        confidence >= 0.50f -> DetectionStyle(
            color = Color(0xFFFBBF24),
            strokeWidth = 2.dp
        )

        else -> DetectionStyle(
            color = Color(0xFFE5E7EB),
            strokeWidth = 1.dp
        )
    }
}

private fun DrawScope.drawDetectionLabel(
    text: String,
    rect: RectF,
    textMeasurer: TextMeasurer
) {
    val paddingX = 6.dp.toPx()
    val paddingY = 3.dp.toPx()

    val maxTextWidth =
        (size.width - paddingX * 2).toInt()

    if (maxTextWidth <= 0) return

    val textLayout = textMeasurer.measure(
        text = text,
        style = TextStyle(
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(
            maxWidth = maxTextWidth
        )
    )

    val labelWidth =
        textLayout.size.width + paddingX * 2

    val labelHeight =
        textLayout.size.height + paddingY * 2

    if (labelHeight > size.height) return

    val labelX = rect.left.coerceIn(
        0f,
        (size.width - labelWidth).coerceAtLeast(0f)
    )

    val preferredY = if (rect.top >= labelHeight) {
        rect.top - labelHeight
    } else {
        rect.top
    }

    val labelY = preferredY.coerceIn(
        0f,
        size.height - labelHeight
    )

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.92f),
        topLeft = Offset(labelX, labelY),
        size = Size(labelWidth, labelHeight),
        cornerRadius = CornerRadius(3.dp.toPx())
    )

    drawText(
        textLayoutResult = textLayout,
        topLeft = Offset(
            labelX + paddingX,
            labelY + paddingY
        )
    )
}