package com.dafeiyu.pet.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.dafeiyu.pet.BuildConfig
import com.dafeiyu.pet.R
import com.dafeiyu.pet.engine.ModelRegistry
import com.dafeiyu.pet.update.UpdateManager
import com.dafeiyu.pet.update.UpdateResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.dafeiyu.pet.service.FloatingBallService
import com.dafeiyu.pet.service.WakeService

class MainActivity : AppCompatActivity() {

    companion object {
        const val REQ_AUDIO = 101
        const val REQ_NOTIFY = 102
    }

    private lateinit var statusText: TextView
    private lateinit var hintText: TextView
    private lateinit var modelHint: TextView
    private lateinit var btnToggle: Button
    private lateinit var btnBall: Button
    private lateinit var btnSettings: Button
    private lateinit var btnModels: Button
    private lateinit var btnUpdate: Button

    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status_text)
        hintText = findViewById(R.id.hint_text)
        modelHint = findViewById(R.id.model_hint)
        btnToggle = findViewById(R.id.btn_toggle)
        btnBall = findViewById(R.id.btn_ball)
        btnSettings = findViewById(R.id.btn_settings)
        btnModels = findViewById(R.id.btn_models)
        btnUpdate = findViewById(R.id.btn_update)

        btnToggle.setOnClickListener { toggleListening() }
        btnBall.setOnClickListener { toggleBall() }
        btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        btnModels.setOnClickListener { askForModels() }
        btnUpdate.setOnClickListener { checkUpdate() }

        updateModelHint()
    }

    override fun onResume() {
        super.onResume()
        updateModelHint()
    }

    @SuppressLint("SetTextI18n")
    private fun updateModelHint() {
        val missing = ModelRegistry.missingAssets(this)
        modelHint.text = if (missing.isEmpty()) {
            "模型齐了，可以开始听～"
        } else {
            "还缺 ${missing.size} 个模型文件：${missing.first()}"
        }
    }

    private fun askForModels() {
        Toast.makeText(this, modelHint.text, Toast.LENGTH_LONG).show()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/k2-fsa/sherpa-onnx/releases"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun toggleListening() {
        if (listening) {
            WakeService.stop(this)
            listening = false
            statusText.setText(R.string.status_idle)
            btnToggle.setText(R.string.action_start)
            return
        }

        if (!hasAudioPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifyPermission()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
        }

        val missing = ModelRegistry.missingAssets(this)
        if (missing.isNotEmpty()) {
            Toast.makeText(this, "模型还不全：" + missing.first(), Toast.LENGTH_LONG).show()
            return
        }

        WakeService.start(this)
        listening = true
        statusText.setText(R.string.status_listening)
        btnToggle.setText(R.string.action_stop)
    }

    private fun toggleBall() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "先开一下悬浮窗权限", Toast.LENGTH_SHORT).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        FloatingBallService.start(this)
        Toast.makeText(this, "悬浮球出来了", Toast.LENGTH_SHORT).show()
    }

    @SuppressLint("SetTextI18n")
    private fun checkUpdate() {
        btnUpdate.isEnabled = false
        btnUpdate.setText("正在检查更新…")
        CoroutineScope(Dispatchers.Main).launch {
            val result = UpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)
            btnUpdate.isEnabled = true
            btnUpdate.setText("检查更新")
            when (result) {
                is UpdateResult.UpToDate -> {
                    Toast.makeText(
                        this@MainActivity,
                        "已经是最新版啦：${result.version}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is UpdateResult.Failed -> {
                    Toast.makeText(this@MainActivity, result.reason, Toast.LENGTH_LONG).show()
                }
                is UpdateResult.HasUpdate -> {
                    Toast.makeText(
                        this@MainActivity,
                        "发现新版 ${result.version}，开始下载…",
                        Toast.LENGTH_SHORT
                    ).show()
                    btnUpdate.isEnabled = false
                    btnUpdate.setText("下载中…")
                    val file = UpdateManager.downloadApk(
                        this@MainActivity, result.url, result.version
                    )
                    btnUpdate.isEnabled = true
                    btnUpdate.setText("检查更新")
                    if (file == null) {
                        Toast.makeText(
                            this@MainActivity,
                            "下载失败，检查网络再试一次",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        UpdateManager.installApk(this@MainActivity, file)
                    }
                }
            }
        }
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasNotifyPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                toggleListening()
            } else {
                Toast.makeText(this, "不给麦克风就听不懂啦", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
