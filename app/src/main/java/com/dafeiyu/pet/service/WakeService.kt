package com.dafeiyu.pet.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.dafeiyu.pet.R
import com.dafeiyu.pet.audio.AudioRecorder
import com.dafeiyu.pet.engine.KeywordSpotterEngine
import com.dafeiyu.pet.engine.ModelNotReadyException
import com.dafeiyu.pet.ui.ChatActivity

/**
 * 常驻前台服务：一直听麦克风，KWS 命中「大肥鱼」就弹对话窗。
 * 录音在独立线程跑，避免阻塞主线程；命中后立刻停录，把麦克风让给对话窗的 ASR。
 */
class WakeService : Service() {

    companion object {
        const val ACTION_STOP = "com.dafeiyu.pet.STOP_WAKE"
        const val CHANNEL_ID = "dafeiyu_wake"
        const val NOTIFY_ID = 1001
        private const val TAG = "DaFeiYuWake"

        fun start(context: Context) {
            val intent = Intent(context, WakeService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }

    private val recorder = AudioRecorder()
    private var spotter: KeywordSpotterEngine? = null
    private var running = false
    private var thread: Thread? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Android 14 要求带 microphone 类型的前台服务必须先声明类型再 startForeground
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFY_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFY_ID, notification)
            }
        } catch (e: Exception) {
            // 没给通知/麦克风权限时别整个崩掉，停了自己算了
            Log.e(TAG, "startForeground failed", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!running) startListening()
        return START_STICKY
    }

    private fun startListening() {
        try {
            spotter = KeywordSpotterEngine(this)
        } catch (e: ModelNotReadyException) {
            Log.e(TAG, e.message ?: "model not ready")
            stopSelf()
            return
        } catch (e: Exception) {
            Log.e(TAG, "init kws failed", e)
            stopSelf()
            return
        }

        running = true
        recorder.start()

        thread = Thread {
            while (running) {
                val chunk = try {
                    recorder.readChunk()
                } catch (e: Throwable) {
                    // 后台线程里任何异常都不能让整个进程崩掉
                    Log.e(TAG, "read chunk failed", e)
                    null
                } ?: continue
                val hit = try {
                    spotter?.feed(chunk)
                } catch (e: Throwable) {
                    // 这里是后台线程，任何异常都必须捉住，否则整个进程直接崩
                    Log.e(TAG, "kws feed failed", e)
                    null
                }
                if (!hit.isNullOrBlank()) {
                    onWake()
                    break
                }
            }
        }.also { it.start() }
    }

    private fun onWake() {
        running = false
        recorder.stop()
        Log.i(TAG, "wake word hit, opening chat")
        val intent = Intent(this, ChatActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // 后台拉 Activity 被系统拦（没悬浮窗权限/被限制），别崩，提示一下
            Log.e(TAG, "startActivity failed", e)
            try {
                android.widget.Toast.makeText(
                    this,
                    "叫醒失败：请给「显示在其他应用上层」权限",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {
            }
        }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        try {
            thread?.interrupt()
        } catch (_: Exception) {
        }
        try {
            recorder.stop()
        } catch (_: Exception) {
        }
        try {
            spotter?.release()
        } catch (_: Exception) {
        }
        spotter = null
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_wake),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_wake_desc)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, ChatActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, WakeService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notify_title))
            .setContentText(getString(R.string.notify_text))
            .setSmallIcon(R.drawable.bg_floating_ball)
            .setContentIntent(pi)
            .addAction(0, getString(R.string.action_stop), stopPi)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
