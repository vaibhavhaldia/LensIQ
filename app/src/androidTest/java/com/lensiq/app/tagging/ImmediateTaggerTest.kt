package com.lensiq.app.tagging

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensiq.app.feature.tagging.ImmediateTagger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImmediateTaggerTest {

    @Test
    fun tagStaticPhoto() = runBlocking {

        val context = InstrumentationRegistry
            .getInstrumentation()
            .context

        val bitmap = context.assets
            .open("dog_test.jpg")
            .use { stream ->
                requireNotNull(
                    BitmapFactory.decodeStream(stream)
                )
            }

        try {

            ImmediateTagger().use { tagger ->

                repeat(11) { index ->

                    val tags = tagger.tagPhoto(bitmap)

                    Log.i(
                        "LensIQTaggingTest",
                        "Run=$index | Tags=$tags"
                    )

                    assertTrue(
                        tags.all {
                            it.confidence >= 0.75f
                        }
                    )

                    assertTrue(
                        tags.map { it.label }.distinct().size ==
                                tags.size
                    )
                }
            }

        } finally {
            bitmap.recycle()
        }
    }
}