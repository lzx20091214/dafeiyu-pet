package com.dafeiyu.pet.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/**
 * 麦克风采集：16kHz 单声道 PCM16，转 float [-1,1]。
 * 能量静音检测（VAD）放在这里，录音循环里用 chunk 判断。
 */
class AudioRecorder {

    companion object {
        const val SAMPLE_RATE = 16000
        const val CHUNK_SIZE = 1600          // 100ms
        const val ENERGY_THRESHOLD = 0.0005f
        const val SILENCE_TIMEOUT_MS = 1500L
        const val MAX_RECORD_MS = 15000L
    }

    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = maxOf(minBuf, CHUNK_SIZE * 4)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
        } catch (e: Exception) {
            android.util.Log.e("DaFeiYuRec", "AudioRecord create failed", e)
            null
        } ?: return
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            android.util.Log.e("DaFeiYuRec", "AudioRecord init failed")
            try {
                rec.release()
            } catch (_: Exception) {
            }
            return
        }
        record = rec
        try {
            rec.startRecording()
        } catch (e: Exception) {
            android.util.Log.e("DaFeiYuRec", "startRecording failed", e)
            stop()
        }
    }

    /** 一块音频的能量（RMS 平方），拿来判断是不是静音。 */
    fun energy(samples: FloatArray): Float {
        var sum = 0f
        for (s in samples) sum += s * s
        return if (samples.isEmpty()) 0f else sum / samples.size
    }

    /** 读一块 100ms 的音频；返回 null 表示没录到。 */
    fun readChunk(): FloatArray? {
        val rec = record ?: return null
        val shortBuf = ShortArray(CHUNK_SIZE)
        val n = try {
            rec.read(shortBuf, 0, shortBuf.size)
        } catch (e: Exception) {
            android.util.Log.e("DaFeiYuRec", "read failed", e)
            return null
        }
        if (n <= 0) return null
        val out = FloatArray(n)
        for (i in 0 until n) {
            out[i] = shortBuf[i] / 32768f
        }
        return out
    }

    fun stop() {
        try {
            record?.stop()
        } catch (_: Exception) {
        }
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
    }
}
