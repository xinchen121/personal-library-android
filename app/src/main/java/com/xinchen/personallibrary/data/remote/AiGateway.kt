package com.xinchen.personallibrary.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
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
        fun create(): AiGateway {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .callTimeout(150, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl("https://localhost/")
                .client(client)
                .build()
                .create(AiGateway::class.java)
        }

        fun body(json: String): RequestBody = json.toRequestBody("application/json; charset=utf-8".toMediaType())
    }
}
