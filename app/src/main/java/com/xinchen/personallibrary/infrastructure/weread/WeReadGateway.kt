package com.xinchen.personallibrary.infrastructure.weread

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface WeReadGateway {
    @POST("api/agent/gateway")
    suspend fun call(@Header("Authorization") authorization: String, @Body body: RequestBody): ResponseBody

    companion object {
        const val SKILL_VERSION = "1.0.4"
        fun create(): WeReadGateway = Retrofit.Builder().baseUrl("https://i.weread.qq.com/").build().create(WeReadGateway::class.java)
        fun body(apiName: String, fields: Map<String, Any?> = emptyMap()): RequestBody {
            val json = JSONObject().put("api_name", apiName).put("skill_version", SKILL_VERSION)
            fields.forEach { (key, value) -> json.put(key, value) }
            return json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        }
    }
}
