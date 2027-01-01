package com.saldoclaro.data.assistant

import android.util.Base64
import com.saldoclaro.domain.assistant.AssistantConnection
import com.saldoclaro.domain.assistant.AssistantError
import com.saldoclaro.domain.assistant.AssistantException
import com.saldoclaro.domain.assistant.AssistantService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

internal class AssistantTransport(
    private val service: AssistantService,
    private val connection: AssistantConnection,
    private val credential: () -> String?,
) {
    suspend fun complete(
        system: String, text: String, jpeg: ByteArray? = null, structuredReduction: Boolean = false,
        completionTokens: Int = 1024, readTimeoutMillis: Int = 18_000,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (!connection.available()) throw AssistantException(AssistantError.OFFLINE)
        val apiKey = try { credential() } catch (_: Exception) { null }
        if (apiKey.isNullOrBlank()) throw AssistantException(AssistantError.CREDENTIAL)
        val image = jpeg?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        val endpoint = when (service) {
            AssistantService.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            AssistantService.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent"
        }
        val call = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = readTimeoutMillis
            instanceFollowRedirects = false
            useCaches = false
            doOutput = true
            when (service) {
                AssistantService.GROQ -> setRequestProperty("Authorization", "Bearer $apiKey")
                AssistantService.GEMINI -> setRequestProperty("x-goog-api-key", apiKey)
            }
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            val body = when (service) {
                AssistantService.GROQ -> groqRequest(system, text, image, structuredReduction, completionTokens)
                AssistantService.GEMINI -> geminiRequest(system, text, image, structuredReduction, completionTokens)
            }
            call.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = call.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                val reason = when (service) {
                    AssistantService.GROQ -> groqError(status, errorBody(call, status)?.let(::groqErrorCode))
                    AssistantService.GEMINI -> geminiError(status, errorBody(call, status))
                }
                throw AssistantException(reason)
            }

            val response = call.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(2048)
                buildString {
                    while (true) {
                        val size = reader.read(buffer)
                        if (size < 0) break
                        if (length + size > 64_000) throw AssistantException(AssistantError.INVALID_RESPONSE)
                        append(buffer, 0, size)
                    }
                }
            }
            val json = JSONObject(response)
            when (service) {
                AssistantService.GROQ -> decodeGroqCompletion(json.getJSONArray("choices").getJSONObject(0))
                AssistantService.GEMINI -> decodeGeminiCompletion(json)
            }
        } catch (_: JSONException) {
            throw AssistantException(AssistantError.INVALID_RESPONSE)
        } catch (_: SocketTimeoutException) {
            throw AssistantException(AssistantError.TIMEOUT)
        } catch (_: IOException) {
            throw AssistantException(if (connection.available()) AssistantError.UNAVAILABLE else AssistantError.OFFLINE)
        } finally {
            call.disconnect()
        }
    }

    private fun errorBody(call: HttpURLConnection, status: Int): String? {
        if (status != 400 && status != 422) return null
        return call.errorStream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            val buffer = CharArray(16_384)
            var length = 0
            while (length < buffer.size) {
                val read = reader.read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
            String(buffer, 0, length)
        }
    }

    private fun groqRequest(
        system: String, text: String, image: String?, structuredReduction: Boolean, completionTokens: Int,
    ): JSONObject {
        val content: Any = if (image == null) text else JSONArray()
            .put(JSONObject().put("type", "text").put("text", text))
            .put(JSONObject().put("type", "image_url")
                .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$image")))
        return JSONObject()
            .put("model", if (image == null) "openai/gpt-oss-20b" else "qwen/qwen3.8-27b")
            .put("reasoning_effort", if (image == null) "low" else "none")
            .put("max_completion_tokens", completionTokens)
            .put("response_format", if (structuredReduction) reductionResponseFormat() else JSONObject().put("type", "json_object"))
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", content)))
    }
}
