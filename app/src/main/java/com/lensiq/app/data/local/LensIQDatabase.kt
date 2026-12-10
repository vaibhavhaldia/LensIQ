package com.lensiq.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.lensiq.app.data.local.dao.PhotoDao
import com.lensiq.app.data.local.entity.PhotoEntity
import com.lensiq.app.data.local.entity.PhotoTagEntity

@Database(
    entities = [
        PhotoEntity::class,
        PhotoTagEntity::class
    ],
    version = 1,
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
                    .build()
                    .also { instance = it }
            }
        }
    }
}