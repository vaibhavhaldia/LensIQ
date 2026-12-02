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

                if (rect.width() > 0f &&
                    rect.height() > 0f
                ) {
                    drawRect(
                        color = Color.Green,
                        topLeft = Offset(
                            rect.left,
                            rect.top
                        ),
                        size = Size(
                            rect.width(),
                            rect.height()
                        ),
                        style = Stroke(
                            width = 2.dp.toPx()
                        )
                    )
                }
            }
        }
    }
}