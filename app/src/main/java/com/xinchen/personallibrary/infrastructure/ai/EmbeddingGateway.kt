package com.xinchen.personallibrary.infrastructure.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Url

interface EmbeddingGateway {
    @POST
    suspend fun createEmbeddings(@Url url: String, @Body body: RequestBody): ResponseBody

    companion object {
        fun create(): EmbeddingGateway = Retrofit.Builder()
            .baseUrl("https://localhost/")
            .build()
            .create(EmbeddingGateway::class.java)

        fun body(inputs: List<String>): RequestBody = JSONObject()
            .put("inputs", JSONArray(inputs))
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
    }
}
