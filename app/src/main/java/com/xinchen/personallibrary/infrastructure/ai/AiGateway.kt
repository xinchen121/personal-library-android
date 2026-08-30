package com.xinchen.personallibrary.infrastructure.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.ResponseBody
import okio.Buffer
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface AiGateway {
    @POST
    suspend fun post(@Url url: String, @Header("Authorization") authorization: String?, @Body body: RequestBody): Response<ResponseBody>

    companion object {
        const val DIRECT_BASE_URL = "app://xinchen-direct-ai"

        fun create(
            apiKeyForProvider: (String) -> String? = { null },
            client: OkHttpClient = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(240, TimeUnit.SECONDS)
                .callTimeout(270, TimeUnit.SECONDS)
                .build(),
        ): AiGateway {
            val remote = Retrofit.Builder()
                .baseUrl("https://localhost/")
                .client(client)
                .build()
                .create(AiGateway::class.java)
            val direct = DirectAiGateway(apiKeyForProvider, client)
            return object : AiGateway {
                override suspend fun post(url: String, authorization: String?, body: RequestBody): Response<ResponseBody> {
                    if (!url.startsWith(DIRECT_BASE_URL)) return remote.post(url, authorization, body)
                    val payload = Buffer().use { buffer -> body.writeTo(buffer); buffer.readUtf8() }
                    return runCatching { direct.invoke(url, payload) }
                        .fold(
                            onSuccess = { raw -> Response.success(raw.toResponseBody("application/json; charset=utf-8".toMediaType())) },
                            onFailure = { error ->
                                val failure = error as? DirectAiFailure
                                val status = failure?.statusCode?.takeIf { it in 400..599 } ?: 400
                                // 网络层异常（DNS 解析失败、超时、SSL 等）必须带上根因，否则真机上无法排查
                                val message = failure?.message ?: "手机直连 AI 失败：${describeNetworkFailure(error)}"
                                Response.error(status, "{\"error\":{\"message\":${org.json.JSONObject.quote(message)}}}".toResponseBody("application/json; charset=utf-8".toMediaType()))
                            },
                        )
                }
            }
        }

        fun body(json: String): RequestBody = json.toRequestBody("application/json; charset=utf-8".toMediaType())

        /** 把系统 socket 报错翻译成用户能行动的中文；原始英文保留在括号里供排查。走到这里说明已自动重试仍失败。 */
        private fun describeNetworkFailure(error: Throwable): String {
            val raw = error.message ?: error.javaClass.simpleName
            val friendly = when {
                raw.contains("connection abort", ignoreCase = true) || raw.contains("ECONNABORTED", ignoreCase = true) ->
                    "连接被手机系统中断（生成期间网络切换或省电限制最常见）"
                raw.contains("Unable to resolve host", ignoreCase = true) -> "无法解析服务器地址（请检查手机网络）"
                raw.contains("Connection reset", ignoreCase = true) -> "连接被重置（网络不稳定）"
                raw.contains("timeout", ignoreCase = true) -> "请求超时"
                else -> raw
            }
            return "$friendly [已自动重试仍失败：$raw]"
        }
    }
}
