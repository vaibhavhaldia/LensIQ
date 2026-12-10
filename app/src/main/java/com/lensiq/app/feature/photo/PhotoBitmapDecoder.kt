package com.lensiq.app.feature.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

object PhotoBitmapDecoder {

    fun decode(
        file: File,
        maxSide: Int = 1920
    ): Bitmap {

        require(maxSide >= 2)

        val startedAt =
            SystemClock.elapsedRealtime()

        // 1. Read dimensions without allocating pixel storage.
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }

        BitmapFactory.decodeFile(
            file.absolutePath,
            bounds
        )

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("Invalid image dimensions")
        }

        // 2. Calculate downsampling factor.
        val longestSide = maxOf(
            bounds.outWidth,
            bounds.outHeight
        )

        var sampleSize = 1

        while (
            (longestSide.toLong() + sampleSize - 1) /
            sampleSize > maxSide
        ) {
            sampleSize *= 2
        }

        // 3. Read orientation metadata.
        val exif = ExifInterface(file)

        val matrix = Matrix().apply {

            if (exif.isFlipped) {
                setScale(-1f, 1f)
            }

            postRotate(exif.rotationDegrees.toFloat())
        }

        // 4. Decode the sampled image.
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            options
        ) ?: throw IOException("Photo decoding failed")

        // 5. Normalize orientation and transfer ownership.
        var result: Bitmap? = null

        try {
            check(
                maxOf(decoded.width, decoded.height) <= maxSide
            ) {
                "Decoded image exceeds size limit"
            }

            val upright = if (matrix.isIdentity) {
                decoded
            } else {
                Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true
                )
            }

            result = upright

            Log.i(
                "LensIQPhotoDecode",
                "source=${bounds.outWidth}x${bounds.outHeight}, " +
                        "sampleSize=$sampleSize, " +
                        "rotation=${exif.rotationDegrees}, " +
                        "flipped=${exif.isFlipped}, " +
                        "output=${upright.width}x${upright.height}, " +
                        "bytes=${upright.allocationByteCount}, " +
                        "latencyMs=${
                            SystemClock.elapsedRealtime() - startedAt
                        }"
            )

            return upright

        } finally {
            if (result !== decoded) {
                decoded.recycle()
            }
        }
    }
}