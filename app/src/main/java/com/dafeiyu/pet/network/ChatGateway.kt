package com.dafeiyu.pet.network

import com.dafeiyu.pet.data.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 网关返回：文字回复 + 可选音频（网关直出音频时填后两个）。 */
data class GatewayResult(
    val text: String,
    val audioUrl: String? = null,
    val audioBase64: String? = null,
)

class GatewayException(message: String) : Exception(message)

/**
 * 网关抽象：换协议时只换实现类，上层不动。
 * 现在是标准 OpenAI 兼容 /chat/completions。
 */
interface ChatGateway {
    suspend fun chat(config: AppConfig, userText: String): GatewayResult
}

class OpenAiCompatibleGateway : ChatGateway {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun chat(config: AppConfig, userText: String): GatewayResult =
        withContext(Dispatchers.IO) {
            if (config.baseUrl.isBlank() || config.apiKey.isBlank() || config.model.isBlank()) {
                throw GatewayException("网关还没配好：请先在设置里填 Base URL、Token 和模型名")
            }

            val url = config.baseUrl.trimEnd('/') +
                "/" + config.chatPath.trim().trimStart('/')

            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", config.systemPrompt))
                put(JSONObject().put("role", "user").put("content", userText))
            }
            val body = JSONObject()
                .put("model", config.model)
                .put("messages", messages)
                .put("stream", false)
                .toString()
                .toRequestBody(jsonType)

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${config.apiKey}")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            val raw = try {
                client.newCall(request).execute().use { resp ->
                    val text = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) {
                        throw GatewayException("网关返回 ${resp.code}：${text.take(200)}")
                    }
                    text
                }
            } catch (e: GatewayException) {
                throw e
            } catch (e: Exception) {
                throw GatewayException("连不上网关：${e.message ?: "网络错误"}")
            }

            parseResponse(raw)
        }

    /** 优先 choices[0].message.content，兼容 reply / text，以及音频字段。 */
    private fun parseResponse(raw: String): GatewayResult {
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw GatewayException("网关返回里没解析出文字：${raw.take(200)}")
        }

        // 有些网关把音频直接塞在顶层或 choices[0] 里
        val audioBase64 = root.optString("audio_base64").ifBlank { null }
            ?: root.optString("audio").takeIf { it.length > 128 && !it.startsWith("{") && !it.startsWith("[") }
        val audioUrl = root.optString("audio_url").ifBlank { null }

        val content = try {
            root.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        } catch (e: Exception) {
            root.optString("reply").ifBlank { root.optString("text") }
        }

        if (content.isBlank()) {
            throw GatewayException("网关返回里没解析出文字：${raw.take(200)}")
        }
        return GatewayResult(text = content.trim(), audioUrl = audioUrl, audioBase64 = audioBase64)
    }
}
