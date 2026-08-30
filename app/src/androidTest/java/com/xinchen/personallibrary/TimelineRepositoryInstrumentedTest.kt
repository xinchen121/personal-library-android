package com.xinchen.personallibrary

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.data.DarkLineGenerationStatus
import com.xinchen.personallibrary.data.TimelineRepository
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
class TimelineRepositoryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val zoneId = ZoneId.of("Asia/Shanghai")
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun oneRealRecordCanSupportTwoDarkLinesWithoutCrossMonthDuplication() = runBlocking {
        val dao = database.libraryDao()
        seedEvidence(dao)
        val gateway = TimelineGateway()
        val repository = TimelineRepository(dao, gateway, zoneId)

        val generated = repository.generate("https://worker.test", null, force = true)

        assertEquals(1, generated.monthlyPeriodsGenerated)
        assertEquals(2, generated.darkLineEntries)
        assertEquals(DarkLineGenerationStatus.AVAILABLE, generated.darkLineStatus)
        assertEquals(listOf("/v1/timeline/generate", "/v1/timeline/dark-lines/generate"), gateway.paths)
        assertTrue(gateway.payloads[1].getJSONObject("analysisMeta").getJSONArray("requestedMonths").toString().contains("2026-08"))
        val entries = dao.getRecentTimelineDarkLineEntries()
        assertEquals(setOf("SELF_DIRECTION", "VALUE_ORDER"), entries.map { it.lineId }.toSet())
        assertEquals(setOf("2026-08"), entries.map { it.yearMonth }.toSet())
        val findings = dao.observeTimelineDarkLineFindings().first()
        val evidence = dao.observeTimelineDarkLineEvidence().first()
        assertEquals(2, findings.size)
        assertEquals(2, evidence.size)
        assertEquals(setOf(7L), evidence.map { it.evidenceChunkId }.toSet())
    }

    @Test
    fun oldWorkerWithoutDarkLineRouteReportsUnsupportedInsteadOfFalseSuccess() = runBlocking {
        val dao = database.libraryDao()
        seedEvidence(dao)
        val repository = TimelineRepository(dao, TimelineGateway(darkLineSupported = false), zoneId)

        val result = repository.generate("https://worker.test", null, force = true)

        assertEquals(1, result.monthlyPeriodsGenerated)
        assertEquals(0, result.darkLineEntries)
        assertEquals(DarkLineGenerationStatus.UNSUPPORTED, result.darkLineStatus)
        assertEquals(1, dao.getTimelinePeriodCount())
        assertTrue(dao.getRecentTimelineDarkLineEntries().isEmpty())
    }

    @Test
    fun existingMonthlyTimelineBackfillsDarkLinesWithoutRegeneratingMonthlyData() = runBlocking {
        val dao = database.libraryDao()
        seedEvidence(dao)
        TimelineRepository(dao, TimelineGateway(darkLineSupported = false), zoneId)
            .generate("https://worker.test", null, force = true)
        val gateway = TimelineGateway()

        val result = TimelineRepository(dao, gateway, zoneId)
            .generate("https://worker.test", null, force = false)

        assertEquals(0, result.monthlyPeriodsGenerated)
        assertEquals(2, result.darkLineEntries)
        assertEquals(DarkLineGenerationStatus.AVAILABLE, result.darkLineStatus)
        assertEquals(listOf("/v1/timeline/dark-lines/generate"), gateway.paths)
        assertEquals(2, dao.getTimelineDarkLineEntryCount())
    }

    @Test
    fun validDarkLinesSurviveWhenWorkerReportsRejectedUnsafeEntry() = runBlocking {
        val dao = database.libraryDao()
        seedEvidence(dao)
        val result = TimelineRepository(dao, TimelineGateway(rejectedEntryCount = 1), zoneId)
            .generate("https://worker.test", null, force = true)

        assertEquals(2, result.darkLineEntries)
        assertEquals(1, result.darkLineEntriesRejected)
        assertEquals(DarkLineGenerationStatus.AVAILABLE_WITH_REJECTIONS, result.darkLineStatus)
        assertEquals(2, dao.getTimelineDarkLineEntryCount())
    }

    private suspend fun seedEvidence(dao: LibraryDao) {
        dao.upsertEvidenceChunk(
            EvidenceChunkEntity(
                id = 7,
                sourceType = "thought",
                sourceId = "thought:7",
                bookId = null,
                bookTitle = "",
                chapterTitle = "坚定",
                content = "我主动为休息保留两个晚上，也担心项目失去进度。",
                normalizedContent = "我主动为休息保留两个晚上也担心项目失去进度",
                contentHash = "stage3-evidence",
                chunkVersion = "v1",
                createdAt = LocalDate.of(2026, 8, 25).atStartOfDay(zoneId).toEpochSecond(),
            ),
        )
    }

    private class TimelineGateway(
        private val darkLineSupported: Boolean = true,
        private val rejectedEntryCount: Int = 0,
    ) : AiGateway {
        val paths = mutableListOf<String>()
        val payloads = mutableListOf<JSONObject>()

        override suspend fun post(url: String, authorization: String?, body: RequestBody): Response<okhttp3.ResponseBody> {
            val path = java.net.URI(url).path
            paths += path
            payloads += JSONObject(Buffer().also(body::writeTo).readUtf8())
            val json = when (path) {
                "/v1/timeline/generate" -> monthlyResponse
                "/v1/timeline/dark-lines/generate" -> if (darkLineSupported) {
                    JSONObject(darkLineResponse)
                        .put("analysisMeta", JSONObject().put("rejectedEntryCount", rejectedEntryCount))
                        .toString()
                } else return Response.error(404, "{\"error\":{\"message\":\"Not found\"}}".toResponseBody("application/json".toMediaType()))
                else -> error("unexpected path: $path")
            }
            return Response.success(json.toResponseBody("application/json".toMediaType()))
        }

        private val monthlyResponse = """{"months":[{"yearMonth":"2026-08","title":"把休息放回日程","coreTopic":"自我成长","secondaryTopics":["情绪"],"summary":"你主动为休息保留时间。","userNarrative":"当月记录较少，但能确认你主动为休息保留了两个晚上，同时也写下对项目进度的担心。现有材料只支持把它看作一次重新安排节奏的尝试。","changeFromPrevious":"这是当前可辨认的起点。","confidence":0.7,"evidenceQuality":"LOW","evidenceCount":1,"findings":[{"topic":"自我成长","layer":"OPINION","content":"你主动为休息保留两个晚上","confidence":0.9,"evidenceIds":["7"]}]}]}"""

        private val darkLineResponse = """{"entries":[{"lineId":"SELF_DIRECTION","yearMonth":"2026-08","title":"把休息纳入自己的选择","narrative":"当月材料有限。你主动为休息保留时间，首先体现为一次由自己安排生活节奏的选择。","changeFromPrevious":"这是这条暗线当前可辨认的起点。","confidence":0.8,"evidenceQuality":"LOW","evidenceCount":1,"findings":[{"layer":"OPINION","content":"你主动为休息保留两个晚上","confidence":0.9,"evidenceIds":["7"]}]},{"lineId":"VALUE_ORDER","yearMonth":"2026-08","title":"重新排列投入与恢复","narrative":"当月材料有限。同一项安排也显示，你开始把恢复精力放进与项目推进并列的考虑中。","changeFromPrevious":"这是这条暗线当前可辨认的起点。","confidence":0.7,"evidenceQuality":"LOW","evidenceCount":1,"findings":[{"layer":"INFERENCE","content":"你可能正在重新权衡持续投入与恢复精力","confidence":0.7,"evidenceIds":["7"]}]}]}"""
    }
}
