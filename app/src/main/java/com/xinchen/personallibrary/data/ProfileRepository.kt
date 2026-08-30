package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.ProfileClaimEntity
import com.xinchen.personallibrary.infrastructure.local.ProfileEvidenceEntity
import com.xinchen.personallibrary.infrastructure.local.ProfileSourceStateEntity
import com.xinchen.personallibrary.infrastructure.local.SyncStateEntity
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

data class AnswerCitation(val citationId: String, val reason: String)
data class AnswerPoint(val statement: String, val citations: List<AnswerCitation>)
data class GroundedAnswer(val directAnswer: String, val keyPoints: List<AnswerPoint>, val counterEvidence: List<AnswerPoint>, val uncertainty: String, val responseMode: String = "GROUNDED", val followUp: String? = null) {
    val answer: String get() = listOfNotNull(directAnswer, followUp?.takeIf(String::isNotBlank)).joinToString("\n\n")
    val citations: List<AnswerCitation> get() = (keyPoints + counterEvidence).flatMap(AnswerPoint::citations).distinctBy(AnswerCitation::citationId)
}

class ProfileRepository(private val dao: LibraryDao, private val gateway: AiGateway) {
    companion object {
        // 手机高延迟网络下大上传包会中途被掐死（服务器端零记录），每批必须保持小体积
        private const val BATCH_SIZE = 20
        const val NARRATIVE_ID = "profile_narrative_v1"
    }
    val claims = dao.observeProfileClaims()

    suspend fun evidenceFor(claimId: String) = dao.getEvidenceForProfile(claimId)
    suspend fun confirm(claimId: String) = dao.updateProfileClaimStatus(claimId, "CONFIRMED")
    suspend fun reject(claimId: String) = dao.updateProfileClaimStatus(claimId, "REJECTED")
    suspend fun delete(claimId: String) = dao.removeProfileClaim(claimId)

    suspend fun updateProfile(workerUrl: String, authorization: String? = null, modelProvider: String = AiModels.DEFAULT_ID): Int {
        if (workerUrl.isBlank()) return 0
        var updated = 0
        while (true) {
            val evidence = dao.getEvidenceNeedingProfile(BATCH_SIZE)
            if (evidence.isEmpty()) break
            val initialized = dao.getSyncState("profile_initialized") == "1"
            val payload = JSONObject().put("modelProvider", modelProvider).put("records", JSONArray(evidence.map { item ->
                JSONObject().put("evidenceId", item.id.toString()).put("sourceType", item.sourceType)
                    .put("bookTitle", item.bookTitle).put("chapterTitle", item.chapterTitle).put("content", item.content)
            }))
            val path = if (initialized) "/v1/profile/update" else "/v1/profile/bootstrap"
            if (initialized) payload.put("existingClaims", JSONArray(dao.getActiveProfileClaims().filter { it.layer != "NARRATIVE" }.take(80).map { claimJson(it) }))
            val response = postJson(workerUrl.trimEnd('/') + path, authorization, payload)
            applyClaims(response.optJSONArray("claims") ?: JSONArray(), evidence.mapTo(hashSetOf()) { it.id })
            dao.markProfileSources(evidence.map { ProfileSourceStateEntity(it.id, it.contentHash) })
            dao.putSyncState(SyncStateEntity("profile_initialized", "1"))
            updated += evidence.size
        }
        // 没有新证据且综合画像已存在时，跳过这次额外的 AI 请求
        if (updated > 0 || dao.getProfileClaim(NARRATIVE_ID) == null) {
            synthesizeNarrative(workerUrl, authorization, modelProvider)
        }
        return updated
    }

    private suspend fun synthesizeNarrative(workerUrl: String, authorization: String?, modelProvider: String) {
        val claims = dao.getActiveProfileClaims().filter { it.layer != "NARRATIVE" }.take(80)
        if (claims.isEmpty()) return
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("claims", JSONArray(claims.map(::claimJson)))
        val response = postJson(workerUrl.trimEnd('/') + "/v1/profile/synthesize", authorization, payload)
        val description = response.optString("description").trim()
        if (description.isBlank()) return
        val previous = dao.getProfileClaim(NARRATIVE_ID)
        dao.upsertProfileClaim(
            ProfileClaimEntity(
                id = NARRATIVE_ID,
                statement = description,
                layer = "NARRATIVE",
                status = "CONFIRMED",
                confidence = response.optDouble("confidence", 0.5).toFloat(),
                contentHash = hash(description),
                createdAt = previous?.createdAt ?: System.currentTimeMillis(),
            )
        )
    }

    suspend fun rerank(workerUrl: String, query: String, candidates: List<LayeredSemanticHit>, authorization: String? = null, modelProvider: String = AiModels.DEFAULT_ID): List<LayeredSemanticHit> {
        if (candidates.isEmpty()) return emptyList()
        val byId = candidates.associateBy(::hitId)
        val payload = JSONObject().put("modelProvider", modelProvider).put("query", query).put("candidates", JSONArray(candidates.map { hitJson(it) }))
        val selected = runCatching {
            val response = postJson(workerUrl.trimEnd('/') + "/v1/rerank", authorization, payload)
            val items = response.optJSONArray("selected") ?: JSONArray()
            (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                byId[item.optString("candidateId")]
            }.distinctBy(::hitId).take(RetrievalPolicy.RERANK_LIMIT)
        }.getOrNull().orEmpty()
        return selected.ifEmpty { RetrievalPolicy.fallbackSelection(candidates) }
    }

