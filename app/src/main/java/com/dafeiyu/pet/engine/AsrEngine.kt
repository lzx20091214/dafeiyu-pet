package com.dafeiyu.pet.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * 离线识别：Sherpa-ONNX 流式 ASR（zipformer zh 14M）。
 * 唤醒后边录边喂，静音判定交给外面的 AudioRecorder。
 */
class AsrEngine(context: Context) {

    companion object {
        const val SAMPLE_RATE = 16000
    }

    private val appContext = context.applicationContext
    private val paths = ModelRegistry.asrAssets()
    private val recognizer: OnlineRecognizer

    init {
        ModelRegistry.requireAsrAssets(appContext)

        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = paths.encoder,
                    decoder = paths.decoder,
                    joiner = paths.joiner,
                ),
                tokens = paths.tokens,
                numThreads = 2,
                modelType = "zipformer2",
            ),
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(mustContainNonSilence = false, minTrailingSilence = 1.5f, minUtteranceLength = 0f),
                rule2 = EndpointRule(mustContainNonSilence = true, minTrailingSilence = 1.0f, minUtteranceLength = 0f),
                rule3 = EndpointRule(mustContainNonSilence = false, minTrailingSilence = 30f, minUtteranceLength = 20f),
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search",
        )
        recognizer = OnlineRecognizer(assetManager = appContext.assets, config = config)
    }

    fun newStream(): OnlineStream = recognizer.createStream("")

    /** 喂音频并返回当前已识别的文字（增量）。 */
    fun feed(stream: OnlineStream, samples: FloatArray): String {
        stream.acceptWaveform(samples, SAMPLE_RATE)
        while (recognizer.isReady(stream)) {
            recognizer.decode(stream)
        }
        return recognizer.getResult(stream).text
    }

    /** 语音结束，收尾拿最终结果。 */
    fun finish(stream: OnlineStream): String {
        stream.inputFinished()
        while (recognizer.isReady(stream)) {
            recognizer.decode(stream)
        }
        val text = recognizer.getResult(stream).text
        try {
            stream.release()
        } catch (_: Exception) {
        }
        return text
    }

    fun release() {
        try {
            recognizer.release()
        } catch (_: Exception) {
        }
    }
}
