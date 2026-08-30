package com.xinchen.personallibrary.infrastructure.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [BookEntity::class, RecommendationCandidateEntity::class, HighlightEntity::class, ReflectionEntity::class, ThoughtEntity::class, SyncStateEntity::class, AnalysisChunkEntity::class, AnalysisChunkFts::class, EvidenceChunkEntity::class, CognitiveRecordEntity::class, CognitiveEvidenceEntity::class, EmbeddingRecordEntity::class, ConversationEntity::class, ConversationMessageEntity::class, ConversationSummaryEntity::class, MessageCitationEntity::class, MessageAnswerSectionEntity::class, AnswerSectionCitationEntity::class, ProfileClaimEntity::class, ProfileEvidenceEntity::class, ProfileSourceStateEntity::class, TimelinePeriodEntity::class, TimelineFindingEntity::class, TimelineEvidenceEntity::class, TimelineDarkLineEntryEntity::class, TimelineDarkLineFindingEntity::class, TimelineDarkLineEvidenceEntity::class, RecommendationBatchEntity::class, BookRecommendationEntity::class, BookRelationEntity::class, RecommendationEvidenceEntity::class, RecommendationFeedbackEntity::class, ViewpointChangeEntity::class], version = 15, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "xinchen-library.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15).build().also { instance = it }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `analysis_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceType` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `bookId` TEXT, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL, `content` TEXT NOT NULL, `normalizedContent` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `embedding` BLOB, `embeddingModel` TEXT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_analysis_chunks_sourceType_sourceId` ON `analysis_chunks` (`sourceType`, `sourceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_chunks_bookId` ON `analysis_chunks` (`bookId`)")
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `analysis_chunks_fts` USING FTS4(`content` TEXT NOT NULL, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `evidence_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceType` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `bookId` TEXT, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL, `content` TEXT NOT NULL, `normalizedContent` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `chunkVersion` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_evidence_chunks_sourceType_sourceId` ON `evidence_chunks` (`sourceType`, `sourceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_evidence_chunks_bookId` ON `evidence_chunks` (`bookId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `cognitive_records` (`id` TEXT NOT NULL, `layer` TEXT NOT NULL, `content` TEXT NOT NULL, `normalizedContent` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `status` TEXT NOT NULL, `authorType` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `confidence` REAL NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cognitive_records_layer` ON `cognitive_records` (`layer`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cognitive_records_status` ON `cognitive_records` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cognitive_records_sourceType` ON `cognitive_records` (`sourceType`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `cognitive_evidence` (`cognitiveRecordId` TEXT NOT NULL, `evidenceChunkId` INTEGER NOT NULL, `relationType` TEXT NOT NULL, `evidenceWeight` REAL NOT NULL, PRIMARY KEY(`cognitiveRecordId`, `evidenceChunkId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cognitive_evidence_evidenceChunkId` ON `cognitive_evidence` (`evidenceChunkId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `embedding_records` (`ownerType` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `modelName` TEXT NOT NULL, `dimension` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `vector` BLOB NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`ownerType`, `ownerId`, `modelName`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_embedding_records_modelName` ON `embedding_records` (`modelName`)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `conversations` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `conversation_messages` (`id` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversation_messages_conversationId` ON `conversation_messages` (`conversationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversation_messages_role` ON `conversation_messages` (`role`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile_claims` (`id` TEXT NOT NULL, `statement` TEXT NOT NULL, `layer` TEXT NOT NULL, `status` TEXT NOT NULL, `confidence` REAL NOT NULL, `contentHash` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_claims_layer` ON `profile_claims` (`layer`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_claims_status` ON `profile_claims` (`status`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile_evidence` (`profileClaimId` TEXT NOT NULL, `evidenceChunkId` INTEGER NOT NULL, PRIMARY KEY(`profileClaimId`, `evidenceChunkId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_evidence_evidenceChunkId` ON `profile_evidence` (`evidenceChunkId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile_source_state` (`evidenceChunkId` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `processedAt` INTEGER NOT NULL, PRIMARY KEY(`evidenceChunkId`))")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_periods` (`id` TEXT NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `title` TEXT NOT NULL, `dominantState` TEXT NOT NULL, `summary` TEXT NOT NULL, `confidence` REAL NOT NULL, `topics` TEXT NOT NULL, `generatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_periods_startAt` ON `timeline_periods` (`startAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_periods_endAt` ON `timeline_periods` (`endAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_findings` (`id` TEXT NOT NULL, `periodId` TEXT NOT NULL, `topic` TEXT NOT NULL, `layer` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `confidence` REAL NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_findings_periodId` ON `timeline_findings` (`periodId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_findings_layer` ON `timeline_findings` (`layer`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_findings_topic` ON `timeline_findings` (`topic`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_evidence` (`findingId` TEXT NOT NULL, `evidenceChunkId` INTEGER NOT NULL, PRIMARY KEY(`findingId`, `evidenceChunkId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_evidence_evidenceChunkId` ON `timeline_evidence` (`evidenceChunkId`)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `message_citations` (`messageId` TEXT NOT NULL, `citationId` TEXT NOT NULL, `ownerType` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `reason` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, `bookTitle` TEXT NOT NULL, `chapterTitle` TEXT NOT NULL, `contentSnapshot` TEXT NOT NULL, PRIMARY KEY(`messageId`, `citationId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_citations_messageId` ON `message_citations` (`messageId`)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `message_answer_sections` (`messageId` TEXT NOT NULL, `sectionType` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, `content` TEXT NOT NULL, PRIMARY KEY(`messageId`, `sectionType`, `ordinal`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_message_answer_sections_messageId` ON `message_answer_sections` (`messageId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `answer_section_citations` (`messageId` TEXT NOT NULL, `sectionType` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, `citationId` TEXT NOT NULL, PRIMARY KEY(`messageId`, `sectionType`, `ordinal`, `citationId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_answer_section_citations_messageId` ON `answer_section_citations` (`messageId`)")
            }
        }
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `conversation_summaries` (`conversationId` TEXT NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `keyPoints` TEXT NOT NULL, `openItems` TEXT NOT NULL, `messageCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`conversationId`))")
            }
        }
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `recommendation_batches` (`id` TEXT NOT NULL, `surface` TEXT NOT NULL, `contextHash` TEXT NOT NULL, `profileVersion` TEXT NOT NULL, `timelinePeriodId` TEXT, `algorithmVersion` TEXT NOT NULL, `modelProvider` TEXT, `generatedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_batches_surface` ON `recommendation_batches` (`surface`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_batches_expiresAt` ON `recommendation_batches` (`expiresAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `book_recommendations` (`id` TEXT NOT NULL, `batchId` TEXT NOT NULL, `bookId` TEXT NOT NULL, `surface` TEXT NOT NULL, `fitType` TEXT NOT NULL, `score` REAL NOT NULL, `reasonNow` TEXT NOT NULL, `matchedTopics` TEXT NOT NULL, `caveat` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_recommendations_batchId` ON `book_recommendations` (`batchId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_recommendations_bookId` ON `book_recommendations` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_recommendations_surface` ON `book_recommendations` (`surface`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_recommendations_status` ON `book_recommendations` (`status`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `book_relations` (`sourceBookId` TEXT NOT NULL, `targetBookId` TEXT NOT NULL, `relationType` TEXT NOT NULL, `summary` TEXT NOT NULL, `commonPoints` TEXT NOT NULL, `conflictingPoints` TEXT NOT NULL, `confidence` REAL NOT NULL, `algorithmVersion` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`sourceBookId`, `targetBookId`, `relationType`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_relations_sourceBookId` ON `book_relations` (`sourceBookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_relations_targetBookId` ON `book_relations` (`targetBookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_book_relations_updatedAt` ON `book_relations` (`updatedAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recommendation_evidence` (`targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `evidenceType` TEXT NOT NULL, `evidenceId` TEXT NOT NULL, `reason` TEXT NOT NULL, `ordinal` INTEGER NOT NULL, PRIMARY KEY(`targetType`, `targetId`, `evidenceType`, `evidenceId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_evidence_targetType_targetId` ON `recommendation_evidence` (`targetType`, `targetId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_evidence_evidenceType_evidenceId` ON `recommendation_evidence` (`evidenceType`, `evidenceId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recommendation_feedback` (`id` TEXT NOT NULL, `recommendationId` TEXT, `bookId` TEXT NOT NULL, `action` TEXT NOT NULL, `detail` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_feedback_recommendationId` ON `recommendation_feedback` (`recommendationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_feedback_bookId` ON `recommendation_feedback` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_feedback_action` ON `recommendation_feedback` (`action`)")
            }
        }
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `intro` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `deepLink` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `readingState` TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `readUpdateTime` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `books` SET `readingState` = CASE WHEN `readingProgress` >= 0.95 THEN 'FINISHED' WHEN `readingProgress` > 0 OR `highlightCount` > 0 OR `reflectionCount` > 0 THEN 'STARTED' ELSE 'UNREAD' END")
                db.execSQL("CREATE TABLE IF NOT EXISTS `recommendation_candidates` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `coverUrl` TEXT, `intro` TEXT NOT NULL, `category` TEXT NOT NULL, `deepLink` TEXT, `discoveryReason` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recommendation_candidates_updatedAt` ON `recommendation_candidates` (`updatedAt`)")
            }
        }
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `userNarrative` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `changeFromPrevious` TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `yearMonth` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `coreTopic` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `secondaryTopics` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `evidenceQuality` TEXT NOT NULL DEFAULT 'LEGACY'")
                db.execSQL("ALTER TABLE `timeline_periods` ADD COLUMN `evidenceCount` INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_dark_line_entries` (`id` TEXT NOT NULL, `lineId` TEXT NOT NULL, `yearMonth` TEXT NOT NULL, `title` TEXT NOT NULL, `narrative` TEXT NOT NULL, `changeFromPrevious` TEXT NOT NULL, `confidence` REAL NOT NULL, `evidenceQuality` TEXT NOT NULL, `evidenceCount` INTEGER NOT NULL, `generatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_dark_line_entries_lineId` ON `timeline_dark_line_entries` (`lineId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_dark_line_entries_yearMonth` ON `timeline_dark_line_entries` (`yearMonth`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_timeline_dark_line_entries_lineId_yearMonth` ON `timeline_dark_line_entries` (`lineId`, `yearMonth`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_dark_line_findings` (`id` TEXT NOT NULL, `entryId` TEXT NOT NULL, `layer` TEXT NOT NULL, `content` TEXT NOT NULL, `status` TEXT NOT NULL, `confidence` REAL NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_dark_line_findings_entryId` ON `timeline_dark_line_findings` (`entryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_dark_line_findings_layer` ON `timeline_dark_line_findings` (`layer`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `timeline_dark_line_evidence` (`findingId` TEXT NOT NULL, `evidenceChunkId` INTEGER NOT NULL, PRIMARY KEY(`findingId`, `evidenceChunkId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timeline_dark_line_evidence_evidenceChunkId` ON `timeline_dark_line_evidence` (`evidenceChunkId`)")
            }
        }
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `viewpoint_changes` (`id` TEXT NOT NULL, `topic` TEXT NOT NULL, `oldFindingId` TEXT NOT NULL, `newFindingId` TEXT NOT NULL, `oldYearMonth` TEXT NOT NULL, `newYearMonth` TEXT NOT NULL, `changeType` TEXT NOT NULL, `reason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_viewpoint_changes_topic` ON `viewpoint_changes` (`topic`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_viewpoint_changes_changeType` ON `viewpoint_changes` (`changeType`)")
            }
        }

    }
}
