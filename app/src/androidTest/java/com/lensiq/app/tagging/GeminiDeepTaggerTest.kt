package com.lensiq.app.tagging

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.entity.TagSource
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoStorage
import com.lensiq.app.feature.tagging.deep.DeepPhotoProcessor
import com.lensiq.app.feature.tagging.deep.GeminiDeepTagger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.google.firebase.appcheck.debug.testing.DebugAppCheckTestHelper

@RunWith(AndroidJUnit4::class)
class GeminiDeepTaggerTest {

    @Test
    fun enrichSelectedPhoto() {

        val args = InstrumentationRegistry.getArguments()

        assumeTrue(
            "Cloud test requires explicit authorization",
            args.getString("allowCloudUpload") == "true" &&
                    !args.getString("cloudPhotoId").isNullOrBlank()
        )

        check(
            !args.getString("firebaseAppCheckDebugSecret")
                .isNullOrBlank()
        ) {
            "Missing App Check debug secret"
        }

        DebugAppCheckTestHelper
            .fromInstrumentationArgs()
            .withDebugProvider<Throwable> {
                runEnrichmentTest()
            }
    }

    private fun runEnrichmentTest(): Unit = runBlocking {

        val args = InstrumentationRegistry.getArguments()

        val photoId = args.getString("cloudPhotoId")

        val authorized =
            args.getString("allowCloudUpload") == "true"

        assumeTrue(
            "Cloud test requires explicit authorization",
            authorized && !photoId.isNullOrBlank()
        )

        val id = requireNotNull(photoId)

        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        val storage = PhotoStorage(context)
        val database = LensIQDatabase.getInstance(context)

        val repository = PhotoRepository(
            database,
            storage
        )

        val dao = database.photoDao()

        val before = requireNotNull(
            dao.getPhotoWithTags(id)
        )

        check(
            dao.getDeepMetadata(id)?.status !=
                    DeepTaggingStatus.COMPLETED
        ) {
            "Choose a photo not already deep tagged"
        }

        val processor = DeepPhotoProcessor(
            storage = storage,
            repository = repository,
            tagger = GeminiDeepTagger()
        )

        withTimeout(90_000L) {
            processor.process(
                photoId = id,
                allowCloudUpload = authorized
            )
        }

        val after = requireNotNull(
            dao.getPhotoWithTags(id)
        )

        val metadata = requireNotNull(
            dao.getDeepMetadata(id)
        )

        assertEquals(
            DeepTaggingStatus.COMPLETED,
            metadata.status
        )

        assertEquals(
            before.tags
                .filter { it.source == TagSource.ML_KIT }
                .toSet(),

            after.tags
                .filter { it.source == TagSource.ML_KIT }
                .toSet()
        )

        Log.i(
            "LensIQDeepTaggingTest",
            "Completed id=$id, " +
                    "scene=${metadata.scene}, " +
                    "mood=${metadata.mood}, " +
                    "timeOfDay=${metadata.timeOfDay}, " +
                    "geminiTags=${
                        after.tags.count {
                            it.source == TagSource.GEMINI
                        }
                    }"
        )
    }
}