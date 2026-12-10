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
}