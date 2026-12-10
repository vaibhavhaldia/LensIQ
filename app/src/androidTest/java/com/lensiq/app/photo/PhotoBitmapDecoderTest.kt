package com.lensiq.app.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensiq.app.feature.photo.PhotoBitmapDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PhotoBitmapDecoderTest {

    @Test
    fun decodeAllExifOrientations() {

        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        val file = File.createTempFile(
            "orientation-test",
            ".jpg",
            context.cacheDir
        )

        try {
            val source = Bitmap.createBitmap(
                400, 200, Bitmap.Config.ARGB_8888
            )

            try {
                val canvas = Canvas(source)
                val paint = Paint()

                paint.color = Color.RED
                canvas.drawRect(0f, 0f, 200f, 100f, paint)

                paint.color = Color.GREEN
                canvas.drawRect(200f, 0f, 400f, 100f, paint)

                paint.color = Color.BLUE
                canvas.drawRect(0f, 100f, 200f, 200f, paint)

                paint.color = Color.YELLOW
                canvas.drawRect(200f, 100f, 400f, 200f, paint)

                file.outputStream().use {
                    check(
                        source.compress(
                            Bitmap.CompressFormat.JPEG,
                            100,
                            it
                        )
                    )
                }
            } finally {
                source.recycle()
            }

            val expectedColors = listOf(
                Color.RED,
                Color.GREEN,
                Color.YELLOW,
                Color.BLUE,
                Color.RED,
                Color.BLUE,
                Color.YELLOW,
                Color.GREEN
            )

            for (orientation in 1..8) {

                ExifInterface(file).apply {
                    setAttribute(
                        ExifInterface.TAG_ORIENTATION,
                        orientation.toString()
                    )
                    saveAttributes()
                }

                val bitmap = PhotoBitmapDecoder.decode(
                    file = file,
                    maxSide = 256
                )

                try {
                    val swapped = orientation in 5..8

                    assertEquals(
                        if (swapped) 100 else 200,
                        bitmap.width
                    )

                    assertEquals(
                        if (swapped) 200 else 100,
                        bitmap.height
                    )

                    val actual = bitmap.getPixel(
                        bitmap.width / 4,
                        bitmap.height / 4
                    )

                    val expected =
                        expectedColors[orientation - 1]

                    assertTrue(
                        "Incorrect orientation: $orientation",
                        abs(Color.red(actual) -
                                Color.red(expected)) < 35 &&
                                abs(Color.green(actual) -
                                        Color.green(expected)) < 35 &&
                                abs(Color.blue(actual) -
                                        Color.blue(expected)) < 35
                    )

                } finally {
                    bitmap.recycle()
                }
            }

        } finally {
            file.delete()
        }
    }
}