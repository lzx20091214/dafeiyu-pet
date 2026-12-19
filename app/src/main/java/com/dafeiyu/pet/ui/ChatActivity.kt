package com.dafeiyu.pet.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.dafeiyu.pet.R
import com.dafeiyu.pet.audio.AudioRecorder
import com.dafeiyu.pet.audio.TtsPlayer
import com.dafeiyu.pet.data.AppConfig
import com.dafeiyu.pet.data.ConfigStore
import com.dafeiyu.pet.engine.AsrEngine
import com.dafeiyu.pet.engine.ModelNotReadyException
import com.dafeiyu.pet.network.GatewayException
import com.dafeiyu.pet.network.OpenAiCompatibleGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 对话窗：唤醒后弹出，自动录音 → 识别 → 发网关 → 显示文字 → 朗读。
 * 全程在后台线程，主线程只更新 UI。
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvPartial: TextView
    private lateinit var tvReply: TextView
    private lateinit var btnStop: Button

    private val recorder = AudioRecorder()
    private val gateway = OpenAiCompatibleGateway()
    private var tts: TtsPlayer? = null
    private var asr: AsrEngine? = null
    private var config: AppConfig = AppConfig()

    @Volatile
    private var stopSpeech = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        // 让弹窗浮在锁屏/其他窗口之上，亮屏就能看见
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)

        tvStatus = findViewById(R.id.tv_status)
        tvPartial = findViewById(R.id.tv_partial)
        tvReply = findViewById(R.id.tv_reply)
        btnStop = findViewById(R.id.btn_stop)

        config = ConfigStore(this).load()
        tts = TtsPlayer(this)

        btnStop.setOnClickListener {
            stopSpeech = true
            tts?.stop()
            tvStatus.setText(R.string.chat_idle)
        }

        if (!hasAudioPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
            return
        }
        startFlow()
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startFlow()
            } else {
                tvStatus.text = "不给麦克风就听不懂啦"
            }
        }
    }

    private fun startFlow() {
        lifecycleScope.launch {
            try {
                val text = recordAndRecognize()
                if (text.isBlank()) {
                    tvStatus.text = "没听清，再说一遍？"
                    return@launch
                }
                tvPartial.text = text
                tvStatus.setText(R.string.chat_thinking)

                val result = gateway.chat(config, text)
                tvReply.text = result.text
                tvStatus.setText(R.string.chat_speaking)

                stopSpeech = false
                tts?.speak(config, result) {
                    runOnUiThread {
                        if (!stopSpeech) tvStatus.setText(R.string.chat_idle)
                    }
                }
            } catch (e: ModelNotReadyException) {
                tvStatus.text = e.message ?: "模型没准备好"
            } catch (e: GatewayException) {
                tvStatus.text = e.message ?: "网关出错了"
            } catch (e: Exception) {
                tvStatus.text = "出了点问题：${e.message ?: "未知错误"}"
            }
        }
    }

    /** 录音 + 离线识别，静音 1.5s 或录满 15s 自动收尾。 */
    private suspend fun recordAndRecognize(): String = withContext(Dispatchers.IO) {
        if (asr == null) asr = AsrEngine(this@ChatActivity)
        val engine = asr!!
        val stream = engine.newStream()

        tvStatus.post { tvStatus.setText(R.string.chat_listening) }
        recorder.start()

        var lastText = ""
        var silenceMs = 0L
        var totalMs = 0L
        val chunkMs = 100L

        try {
            while (totalMs < AudioRecorder.MAX_RECORD_MS && silenceMs < AudioRecorder.SILENCE_TIMEOUT_MS) {
                val chunk = recorder.readChunk() ?: continue
                totalMs += chunkMs
                val energy = recorder.energy(chunk)
                if (energy < AudioRecorder.ENERGY_THRESHOLD) {
                    silenceMs += chunkMs
                } else {
                    silenceMs = 0
                }
                val text = engine.feed(stream, chunk)
                if (text.isNotBlank() && text != lastText) {
                    lastText = text
                    tvPartial.post { tvPartial.text = text }
                }
            }
            val finalText = engine.finish(stream)
            if (finalText.isNotBlank()) finalText else lastText
        } finally {
            recorder.stop()
        }
    }

    override fun onDestroy() {
        stopSpeech = true
        recorder.stop()
        tts?.release()
        tts = null
        try {
            asr?.release()
        } catch (_: Exception) {
        }
        asr = null
        super.onDestroy()
    }

    private companion object {
        const val REQ_AUDIO = 201
    }
}
