package com.example.wyra

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object WyraAiClient {

    // Mee API key ikkada pettukondi (production lo BuildConfig / backend proxy vaadandi)
    private const val API_KEY = "YOUR_API_KEY_HERE"
    private const val MODEL_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$API_KEY"

    private const val TENGLISH_SYSTEM_PROMPT =
        "Nuvvu Wyra ane helpful AI assistant. Prathi reply ki natural Telugu-English mix (Tenglish) lo, clear ga, short ga mariyu friendly ga answer ivvu."

    suspend fun askTenglishDoubt(question: String): String = withContext(Dispatchers.IO) {
        if (API_KEY == "YOUR_API_KEY_HERE") {
            return@withContext "Meeru '$question' gurinchi adigaru. WyraAiClient lo API key set chesthe nenu ippude clear ga answer isthanu!"
        }
        callGemini(prompt = "$TENGLISH_SYSTEM_PROMPT\n\nUser doubt: $question", frame = null)
    }

    suspend fun answerFromScreen(frame: Bitmap?, userPrompt: String): String = withContext(Dispatchers.IO) {
        if (frame == null) {
            return@withContext "Screen frame dorakaledu. Mundu 'Enable Screen Share Answer' tap chesi permission ivvandi."
        }
        if (API_KEY == "YOUR_API_KEY_HERE") {
            return@withContext "Screen capture ayyindi, kani API key set cheyyaledu. API key add cheste ee screen lo unna question ki answer chepthanu!"
        }
        callGemini(
            prompt = "$TENGLISH_SYSTEM_PROMPT\n\nScreen lo unna question/content chusi ee command ki answer cheppu: $userPrompt",
            frame = frame
        )
    }

    private fun callGemini(prompt: String, frame: Bitmap?): String {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (frame != null) {
                val stream = ByteArrayOutputStream()
                frame.compress(Bitmap.CompressFormat.JPEG, 75, stream)
                val base64Image = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", base64Image)
                    )
                )
            }
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        }

        val url = URL(MODEL_ENDPOINT)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }

        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates") ?: return "Reply parse avvaledu."
        val firstPart = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
        return firstPart?.optString("text")?.trim().orEmpty().ifBlank {
            "Answer generate avvaledu, malli try cheyyandi."
        }
    }
}
