package com.dafeiyu.pet.ui

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.dafeiyu.pet.R
import com.dafeiyu.pet.data.AppConfig
import com.dafeiyu.pet.data.ConfigStore
import com.dafeiyu.pet.engine.ModelRegistry

class SettingsActivity : AppCompatActivity() {

    private lateinit var store: ConfigStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        store = ConfigStore(this)
        val cfg = store.load()

        val etBaseUrl = findViewById<EditText>(R.id.et_base_url)
        val etApiKey = findViewById<EditText>(R.id.et_api_key)
        val etModel = findViewById<EditText>(R.id.et_model)
        val etPath = findViewById<EditText>(R.id.et_path)
        val etPrompt = findViewById<EditText>(R.id.et_system_prompt)
        val etTtsUrl = findViewById<EditText>(R.id.et_tts_url)
        val etTtsKey = findViewById<EditText>(R.id.et_tts_key)
        val etWakeWord = findViewById<EditText>(R.id.et_wake_word)
        val btnSave = findViewById<Button>(R.id.btn_save)
        val tvHint = findViewById<TextView>(R.id.tv_model_hint)

        etBaseUrl.setText(cfg.baseUrl)
        etApiKey.setText(cfg.apiKey)
        etModel.setText(cfg.model)
        etPath.setText(cfg.chatPath)
        etPrompt.setText(cfg.systemPrompt)
        etTtsUrl.setText(cfg.ttsUrl)
        etTtsKey.setText(cfg.ttsKey)
        etWakeWord.setText(cfg.wakeWord)

        val missing = ModelRegistry.missingAssets(this)
        tvHint.text = if (missing.isEmpty()) {
            "模型文件齐了 ✅"
        } else {
            "还缺模型：${missing.joinToString("、")}\n（构建时会自动注入；也可以手动放进 assets/models/）"
        }

        btnSave.setOnClickListener {
            val newCfg = AppConfig(
                baseUrl = etBaseUrl.text.toString(),
                apiKey = etApiKey.text.toString(),
                model = etModel.text.toString(),
                chatPath = etPath.text.toString(),
                systemPrompt = etPrompt.text.toString(),
                ttsUrl = etTtsUrl.text.toString(),
                ttsKey = etTtsKey.text.toString(),
                wakeWord = etWakeWord.text.toString(),
            )
            store.save(newCfg)
            Toast.makeText(this, R.string.toast_saved, Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