    suspend fun answer(workerUrl: String, query: String, hits: List<LayeredSemanticHit>, authorization: String? = null, modelProvider: String = AiModels.DEFAULT_ID): GroundedAnswer {
        require(workerUrl.isNotBlank()) { "请先在设置中填写当前模型的 API Key" }
        val history = dao.getRecentConversationMessages(40).reversed().map { ContextMessage(it.role, it.content) }
        val context = ContextAssembler.assemble(hits, history)
        val evidenceHits = context.evidence
        val profileHits = context.profiles
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("query", query)
            .put("evidence", JSONArray(evidenceHits.map { hit -> JSONObject().put("evidenceId", "${hit.ownerType}:${hit.ownerId}").put("layer", hit.layer).put("content", hit.content).put("bookTitle", hit.bookTitle).put("chapterTitle", hit.chapterTitle) }))
            .put("profileClaims", JSONArray(profileHits.map { hit -> JSONObject().put("evidenceId", hitId(hit)).put("id", hit.ownerId).put("statement", hit.content) }))
            .put("historySummary", context.historySummary)
            .put("recentMessages", JSONArray(context.recentMessages.map { JSONObject().put("role", it.role.lowercase()).put("content", it.content) }))
        val response = postJson(workerUrl.trimEnd('/') + "/v1/answer", authorization, payload)
        val validIds = hits.mapTo(hashSetOf(), ::hitId)
        fun points(name: String): List<AnswerPoint> {
            val items = response.optJSONArray(name) ?: JSONArray()
            return (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val statement = item.optString("statement").trim()
                if (statement.isBlank()) return@mapNotNull null
                val refs = item.optJSONArray("citations") ?: JSONArray()
                val citations = (0 until refs.length()).mapNotNull { refIndex ->
                    val ref = refs.optJSONObject(refIndex) ?: return@mapNotNull null
                    val id = ref.optString("evidenceId")
                    id.takeIf { it in validIds }?.let { AnswerCitation(it, ref.optString("reason")) }
                }.distinctBy(AnswerCitation::citationId)
                AnswerPoint(statement, citations)
            }
        }
        return AnswerIntegrityValidator.validate(
            GroundedAnswer(response.optString("directAnswer").ifBlank { response.optString("answer") }, points("keyPoints"), points("counterEvidence"), if (response.isNull("uncertainty")) "" else response.optString("uncertainty"), response.optString("responseMode", "GROUNDED"), if (response.isNull("followUp")) null else response.optString("followUp").takeIf(String::isNotBlank)),
            validIds,
            evidenceHits.isNotEmpty(),
        )
    }

    private fun hitId(hit: LayeredSemanticHit) = "${hit.ownerType}:${hit.ownerId}"
    private fun hitJson(hit: LayeredSemanticHit) = JSONObject()
        .put("candidateId", hitId(hit)).put("layer", hit.layer).put("status", hit.status)
        .put("content", hit.content).put("bookTitle", hit.bookTitle).put("chapterTitle", hit.chapterTitle)
        .put("vectorScore", hit.score.toDouble())

    private suspend fun applyClaims(items: JSONArray, validEvidence: Set<Long>) {
        for (index in 0 until items.length()) {
            val item = items.getJSONObject(index)
            val statement = item.optString("statement").trim()
            if (statement.isBlank()) continue
            val id = hash(statement)
            if (item.optString("action") == "DELETE") { dao.deleteEmbeddings("PROFILE", listOf(id)); dao.deleteProfileClaim(id); continue }
            val contentHash = hash(statement)
            val previous = dao.getProfileClaim(id)
            dao.upsertProfileClaim(
                ProfileClaimEntity(
                    id = id,
                    statement = statement,
                    layer = item.optString("layer", "OPINION"),
                    status = previous?.status ?: "INFERRED",
                    confidence = item.optDouble("confidence", 0.5).toFloat(),
                    contentHash = contentHash,
                    createdAt = previous?.createdAt ?: System.currentTimeMillis(),
                )
            )
            val ids = item.optJSONArray("evidenceIds") ?: JSONArray()
            val links = (0 until ids.length()).mapNotNull { ids.optString(it).toLongOrNull() }.filter { it in validEvidence }.map { ProfileEvidenceEntity(id, it) }
            if (links.isNotEmpty()) dao.upsertProfileEvidence(links)
        }
    }

    private suspend fun postJson(url: String, authorization: String?, payload: JSONObject): JSONObject {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        val response = runCatching { JSONObject(raw) }.getOrElse {
            error("AI 服务返回了无法解析的响应（HTTP ${http.code()}）")
        }
        if (!http.isSuccessful) {
            val message = response.optJSONObject("error")?.optString("message").orEmpty()
            error(message.ifBlank { "AI 服务请求失败（HTTP ${http.code()}）" })
        }
        response.optJSONObject("error")?.let { error(it.optString("message", "AI 服务处理失败")) }
        return response
    }

    private fun claimJson(item: ProfileClaimEntity) = JSONObject().put("id", item.id).put("statement", item.statement).put("layer", item.layer).put("confidence", item.confidence)
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
