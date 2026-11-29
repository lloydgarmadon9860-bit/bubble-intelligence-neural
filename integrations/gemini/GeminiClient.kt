package com.bubble.intelligence

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class GeminiModel(val id: String, val title: String)
internal data class GeminiReply(val text: String, val model: String, val tokens: Int?)
internal data class Turn(val role: String, val text: String)
internal class GeminiHttpError(val status: Int) : IOException()

internal class GeminiClient {
    private val root = "https://generativelanguage.googleapis.com/v1beta/".toHttpUrl()
    private val http = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun models(key: String): List<GeminiModel> = withContext(Dispatchers.IO) {
        val result = linkedMapOf<String, GeminiModel>()
        val pageTokens = mutableSetOf<String>()
        var pageToken = ""
        do {
            val url = root.newBuilder().addPathSegment("models").addQueryParameter("pageSize", "1000")
            if (pageToken.isNotEmpty()) url.addQueryParameter("pageToken", pageToken)
            val json = execute(Request.Builder().url(url.build()).header("x-goog-api-key", key).build())
            val items = json.optJSONArray("models") ?: JSONArray()
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val methods = item.optJSONArray("supportedGenerationMethods") ?: continue
                val id = item.optString("name").removePrefix("models/")
                if (!id.startsWith("gemini-") || excluded.containsMatchIn(id)) continue
                if ((0 until methods.length()).any { methods.optString(it) == "generateContent" }) {
                    result[id] = GeminiModel(id, item.optString("displayName", id))
                }
            }
            pageToken = json.optString("nextPageToken")
        } while (pageToken.isNotEmpty() && pageTokens.add(pageToken))
        result.values.sortedBy { it.id }
    }

    suspend fun reply(key: String, model: String, history: List<Turn>, czech: Boolean): GeminiReply =
        withContext(Dispatchers.IO) {
            val contents = JSONArray()
            history.forEach { turn ->
                contents.put(JSONObject().put("role", turn.role).put("parts",
                    JSONArray().put(JSONObject().put("text", turn.text))))
            }
            val instruction = if (czech) "Odpovídej česky, pokud uživatel nepožádá jinak."
                else "Reply in English unless the user requests another language."
            val body = JSONObject().put("contents", contents)
                .put("systemInstruction", JSONObject().put("parts",
                    JSONArray().put(JSONObject().put("text", "You are Bubble, the assistant from Bubble Intelligence. $instruction"))))
                .put("generationConfig", JSONObject().put("maxOutputTokens", 2048))
            val url = root.newBuilder().addPathSegment("models").addPathSegment("$model:generateContent").build()
            val request = Request.Builder().url(url).header("x-goog-api-key", key)
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
            parseReply(execute(request), model)
        }

    private fun execute(request: Request): JSONObject = http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) throw GeminiHttpError(response.code)
        JSONObject(response.body?.string() ?: throw IOException("Empty response"))
    }

    companion object {
        private val excluded = Regex("image|audio|tts|live|embedding|robotics|thinking-exp|computer-use", RegexOption.IGNORE_CASE)

        fun select(models: List<GeminiModel>, think: Boolean): String? {
            val preferred = if (think) "pro" else "flash"
            return models.sortedWith(compareBy<GeminiModel> {
                if (it.id.contains(preferred)) 0 else 1
            }.thenBy {
                if (Regex("preview|experimental|exp-|latest|lite").containsMatchIn(it.id)) 1 else 0
            }.thenByDescending {
                Regex("gemini-(\\d+(?:\\.\\d+)?)").find(it.id)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            }).firstOrNull()?.id
        }

        fun parseReply(json: JSONObject, requestedModel: String): GeminiReply {
            val parts = json.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            val answer = (0 until parts.length()).mapNotNull { i ->
                val part = parts.optJSONObject(i)
                part?.takeUnless { it.optBoolean("thought") }?.optString("text")?.takeIf { it.isNotBlank() }
            }.joinToString("\n").trim()
            val usage = json.optJSONObject("usageMetadata")?.optInt("totalTokenCount", -1)?.takeIf { it >= 0 }
            return GeminiReply(answer, json.optString("modelVersion").ifBlank { requestedModel }, usage)
        }
    }
}
