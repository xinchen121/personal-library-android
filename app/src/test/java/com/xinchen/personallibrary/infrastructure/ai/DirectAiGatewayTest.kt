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
}
