package com.lensiq.app.feature.scene

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlin.math.roundToInt

fun Bitmap.prepareForGemini(
    rotationDegrees: Int = 0,
    maxDimension: Int = 640
): Bitmap {

    require(maxDimension > 0)

    val longestSide = maxOf(width, height)

    val resized = if (longestSide > maxDimension) {

        val scale = maxDimension.toFloat() / longestSide

        Bitmap.createScaledBitmap(
            this,
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
            true
        )

    } else {
        this
    }

    if (rotationDegrees == 0) {
        return resized
    }

    val matrix = Matrix().apply {
        postRotate(rotationDegrees.toFloat())
    }

    return Bitmap.createBitmap(
        resized,
        0,
        0,
        resized.width,
        resized.height,
        matrix,
        true
    )
}