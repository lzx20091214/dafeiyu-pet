package com.dafeiyu.pet.engine

import android.content.Context
import java.io.File

/** 模型路径常量。缺文件时抛 ModelNotReadyException，由界面提示用户去下载。 */
data class KwsModelPaths(
    val encoder: String,
    val decoder: String,
    val joiner: String,
    val tokens: String,
    val keywords: String,
)

data class AsrModelPaths(
    val encoder: String,
    val decoder: String,
    val joiner: String,
    val tokens: String,
)

class ModelNotReadyException(message: String) : Exception(message)

object ModelRegistry {

    private const val DIR_KWS = "models/kws"
    private const val DIR_ASR = "models/asr"

    private const val KWS_ENCODER = "encoder-epoch-12-avg-2-chunk-16-left-64.onnx"
    private const val KWS_DECODER = "decoder-epoch-12-avg-2-chunk-16-left-64.onnx"
    private const val KWS_JOINER = "joiner-epoch-12-avg-2-chunk-16-left-64.onnx"

    private const val ASR_ENCODER = "encoder-epoch-99-avg-1.onnx"
    private const val ASR_DECODER = "decoder-epoch-99-avg-1.onnx"
    private const val ASR_JOINER = "joiner-epoch-99-avg-1.onnx"

    // 文件落盘目录：优先 App 自己下载的（filesDir/models），其次 assets 内置的。
    // Sherpa-ONNX 的 newFromAsset 只认 assets 里的相对路径，所以两条路分开走。
    private const val EXT_DIR = "models"

    /** assets 里的路径，直接喂给 KeywordSpotter(assetManager, ...)。 */
    fun kwsAssets(): KwsModelPaths = KwsModelPaths(
        encoder = "$DIR_KWS/$KWS_ENCODER",
        decoder = "$DIR_KWS/$KWS_DECODER",
        joiner = "$DIR_KWS/$KWS_JOINER",
        tokens = "$DIR_KWS/tokens.txt",
        keywords = "$DIR_KWS/keywords.txt",
    )

    fun asrAssets(): AsrModelPaths = AsrModelPaths(
        encoder = "$DIR_ASR/$ASR_ENCODER",
        decoder = "$DIR_ASR/$ASR_DECODER",
        joiner = "$DIR_ASR/$ASR_JOINER",
        tokens = "$DIR_ASR/tokens.txt",
    )

    /** 检查 assets 里模型是否齐全；返回缺失的文件名列表。 */
    fun missingAssets(context: Context): List<String> {
        val kws = kwsAssets()
        val asr = asrAssets()
        val need = listOf(
            kws.encoder, kws.decoder, kws.joiner, kws.tokens, kws.keywords,
            asr.encoder, asr.decoder, asr.joiner, asr.tokens,
        )
        return need.filter { !assetExists(context, it) }
    }

    fun assetExists(context: Context, path: String): Boolean = try {
        context.assets.open(path).use { true }
    } catch (e: Exception) {
        false
    }

    /** App 自己下载的模型根目录。 */
    fun downloadedRoot(context: Context): File = File(context.filesDir, EXT_DIR)

    fun isDownloadedComplete(context: Context): Boolean {
        val root = downloadedRoot(context)
        val files = listOf(
            "$DIR_KWS/$KWS_ENCODER", "$DIR_KWS/$KWS_DECODER", "$DIR_KWS/$KWS_JOINER",
            "$DIR_KWS/tokens.txt", "$DIR_KWS/keywords.txt",
            "$DIR_ASR/$ASR_ENCODER", "$DIR_ASR/$ASR_DECODER", "$DIR_ASR/$ASR_JOINER",
            "$DIR_ASR/tokens.txt",
        )
        return files.all { File(root, it).isFile }
    }

    fun requireKwsAssets(context: Context) {
        val p = kwsAssets()
        val missing = listOf(p.encoder, p.decoder, p.joiner, p.tokens, p.keywords)
            .filter { !assetExists(context, it) }
        if (missing.isNotEmpty()) {
            throw ModelNotReadyException(
                "缺少唤醒词模型：请把 KWS 模型放到 assets/models/kws/ 下（详见 README 的模型放置说明）"
            )
        }
    }

    fun requireAsrAssets(context: Context) {
        val p = asrAssets()
        val missing = listOf(p.encoder, p.decoder, p.joiner, p.tokens)
            .filter { !assetExists(context, it) }
        if (missing.isNotEmpty()) {
            throw ModelNotReadyException(
                "缺少语音识别模型：请把 ASR 模型放到 assets/models/asr/ 下（详见 README 的模型放置说明）"
            )
        }
    }
}
