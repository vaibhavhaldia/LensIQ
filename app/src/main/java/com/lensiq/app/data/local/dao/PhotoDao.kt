package com.lensiq.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.lensiq.app.data.local.entity.ImmediateTaggingStatus
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.TagSource
import com.lensiq.app.data.local.model.PhotoWithTags
import kotlinx.coroutines.flow.Flow
import androidx.room.Upsert
import com.lensiq.app.data.local.entity.DeepTaggingStatus
import com.lensiq.app.data.local.entity.PhotoDeepMetadataEntity

@Dao
interface PhotoDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPhoto(photo: PhotoEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTags(tags: List<PhotoTagEntity>)

    @Query("SELECT * FROM photos WHERE id = :photoId")
    suspend fun getPhoto(photoId: String): PhotoEntity?

    @Transaction
    @Query("SELECT * FROM photos WHERE id = :photoId")
    suspend fun getPhotoWithTags(
        photoId: String
    ): PhotoWithTags?

    @Transaction
    @Query("""
        SELECT * FROM photos
        ORDER BY capturedAtEpochMs DESC, id DESC
    """)
    fun observePhotos(): Flow<List<PhotoWithTags>>

    @Query("""
        DELETE FROM photo_tags
        WHERE photoId = :photoId
        AND source = :source
    """)
    suspend fun deleteTags(
        photoId: String,
        source: TagSource
    )

    @Query("""
        UPDATE photos
        SET immediateTaggingStatus = :status
        WHERE id = :photoId
    """)
    suspend fun updateImmediateStatus(
        photoId: String,
        status: ImmediateTaggingStatus
    ): Int

    @Query("""
        DELETE FROM photos
        WHERE id = :photoId
    """)
    suspend fun deletePhoto(photoId: String): Int

    @Query("""
    SELECT * FROM photos
    WHERE immediateTaggingStatus = 'PENDING'
    ORDER BY capturedAtEpochMs ASC, id ASC
    LIMIT 1
""")
    suspend fun nextPendingPhoto(): PhotoEntity?

    @Query("""
    SELECT * FROM photo_deep_metadata
    WHERE photoId = :photoId
""")
    suspend fun getDeepMetadata(
        photoId: String
    ): PhotoDeepMetadataEntity?

    @Upsert
    suspend fun upsertDeepMetadata(
        metadata: PhotoDeepMetadataEntity
    )

    @Query("""
    UPDATE photo_deep_metadata
    SET status = :status
    WHERE photoId = :photoId
    AND status = 'PENDING'
""")
    suspend fun updatePendingDeepStatus(
        photoId: String,
        status: DeepTaggingStatus
    ): Int
}