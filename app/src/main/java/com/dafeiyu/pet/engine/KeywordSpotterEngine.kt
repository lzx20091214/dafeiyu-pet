package com.dafeiyu.pet.engine

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * 离线唤醒：Sherpa-ONNX KWS。
 * 16kHz 单声道 float 采样喂进来，命中 keywords.txt 里的词就回调。
 */
class KeywordSpotterEngine(context: Context) {

    companion object {
        const val SAMPLE_RATE = 16000
    }

    private val appContext = context.applicationContext
    private val paths = ModelRegistry.kwsAssets()
    private val spotter: KeywordSpotter
    private val stream: OnlineStream

    init {
        ModelRegistry.requireKwsAssets(appContext)

        val config = KeywordSpotterConfig(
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
            maxActivePaths = 4,
            keywordsFile = paths.keywords,
            keywordsScore = 1.5f,
            keywordsThreshold = 0.25f,
        )
        spotter = KeywordSpotter(assetManager = appContext.assets, config = config)
        // 空串表示用 keywordsFile 里的词
        stream = spotter.createStream("")
    }

    /** 喂一段音频，命中返回关键词，否则 null。 */
    fun feed(samples: FloatArray): String? {
        stream.acceptWaveform(samples, SAMPLE_RATE)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
        }
        val result = spotter.getResult(stream)
        val keyword = result.keyword
        if (keyword.isNotBlank()) {
            spotter.reset(stream)
            return keyword
        }
        return null
    }

    fun release() {
        try {
            spotter.release()
        } catch (_: Exception) {
        }
    }
}
