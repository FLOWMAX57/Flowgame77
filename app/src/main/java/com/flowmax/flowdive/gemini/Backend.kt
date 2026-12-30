package com.flowmax.flowdive.gemini

import com.flowmax.flowdive.data.Settings
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

val httpClient: OkHttpClient = OkHttpClient.Builder()
    .pingInterval(20, TimeUnit.SECONDS)
    .connectTimeout(15, TimeUnit.SECONDS)
    .build()

/** A single-use token plus the setup message the backend locked into it. */
data class LiveCredentials(val token: String, val setup: String)

class Backend(private val settings: Settings) {
    suspend fun health(): String = call(Request.Builder().url("${base()}/health")).let {
        "model=${it.optString("model")}"
    }

    suspend fun credentials(resumeHandle: String?): LiveCredentials {
        val body = JSONObject()
            .put("model", settings.model)
            .put("voice", settings.voice)
            .put("language", settings.language)
            .put("instructions", settings.instructions)
        resumeHandle?.let { body.put("resumeHandle", it) }
        val json = call(
            Request.Builder().url("${base()}/token")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
        )
        return LiveCredentials(json.getString("token"), json.getJSONObject("setup").toString())
    }

    private fun base(): String {
        val url = settings.backendUrl
        require(url.startsWith("https://") || url.startsWith("http://127.0.0.1")) {
            "اضبط رابط الخادم (https) أولاً / Set the backend URL first"
        }
        return url
    }

    private suspend fun call(builder: Request.Builder): JSONObject = withContext(Dispatchers.IO) {
        val request = builder.header("Authorization", "Bearer ${settings.appToken}").build()
        httpClient.newCall(request).execute().use { response ->
            val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${json.optString("error", response.message)}")
            }
            json
        }
    }
}
