package com.flowmax.flowdive.gemini

import org.json.JSONObject

/** Messages of the Live API BidiGenerateContent WebSocket. */
sealed interface LiveEvent {
    data object Ready : LiveEvent
    data class Audio(val base64: String) : LiveEvent
    data class UserText(val text: String) : LiveEvent
    data class ModelText(val text: String) : LiveEvent
    data object Interrupted : LiveEvent
    data object TurnComplete : LiveEvent
    data class ToolCall(val id: String, val name: String, val args: Map<String, String>) : LiveEvent
    data class ResumeHandle(val handle: String) : LiveEvent
    data object GoAway : LiveEvent
    data class Closed(val reason: String) : LiveEvent
}

object Protocol {
    fun parse(raw: String): List<LiveEvent> {
        val json = JSONObject(raw)
        val events = mutableListOf<LiveEvent>()
        if (json.has("setupComplete")) events += LiveEvent.Ready
        json.optJSONObject("serverContent")?.let { content ->
            if (content.optBoolean("interrupted")) events += LiveEvent.Interrupted
            content.optJSONObject("inputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }?.let { events += LiveEvent.UserText(it) }
            content.optJSONObject("outputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }?.let { events += LiveEvent.ModelText(it) }
            val parts = content.optJSONObject("modelTurn")?.optJSONArray("parts")
            for (i in 0 until (parts?.length() ?: 0)) {
                parts!!.getJSONObject(i).optJSONObject("inlineData")?.optString("data")
                    ?.takeIf { it.isNotEmpty() }?.let { events += LiveEvent.Audio(it) }
            }
            if (content.optBoolean("turnComplete")) events += LiveEvent.TurnComplete
        }
        json.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            for (i in 0 until calls.length()) {
                val call = calls.getJSONObject(i)
                val args = call.optJSONObject("args") ?: JSONObject()
                events += LiveEvent.ToolCall(
                    call.optString("id"),
                    call.optString("name"),
                    args.keys().asSequence().associateWith { args.get(it).toString() },
                )
            }
        }
        json.optJSONObject("sessionResumptionUpdate")?.let {
            if (it.optBoolean("resumable") && it.optString("newHandle").isNotEmpty()) {
                events += LiveEvent.ResumeHandle(it.getString("newHandle"))
            }
        }
        if (json.has("goAway")) events += LiveEvent.GoAway
        return events
    }

    fun audio(base64: String) = realtime("audio", base64, "audio/pcm;rate=16000")

    fun image(base64: String) = realtime("video", base64, "image/jpeg")

    private fun realtime(kind: String, data: String, mime: String): String = JSONObject()
        .put("realtimeInput", JSONObject().put(kind, JSONObject().put("data", data).put("mimeType", mime)))
        .toString()

    fun text(text: String): String =
        JSONObject().put("realtimeInput", JSONObject().put("text", text)).toString()

    fun toolResponse(id: String, name: String, status: String, detail: String): String = JSONObject()
        .put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                org.json.JSONArray().put(
                    JSONObject().put("id", id).put("name", name)
                        .put("response", JSONObject().put("status", status).put("detail", detail))
                )
            )
        )
        .toString()
}
