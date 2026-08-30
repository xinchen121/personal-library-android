package com.xinchen.personallibrary.infrastructure.ai

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectAiGatewayTest {
    @Test
    fun timelineRequestGoesDirectlyToSelectedProviderWithLocalPrompt() = runBlocking {
        val captured = AtomicReference<Request>()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            captured.set(chain.request())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"choices":[{"message":{"content":"{\"months\":[]}"}}]}""".toResponseBody())
                .build()
        }).build()
        val gateway = DirectAiGateway(apiKeyForProvider = { "test-provider-key" }, client = client)

        val result = gateway.invoke(
            "${AiGateway.DIRECT_BASE_URL}/v1/timeline/generate",
            JSONObject().put("modelProvider", "deepseek").put("evidence", emptyList<Any>()).toString(),
        )

        val request = requireNotNull(captured.get())
        val requestBody = Buffer().use { buffer -> request.body!!.writeTo(buffer); buffer.readUtf8() }
        assertEquals("https://api.deepseek.com/chat/completions", request.url.toString())
        assertEquals("Bearer test-provider-key", request.header("Authorization"))
        assertTrue(requestBody.contains("月度小传"))
        assertFalse(request.url.host.contains("workers.dev"))
        assertEquals(0, JSONObject(result).getJSONArray("months").length())
    }

    @Test
    fun xiaomiBodyUsesMaxCompletionTokensWithThinkingDisabled() = runBlocking {
        val captured = AtomicReference<Request>()
        val gateway = DirectAiGateway({ "test-provider-key" }, stubClient(captured, "{}"))

        gateway.invoke(
            "${AiGateway.DIRECT_BASE_URL}/v1/timeline/generate",
            JSONObject().put("modelProvider", "xiaomi").toString(),
        )

        val requestBody = capturedBody(captured)
        assertTrue("小米请求体应包含 max_completion_tokens", requestBody.contains("\"max_completion_tokens\":8192"))
        assertFalse("小米请求体不应包含 max_tokens", requestBody.contains("\"max_tokens\""))
        assertTrue(requestBody.contains("\"thinking\":{\"type\":\"disabled\"}"))
        assertTrue(requestBody.contains("\"response_format\":{\"type\":\"json_object\"}"))
        assertEquals("https://api.xiaomimimo.com/v1/chat/completions", captured.get()!!.url.toString())
    }

    @Test
    fun otherOpenAiProvidersKeepMaxTokensField() = runBlocking {
        val captured = AtomicReference<Request>()
        val gateway = DirectAiGateway({ "test-provider-key" }, stubClient(captured, "{}"))

        gateway.invoke(
            "${AiGateway.DIRECT_BASE_URL}/v1/agent/general",
            JSONObject().put("modelProvider", "glm").toString(),
        )

        val requestBody = capturedBody(captured)
        assertTrue("GLM 请求体应保留 max_tokens 字段", requestBody.contains("\"max_tokens\":2048"))
        assertFalse(requestBody.contains("max_completion_tokens"))
    }

    @Test
    fun pingRoutePassesUserMessageThroughWithoutJsonMode() = runBlocking {
        val captured = AtomicReference<Request>()
        val gateway = DirectAiGateway({ "test-provider-key" }, stubClient(captured, "正常"))

        val result = gateway.invoke(
            "${AiGateway.DIRECT_BASE_URL}/v1/ping",
            JSONObject().put("modelProvider", "xiaomi").put("messages", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", "连接测试"))).toString(),
        )

        val requestBody = capturedBody(captured)
        assertTrue(requestBody.contains("连接测试"))
        assertFalse("ping 不应要求 JSON 模式", requestBody.contains("response_format"))
        assertEquals("正常", JSONObject(result).optString("content"))
    }

    @Test
    fun networkFailureKeepsRootCauseInErrorMessage() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor {
            throw java.io.IOException("Unable to resolve host \"api.xiaomimimo.com\": No address associated with hostname")
        }).build()
        val gateway = AiGateway.create({ "test-provider-key" }, client)

        val http = gateway.post(
            "${AiGateway.DIRECT_BASE_URL}/v1/timeline/generate",
            null,
            AiGateway.body(JSONObject().put("modelProvider", "xiaomi").toString()),
        )

        assertFalse(http.isSuccessful)
        val errorText = requireNotNull(http.errorBody()).string()
        assertTrue("错误信息应包含 DNS 根因，实际：$errorText", errorText.contains("Unable to resolve host"))
    }

    @Test
    fun transientNetworkFailuresAreRetriedUntilSuccess() = runBlocking {
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            attempts++
            if (attempts < 3) throw java.io.IOException("Software caused connection abort")
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"choices":[{"message":{"content":"正常"}}]}""".toResponseBody())
                .build()
        }).build()
        val gateway = DirectAiGateway({ "test-provider-key" }, client, retryBackoffMs = listOf(1, 1))

        val result = gateway.invoke(
            "${AiGateway.DIRECT_BASE_URL}/v1/ping",
            JSONObject().put("modelProvider", "xiaomi").toString(),
        )

        assertEquals("网络瞬断后应重试成功", "正常", JSONObject(result).optString("content"))
        assertEquals(3, attempts)
    }

    @Test
    fun upstreamHttpErrorsAreNotRetried() = runBlocking {
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            attempts++
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .body("""{"error":{"message":"Invalid API Key"}}""".toResponseBody())
                .build()
        }).build()
        val gateway = DirectAiGateway({ "test-provider-key" }, client, retryBackoffMs = listOf(1, 1))

        val failure = runCatching {
            gateway.invoke(
                "${AiGateway.DIRECT_BASE_URL}/v1/ping",
                JSONObject().put("modelProvider", "xiaomi").toString(),
            )
        }.exceptionOrNull()

        assertTrue("应抛出上游错误", failure is DirectAiFailure)
        assertTrue((failure as java.io.IOException).message!!.contains("Invalid API Key"))
        assertEquals("上游已应答的 401 不应重试", 1, attempts)
    }

    @Test
    fun retriesExhaustedRethrowsOriginalNetworkError() = runBlocking {
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor(Interceptor {
            attempts++
            throw java.io.IOException("Software caused connection abort")
        }).build()
        val gateway = DirectAiGateway({ "test-provider-key" }, client, retryBackoffMs = listOf(1, 1))

        val failure = runCatching {
            gateway.invoke(
                "${AiGateway.DIRECT_BASE_URL}/v1/ping",
                JSONObject().put("modelProvider", "xiaomi").toString(),
            )
        }.exceptionOrNull()

        assertTrue(failure is java.io.IOException)
        assertTrue(failure!!.message!!.contains("Software caused connection abort"))
        assertEquals("初始 1 次 + 重试 2 次", 3, attempts)
    }

    private fun stubClient(captured: AtomicReference<Request>, content: String): OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        captured.set(chain.request())
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("""{"choices":[{"message":{"content":${JSONObject.quote(content)}}}]}""".toResponseBody())
            .build()
    }).build()

    private fun capturedBody(captured: AtomicReference<Request>): String {
        val request = requireNotNull(captured.get())
        return Buffer().use { buffer -> request.body!!.writeTo(buffer); buffer.readUtf8() }
    }
}
