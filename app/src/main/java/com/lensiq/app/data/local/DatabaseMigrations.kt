package com.lensiq.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {

    override fun migrate(db: SupportSQLiteDatabase) {

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS photo_deep_metadata (
                photoId TEXT NOT NULL,
                status TEXT NOT NULL,
                modelName TEXT NOT NULL,
                scene TEXT,
                mood TEXT,
                timeOfDay TEXT,
                objectsJson TEXT,
                activitiesJson TEXT,
                colorsJson TEXT,
                searchKeywordsJson TEXT,
                analyzedAtEpochMs INTEGER,
                PRIMARY KEY(photoId),
                FOREIGN KEY(photoId)
                    REFERENCES photos(id)
                    ON UPDATE NO ACTION
                    ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {

    override fun migrate(db: SupportSQLiteDatabase) {

        db.execSQL(
            """
            ALTER TABLE photos
            ADD COLUMN cloudConsentSession TEXT
            """.trimIndent()
        )
    }
}