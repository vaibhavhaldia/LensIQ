package com.lensiq.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensiq.app.data.local.LensIQDatabase
import com.lensiq.app.data.local.MIGRATION_1_2
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LensIQDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrationPreservesExistingPhotosAndTags() {

        val name = "lensiq-migration-test"

        helper.createDatabase(name, 1).use { db ->

            db.execSQL(
                """
                INSERT INTO photos (
                    id,
                    capturedAtEpochMs,
                    immediateTaggingStatus
                ) VALUES (
                    'test-photo',
                    1000,
                    'COMPLETED'
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                INSERT INTO photo_tags (
                    photoId,
                    label,
                    source,
                    confidence
                ) VALUES (
                    'test-photo',
                    'dog',
                    'ML_KIT',
                    0.95
                )
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            name,
            2,
            true,
            MIGRATION_1_2
        ).use { db ->

            db.query(
                "SELECT immediateTaggingStatus FROM photos"
            ).use {

                assertTrue(it.moveToFirst())
                assertEquals("COMPLETED", it.getString(0))
            }

            db.query(
                "SELECT label, source FROM photo_tags"
            ).use {

                assertTrue(it.moveToFirst())
                assertEquals("dog", it.getString(0))
                assertEquals("ML_KIT", it.getString(1))
            }

            db.query(
                "SELECT COUNT(*) FROM photo_deep_metadata"
            ).use {

                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }
}