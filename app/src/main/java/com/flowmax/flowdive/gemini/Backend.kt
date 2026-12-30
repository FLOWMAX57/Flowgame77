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
data class LiveCredentials(val token: String, val setup: String, val direct: Boolean = false)

class Backend(private val settings: Settings) {
    private val direct get() = settings.geminiKey.isNotEmpty()

    /** Throws with a readable message if the key or server does not work. */
    suspend fun test(): String {
        if (!direct) {
            val health = call(Request.Builder().url("${base()}/health"))
            credentials(null)
            return "model=${health.optString("model")}"
        }
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/${settings.model}")
                .header("x-goog-api-key", settings.geminiKey)
                .build()
            httpClient.newCall(request).execute().use {
                if (!it.isSuccessful) throw IOException("HTTP ${it.code}: تحقق من المفتاح واسم النموذج")
            }
        }
        return "model=${settings.model}"
    }

    suspend fun credentials(resumeHandle: String?): LiveCredentials {
        if (direct) {
            val setup = LiveSetup.build(
                settings.model, settings.voice, settings.language, settings.instructions, resumeHandle,
            )
            return LiveCredentials(settings.geminiKey, setup, direct = true)
        }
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
            "أدخل مفتاح Gemini من إعدادات المفتاح أولاً / Add your Gemini key first"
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
