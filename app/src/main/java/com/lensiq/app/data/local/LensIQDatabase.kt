package com.lensiq.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.lensiq.app.data.local.dao.PhotoDao
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity
import com.lensiq.app.data.local.entity.PhotoDeepMetadataEntity

@Database(
    entities = [
        PhotoEntity::class,
        PhotoTagEntity::class,
        PhotoDeepMetadataEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class LensIQDatabase : RoomDatabase() {

    abstract fun photoDao(): PhotoDao

    companion object {

        @Volatile
        private var instance: LensIQDatabase? = null

        fun getInstance(context: Context): LensIQDatabase {

            return instance ?: synchronized(this) {

                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LensIQDatabase::class.java,
                    "lensiq.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}