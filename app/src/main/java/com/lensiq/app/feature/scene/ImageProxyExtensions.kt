package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage

fun ImageProxy.toViewportBitmap(): Bitmap {

    val bitmap = toBitmap()
    val crop = cropRect

    return Bitmap.createBitmap(
        bitmap,
        crop.left,
        crop.top,
        crop.width(),
        crop.height()
    )
}

fun ImageProxy.toMPImage(): MPImage {

    val bitmap = toViewportBitmap()

    val rotation = imageInfo.rotationDegrees

    val orientedBitmap = if (rotation == 0) {
        bitmap
    } else {
        Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            Matrix().apply {
                postRotate(rotation.toFloat())
            },
            true
        )
    }

    return BitmapImageBuilder(orientedBitmap).build()
}