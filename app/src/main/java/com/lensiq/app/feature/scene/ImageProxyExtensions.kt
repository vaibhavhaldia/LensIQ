package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage

fun ImageProxy.toMPImage(): MPImage {

    val bitmap = this.toBitmap()

    val rotation = this.imageInfo.rotationDegrees

    val orientedBitmap = if (rotation == 0) {

        bitmap

    } else {

        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
        }

        Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
    }

    return BitmapImageBuilder(orientedBitmap).build()
}