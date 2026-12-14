package com.lensiq.app.data

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.dao.PhotoDao
import com.lensiq.app.data.local.entity.ImmediateTaggingStatus
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.TagSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.repository.PhotoRepository
import com.lensiq.app.feature.photo.PhotoStorage
import com.lensiq.app.feature.tagging.deep.DeepPhotoTags

@RunWith(AndroidJUnit4::class)
class PhotoDatabaseTest {

    private lateinit var database: LensIQDatabase
    private lateinit var dao: PhotoDao

    @Before
    fun setup() {
        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        database = Room.inMemoryDatabaseBuilder(
            context,
            LensIQDatabase::class.java
        ).build()

        dao = database.photoDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    private fun createPhoto() = PhotoEntity(
        id = UUID.randomUUID().toString(),
        capturedAtEpochMs = System.currentTimeMillis()
    )

    @Test
    fun observePhotosReturnsRecords() = runBlocking {

        assertTrue(
            dao.observePhotos().first().isEmpty()
        )

        val photo = createPhoto()

        dao.insertPhoto(photo)

        val photos = dao.observePhotos().first()

        assertEquals(1, photos.size)

        assertEquals(
            photo.id,
            photos.first().photo.id
        )
    }

    @Test
    fun deepTaggingPreservesImmediateTags() = runBlocking {

        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        val repository = PhotoRepository(
            database,
            PhotoStorage(context)
        )

        val photo = createPhoto()

        dao.insertPhoto(photo)

        dao.insertTags(
            listOf(
                PhotoTagEntity(
                    photo.id,
                    "dog",
                    TagSource.ML_KIT,
                    0.95f
                )
            )
        )

        dao.updateImmediateStatus(
            photo.id,
            ImmediateTaggingStatus.COMPLETED
        )

        assertTrue(
            repository.beginDeepTagging(
                photo.id,
                "test-model"
            )
        )

        repository.saveDeepTags(
            photoId = photo.id,
            modelName = "test-model",
            tags = DeepPhotoTags(
                scene = "park",
                objects = listOf("dog", "ball"),
                activities = listOf("playing fetch"),
                colors = listOf("green"),
                mood = "playful",
                timeOfDay = "evening",
                searchKeywords = listOf("outdoor dog")
            )
        )

        val result = requireNotNull(
            dao.getPhotoWithTags(photo.id)
        )

        val metadata = requireNotNull(
            dao.getDeepMetadata(photo.id)
        )

        assertEquals(
            DeepTaggingStatus.COMPLETED,
            metadata.status
        )

        assertEquals("park", metadata.scene)

        assertTrue(
            result.tags.any {
                it.label == "dog" &&
                        it.source == TagSource.ML_KIT
            }
        )

        assertTrue(
            result.tags.any {
                it.label == "dog" &&
                        it.source == TagSource.GEMINI
            }
        )

        assertTrue(
            result.tags
                .filter { it.source == TagSource.GEMINI }
                .all { it.confidence == null }
        )

        assertEquals(
            ImmediateTaggingStatus.COMPLETED,
            result.photo.immediateTaggingStatus
        )

        assertFalse(
            repository.beginDeepTagging(
                photo.id,
                "test-model"
            )
        )
    }
}