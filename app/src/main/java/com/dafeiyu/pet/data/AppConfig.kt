package com.dafeiyu.pet.data

import android.content.Context
import android.content.SharedPreferences

/** 全部配置都落在同一份 SharedPreferences 里，设置页改完立即生效。 */
data class AppConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiKey: String = "",
    val model: String = DEFAULT_MODEL,
    val chatPath: String = "/chat/completions",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val ttsUrl: String = "",
    val ttsKey: String = "",
    val wakeWord: String = DEFAULT_WAKE_WORD,
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://api.deepseek.com/v1"
        const val DEFAULT_MODEL = "deepseek-chat"
        const val DEFAULT_WAKE_WORD = "大肥鱼"
        const val DEFAULT_SYSTEM_PROMPT =
            "你叫大肥鱼，是个爱吐槽又心软的 QQ 女仆。回答要短、口语化，每句不超过 40 字。"
    }
}

/** 读写配置。文件名叫 dafeiyu_pet_config，别跟别处撞。 */
class ConfigStore(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(): AppConfig = AppConfig(
        baseUrl = sp.getString(KEY_BASE_URL, AppConfig.DEFAULT_BASE_URL) ?: AppConfig.DEFAULT_BASE_URL,
        apiKey = sp.getString(KEY_API_KEY, "") ?: "",
        model = sp.getString(KEY_MODEL, AppConfig.DEFAULT_MODEL) ?: AppConfig.DEFAULT_MODEL,
        chatPath = sp.getString(KEY_CHAT_PATH, "/chat/completions") ?: "/chat/completions",
        systemPrompt = sp.getString(KEY_SYSTEM_PROMPT, AppConfig.DEFAULT_SYSTEM_PROMPT)
            ?: AppConfig.DEFAULT_SYSTEM_PROMPT,
        ttsUrl = sp.getString(KEY_TTS_URL, "") ?: "",
        ttsKey = sp.getString(KEY_TTS_KEY, "") ?: "",
        wakeWord = sp.getString(KEY_WAKE_WORD, AppConfig.DEFAULT_WAKE_WORD)
            ?: AppConfig.DEFAULT_WAKE_WORD,
    )

    fun save(config: AppConfig) {
        sp.edit()
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .putString(KEY_CHAT_PATH, config.chatPath.trim().ifEmpty { "/chat/completions" })
            .putString(KEY_SYSTEM_PROMPT, config.systemPrompt)
            .putString(KEY_TTS_URL, config.ttsUrl.trim())
            .putString(KEY_TTS_KEY, config.ttsKey.trim())
            .putString(KEY_WAKE_WORD, config.wakeWord.trim().ifEmpty { AppConfig.DEFAULT_WAKE_WORD })
            .apply()
    }

    private companion object {
        const val FILE = "dafeiyu_pet_config"
        const val KEY_BASE_URL = "base_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_CHAT_PATH = "chat_path"
        const val KEY_SYSTEM_PROMPT = "system_prompt"
        const val KEY_TTS_URL = "tts_url"
        const val KEY_TTS_KEY = "tts_key"
        const val KEY_WAKE_WORD = "wake_word"
    }
}
