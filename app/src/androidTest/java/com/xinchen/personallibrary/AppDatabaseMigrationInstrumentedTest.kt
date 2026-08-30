package com.xinchen.personallibrary

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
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

    @Test
    fun migration11To12PreservesTimelineAndAddsNarratives() {
        val timelineDatabase = "migration-11-12-test"
        helper.createDatabase(timelineDatabase, 11).apply {
            execSQL(
                "INSERT INTO timeline_periods (id, startAt, endAt, title, dominantState, summary, confidence, topics, generatedAt) VALUES ('period:1', 1, 2, '整理边界', '更重视边界', '开始重新理解关系中的责任。', 0.8, '关系', 3)",
            )
            close()
        }

        helper.runMigrationsAndValidate(timelineDatabase, 12, true, AppDatabase.MIGRATION_11_12).use { db ->
            db.query("SELECT title, summary, userNarrative, changeFromPrevious FROM timeline_periods WHERE id = 'period:1'").use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("整理边界", cursor.getString(0))
                assertEquals("开始重新理解关系中的责任。", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals("", cursor.getString(3))
            }
        }
    }

    @Test
    fun migration12To13PreservesTimelineAndAddsMonthlyMetadata() {
        val timelineDatabase = "migration-12-13-test"
        helper.createDatabase(timelineDatabase, 12).apply {
            execSQL(
                "INSERT INTO timeline_periods (id, startAt, endAt, title, dominantState, summary, confidence, topics, generatedAt, userNarrative, changeFromPrevious) VALUES ('period:legacy', 1, 2, '整理边界', '更重视边界', '开始重新理解关系中的责任。', 0.8, '关系', 3, '这是旧版叙事。', '这是起点。')",
            )
            close()
        }

        helper.runMigrationsAndValidate(timelineDatabase, 13, true, AppDatabase.MIGRATION_12_13).use { db ->
            db.query("SELECT title, userNarrative, yearMonth, coreTopic, secondaryTopics, evidenceQuality, evidenceCount FROM timeline_periods WHERE id = 'period:legacy'").use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("整理边界", cursor.getString(0))
                assertEquals("这是旧版叙事。", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals("", cursor.getString(3))
                assertEquals("", cursor.getString(4))
                assertEquals("LEGACY", cursor.getString(5))
                assertEquals(0, cursor.getInt(6))
            }
        }
    }

    @Test
    fun migration13To14PreservesMonthlyTimelineAndCreatesDarkLineRooms() {
        val timelineDatabase = "migration-13-14-test"
        helper.createDatabase(timelineDatabase, 13).apply {
            execSQL(
                "INSERT INTO timeline_periods (id, startAt, endAt, title, dominantState, summary, confidence, topics, generatedAt, userNarrative, changeFromPrevious, yearMonth, coreTopic, secondaryTopics, evidenceQuality, evidenceCount) VALUES ('month:2026-08', 1, 2, '安排自己的节奏', '自我成长', '开始主动安排休息。', 0.8, '自我成长|情绪', 3, '八月小传。', '这是起点。', '2026-08', '自我成长', '情绪', 'MEDIUM', 3)",
            )
            close()
        }

        helper.runMigrationsAndValidate(timelineDatabase, 14, true, AppDatabase.MIGRATION_13_14).use { db ->
            db.query("SELECT title, yearMonth, coreTopic FROM timeline_periods WHERE id = 'month:2026-08'").use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("安排自己的节奏", cursor.getString(0))
                assertEquals("2026-08", cursor.getString(1))
                assertEquals("自我成长", cursor.getString(2))
            }
            db.query("SELECT COUNT(*) FROM timeline_dark_line_entries").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM timeline_dark_line_findings").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM timeline_dark_line_evidence").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migration14To15CreatesViewpointChangeRoom() {
        val name = "migration-14-15-test"
        helper.createDatabase(name, 14).close()
        helper.runMigrationsAndValidate(name, 15, true, AppDatabase.MIGRATION_14_15).use { db ->
            db.execSQL("INSERT INTO viewpoint_changes (id, topic, oldFindingId, newFindingId, oldYearMonth, newYearMonth, changeType, reason, createdAt) VALUES ('vp:1', '稳定与自由', 'f1', 'f2', '2025-05', '2025-08', 'REVISED', '开始接受风险', 9)")
            db.query("SELECT topic, changeType, reason FROM viewpoint_changes WHERE id = 'vp:1'").use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("稳定与自由", cursor.getString(0))
                assertEquals("REVISED", cursor.getString(1))
                assertEquals("开始接受风险", cursor.getString(2))
            }
        }
    }
}
