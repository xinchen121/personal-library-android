package com.xinchen.personallibrary

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationInstrumentedTest {
    private val databaseName = "migration-10-11-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migration10To11PreservesBooksAndClassifiesReadingState() {
        helper.createDatabase(databaseName, 10).apply {
            execSQL(
                "INSERT INTO books (id, source, title, author, coverUrl, localUri, readingProgress, highlightCount, reflectionCount, bookmarkCount, updatedAt) VALUES ('book:started', 'weread', '在读书', '', NULL, NULL, 0.3, 1, 0, 0, 1)",
            )
            close()
        }

        helper.runMigrationsAndValidate(databaseName, 11, true, AppDatabase.MIGRATION_10_11).use { db ->
            db.query("SELECT title, readingState, intro, readUpdateTime FROM books WHERE id = 'book:started'").use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("在读书", cursor.getString(0))
                assertEquals("STARTED", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals(0L, cursor.getLong(3))
            }
            db.query("SELECT COUNT(*) FROM recommendation_candidates").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }
}
