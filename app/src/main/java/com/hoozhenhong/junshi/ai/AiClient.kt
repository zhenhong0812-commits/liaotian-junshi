package com.hoozhenhong.junshi.ai

import android.util.Base64
import com.hoozhenhong.junshi.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class ChatMsg(val role: String, val text: String, val images: List<ByteArray> = emptyList()) // role = "user"/"assistant"

enum class AiError { NETWORK, TIMEOUT, RATE_LIMIT, QUOTA, AUTH, NO_KEY, BAD_OUTPUT, OTHER }

class AiException(val kind: AiError, message: String, val retryAfterSec: Int = 0) : Exception(message) {
    /** 给用户看的一句话 */
    fun friendly(): String = when (kind) {
        AiError.NETWORK -> "现在没网络，连上后按重试"
        AiError.TIMEOUT -> "军师想太久了，按重试再来一次"
        AiError.RATE_LIMIT -> "请求太密了，等几秒再试"
        AiError.QUOTA -> "今天的免费额度用完了，明天会恢复"
        AiError.AUTH -> "API key 不能用，去设置重新填"
        AiError.NO_KEY -> "还没填 API key，去设置填一下"
        AiError.BAD_OUTPUT -> "军师回得乱七八糟，按重试再来"
        AiError.OTHER -> "出错了：$message"
    }
}

/** 一个统一的接口，Groq 和 Claude 各实现一份 */
interface AiClient {
    suspend fun chat(system: String, messages: List<ChatMsg>, json: Boolean, maxTokens: Int = 1200): String
}

object Ai {
    fun client(prefs: Prefs): AiClient {
        val key = prefs.activeKey()
        if (key.isBlank()) throw AiException(AiError.NO_KEY, "no key")
        return if (prefs.provider == "claude") ClaudeClient(key, prefs.claudeModel)
        else GroqClient(key, prefs.groqTextModel, prefs.groqVisionModel, prefs)
    }

    /** 统一的重试：太密 → 等一下再试一次；格式错 → 再试一次 */
    suspend fun <T> withRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: AiException) {
            when (e.kind) {
                AiError.RATE_LIMIT -> { delay((e.retryAfterSec.coerceIn(1, 6)) * 1000L); block() }
                AiError.BAD_OUTPUT -> block()
                else -> throw e
            }
        }
    }

    /** 从 AI 回复里找出第一个 JSON 对象 */
    fun parseJson(text: String): JSONObject {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException(AiError.BAD_OUTPUT, "no json")
        return try { JSONObject(text.substring(start, end + 1)) } catch (e: Exception) {
            throw AiException(AiError.BAD_OUTPUT, "bad json")
        }
    }
}

internal object Http {
    fun post(url: String, headers: Map<String, String>, body: JSONObject, readTimeoutMs: Int): Pair<Int, Pair<String, Map<String, String>>> {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = readTimeoutMs
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val hdrs = conn.headerFields.filterKeys { it != null }.mapKeys { it.key.lowercase() }
                .mapValues { it.value.firstOrNull() ?: "" }
            return code to (text to hdrs)
        } catch (e: SocketTimeoutException) {
            throw AiException(AiError.TIMEOUT, "timeout")
        } catch (e: UnknownHostException) {
            throw AiException(AiError.NETWORK, "offline")
        } catch (e: IOException) {
            throw AiException(AiError.NETWORK, e.message ?: "io")
        } finally {
            conn.disconnect()
        }
    }

    fun errorMessage(body: String): String =
        runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrNull()?.ifBlank { null }
            ?: body.take(200)

    fun mapError(code: Int, body: String, headers: Map<String, String>): AiException {
        val msg = errorMessage(body)
        return when {
            code == 401 || code == 403 -> AiException(AiError.AUTH, msg)
            code == 429 -> {
                val daily = msg.contains("per day", true) || msg.contains("RPD") || msg.contains("TPD")
                if (daily) AiException(AiError.QUOTA, msg)
                else AiException(AiError.RATE_LIMIT, msg, headers["retry-after"]?.toDoubleOrNull()?.toInt() ?: 3)
            }
            code >= 500 -> AiException(AiError.OTHER, "服务器暂时出问题（$code）")
            else -> AiException(AiError.OTHER, msg)
        }
    }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
}

/** Groq：和 OpenAI 一样的接口 */
class GroqClient(
    private val key: String,
    private val textModel: String,
    private val visionModel: String,
    private val prefs: Prefs,
) : AiClient {

    override suspend fun chat(system: String, messages: List<ChatMsg>, json: Boolean, maxTokens: Int): String = withContext(Dispatchers.IO) {
        val hasImages = messages.any { it.images.isNotEmpty() }
        val model = if (hasImages) visionModel else textModel
        val arr = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        messages.forEach { m ->
            if (m.images.isEmpty()) {
                arr.put(JSONObject().put("role", m.role).put("content", m.text))
            } else {
                val parts = JSONArray().put(JSONObject().put("type", "text").put("text", m.text))
                m.images.forEach { img ->
                    parts.put(JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64," + Http.b64(img))))
                }
                arr.put(JSONObject().put("role", m.role).put("content", parts))
            }
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", arr)
            .put("max_completion_tokens", maxTokens)
            .put("temperature", 0.9)
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))
        if (model.startsWith("openai/gpt-oss")) {
            body.put("reasoning_effort", "low")
            body.put("include_reasoning", false)
        }
        val (code, rest) = Http.post(
            "https://api.groq.com/openai/v1/chat/completions",
            mapOf("authorization" to "Bearer $key"),
            body,
            readTimeoutMs = if (hasImages) 25_000 else 15_000,
        )
        val (text, headers) = rest
        headers["x-ratelimit-remaining-requests"]?.toIntOrNull()?.let { prefs.quotaRemaining = it }
        headers["x-ratelimit-limit-requests"]?.toIntOrNull()?.let { prefs.quotaLimit = it }
        if (code !in 200..299) throw Http.mapError(code, text, headers)
        val content = runCatching {
            JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
        }.getOrNull()
        if (content.isNullOrBlank()) throw AiException(AiError.BAD_OUTPUT, "empty")
        content.replace(Regex("(?s)<think>.*?</think>"), "").trim()
    }
}

/** Anthropic Claude */
class ClaudeClient(private val key: String, private val model: String) : AiClient {

    override suspend fun chat(system: String, messages: List<ChatMsg>, json: Boolean, maxTokens: Int): String = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        messages.forEach { m ->
            val parts = JSONArray()
            m.images.forEach { img ->
                parts.put(JSONObject().put("type", "image").put("source",
                    JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", Http.b64(img))))
            }
            parts.put(JSONObject().put("type", "text").put("text", m.text))
            arr.put(JSONObject().put("role", m.role).put("content", parts))
        }
        val sys = if (json) "$system\n\n只输出一个 JSON 对象，不要任何其他文字。" else system
        val body = JSONObject().put("model", model).put("max_tokens", maxTokens).put("system", sys).put("messages", arr)
        val (code, rest) = Http.post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body,
            readTimeoutMs = 30_000,
        )
        val (text, headers) = rest
        if (code !in 200..299) throw Http.mapError(code, text, headers)
        val content = runCatching {
            val c = JSONObject(text).getJSONArray("content")
            buildString { for (i in 0 until c.length()) { val p = c.getJSONObject(i); if (p.optString("type") == "text") append(p.optString("text")) } }
        }.getOrNull()
        if (content.isNullOrBlank()) throw AiException(AiError.BAD_OUTPUT, "empty")
        content.trim()
    }
}
