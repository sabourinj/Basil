package com.basil.grocyscanner.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Pictures from Gemini's image models: a meal idea's dish, for its meal plan entry.
 * Uses the REST API directly, as the Android SDK Basil uses has no image output.
 */
object GeminiImages {
    // Used when the model list can't be read. Google renames these often, so the list,
    // not this, is what normally decides.
    const val FALLBACK_MODEL = "gemini-3.1-flash-image"

    // Longest side of the picture kept in Grocy, and its JPEG quality
    private const val MAX_SIDE_PX = 768
    private const val JPEG_QUALITY = 85

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val VERSION = Regex("""gemini-(\d+(?:\.\d+)?)""")
    private val modelLock = Mutex()
    private var cachedModel: String? = null

    /** A photo of [dish] ([summary] says what's in it), as a JPEG. Throws when Gemini can't draw it. */
    suspend fun drawDish(apiKey: String, dish: String, summary: String): ByteArray = withContext(Dispatchers.IO) {
        val prompt = buildString {
            append("A realistic, appetizing photograph of a home-cooked dish: ").append(dish).append(". ")
            if (summary.isNotBlank()) append(summary.trim()).append(' ')
            append("Plated on a simple plate on a kitchen table, soft natural light, seen from slightly above. ")
            append("Square framing. No text, labels, logos, hands or people.")
        }
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
        val model = imageModel(apiKey)
        // Key in a header, not the URL, so it never shows up in logs
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val reply = client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()
                throw IOException(message ?: "HTTP ${response.code}")
            }
            text
        }
        val imageBase64 = findImageData(JSONObject(reply)) ?: throw IOException("Gemini sent no picture")
        shrinkToJpeg(Base64.decode(imageBase64, Base64.DEFAULT))
    }

    private fun findImageData(reply: JSONObject): String? {
        val candidates = reply.optJSONArray("candidates") ?: return null
        for (c in 0 until candidates.length()) {
            val parts = candidates.optJSONObject(c)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
            for (p in 0 until parts.length()) {
                val inline = parts.optJSONObject(p)?.let { it.optJSONObject("inlineData") ?: it.optJSONObject("inline_data") }
                val data = inline?.optString("data").orEmpty()
                if (data.isNotEmpty()) return data
            }
        }
        return null
    }

    private fun shrinkToJpeg(bytes: ByteArray): ByteArray {
        val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Unreadable picture")
        val scale = MAX_SIDE_PX.toFloat() / maxOf(original.width, original.height)
        val sized = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, (original.width * scale).toInt(), (original.height * scale).toInt(), true)
        } else {
            original
        }
        return ByteArrayOutputStream().use { out ->
            sized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    /**
     * The newest Flash image model this key can use, stable before preview, read once from
     * Gemini's model list.
     */
    private suspend fun imageModel(apiKey: String): String = modelLock.withLock {
        cachedModel?.let { return it }
        val picked = runCatching {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000")
                .header("x-goog-api-key", apiKey)
                .build()
            val text = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body?.string().orEmpty()
            }
            val models = JSONObject(text).optJSONArray("models") ?: JSONArray()
            (0 until models.length())
                .map { models.getJSONObject(it) }
                .filter { m ->
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    methods != null && (0 until methods.length()).any { methods.getString(it) == "generateContent" }
                }
                .map { it.optString("name").removePrefix("models/") }
                .filter { id -> id.startsWith("gemini-") && "flash" in id && "image" in id }
                .sortedWith(
                    compareBy<String> { "preview" in it || "exp" in it }
                        .thenByDescending { versionPart(it, 0) }
                        .thenByDescending { versionPart(it, 1) }
                        .thenBy { it.length },
                )
                .firstOrNull()
        }.getOrNull()
        (picked ?: FALLBACK_MODEL).also { if (picked != null) cachedModel = it }
    }

    private fun versionPart(id: String, index: Int): Int =
        VERSION.find(id)?.groupValues?.get(1)?.split(".")?.getOrNull(index)?.toIntOrNull() ?: 0
}
