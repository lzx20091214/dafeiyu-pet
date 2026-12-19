package com.dafeiyu.pet.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.util.Log
import com.dafeiyu.pet.data.AppConfig
import com.dafeiyu.pet.network.GatewayResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 三级兜底：
 * 1) 网关返回的音频（url 或 base64）
 * 2) 在线 TTS（设置里填了地址才用）
 * 3) 系统 TTS
 */
class TtsPlayer(private val context: Context) {

    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** 播报一条回复。onDone 在播放结束（或失败）时回调。 */
    suspend fun speak(config: AppConfig, result: GatewayResult, onDone: () -> Unit = {}) {
        // 1) 网关自带音频
        val gatewayAudio = result.audioBase64?.let { base64ToFile(it) }
            ?: result.audioUrl?.let { urlToFile(it) }
        if (gatewayAudio != null) {
            playFile(gatewayAudio, onDone)
            return
        }

        // 2) 在线 TTS
        val online = if (config.ttsUrl.isNotBlank()) fetchOnlineTts(config, result.text) else null
        if (online != null) {
            playFile(online, onDone)
            return
        }

        // 3) 系统 TTS
        speakSystem(result.text, onDone)
    }

    private suspend fun base64ToFile(b64: String): File? = withContext(Dispatchers.IO) {
        try {
            val data = Base64.decode(b64, Base64.DEFAULT)
            val f = File(appContext.cacheDir, "tts_gateway_${System.currentTimeMillis()}.mp3")
            f.writeBytes(data)
            f
        } catch (e: Exception) {
            Log.w(TAG, "base64 decode failed", e)
            null
        }
    }

    private suspend fun urlToFile(url: String): File? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val f = File(appContext.cacheDir, "tts_gateway_${System.currentTimeMillis()}.mp3")
                resp.body?.byteStream()?.use { input -> f.outputStream().use { input.copyTo(it) } }
                f
            }
        } catch (e: Exception) {
            Log.w(TAG, "audio url fetch failed", e)
            null
        }
    }

    private suspend fun fetchOnlineTts(config: AppConfig, text: String): File? = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("text", text).toString().toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url(config.ttsUrl)
                .addHeader("Authorization", "Bearer ${config.ttsKey}")
                .post(body)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val contentType = resp.header("Content-Type") ?: ""
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (contentType.contains("application/json") || bytes.isEmpty()) {
                    // 有些服务返回 JSON：{"audio": "<base64>"}
                    try {
                        val json = JSONObject(String(bytes))
                        val b64 = json.optString("audio").ifBlank { json.optString("audio_base64") }
                        if (b64.isBlank()) return@withContext null
                        val f = File(appContext.cacheDir, "tts_online_${System.currentTimeMillis()}.mp3")
                        f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                        return@withContext f
                    } catch (e: Exception) {
                        return@withContext null
                    }
                }
                val f = File(appContext.cacheDir, "tts_online_${System.currentTimeMillis()}.mp3")
                f.writeBytes(bytes)
                f
            }
        } catch (e: Exception) {
            Log.w(TAG, "online tts failed", e)
            null
        }
    }

    private fun playFile(file: File, onDone: () -> Unit) {
        try {
            player?.release()
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                it.release()
                if (player === it) player = null
                onDone()
            }
            mp.setOnErrorListener { _, _, _ ->
                if (player === mp) player = null
                onDone()
                true
            }
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            Log.w(TAG, "play file failed", e)
            speakSystem(file.name, onDone)
        }
    }

    private fun speakSystem(text: String, onDone: () -> Unit) {
        var called = false
        val callback = {
            if (!called) {
                called = true
                onDone()
            }
        }
        val engine = tts
        if (engine != null) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dafeiyu")
            callback()
            return
        }
        val t = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.CHINA
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dafeiyu")
                callback()
            } else {
                callback()
            }
        }
        tts = t
    }

    fun stop() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    private companion object {
        const val TAG = "DaFeiYuTts"
    }
}
