package com.dafeiyu.pet.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** 一次更新检查的结果。 */
sealed class UpdateResult {
    data class HasUpdate(val version: String, val note: String, val url: String, val abi: String) : UpdateResult()
    data class UpToDate(val version: String) : UpdateResult()
    data class Failed(val reason: String) : UpdateResult()
}

/**
 * 应用内更新：去 GitHub Releases 最新一版里挑 assets 里的 arm64/armv7 APK 下载，然后拉起安装。
 * 仓库和 tag 前缀都可在设置里改，默认指向 lzx20091214/dafeiyu-pet。
 */
object UpdateManager {

    private const val TAG = "UpdateManager"

    private val RELEASE_API = "https://api.github.com/repos/lzx20091214/dafeiyu-pet/releases/latest"
    const val APK_MIME = "application/vnd.android.package-archive"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /** 当前 ABI，用来挑正确的 APK（assets 名字里带 arm64-v8a / armeabi-v7a）。 */
    fun currentAbi(): String {
        val abis = Build.SUPPORTED_ABIS
        return if (abis != null && abis.isNotEmpty()) abis[0] else "arm64-v8a"
    }

    private fun pickAsset(assets: List<String>, abi: String): String? {
        val want = if (abi.contains("v7a")) "v7a" else "arm64"
        return assets.firstOrNull { it.lowercase().contains(want) && it.endsWith(".apk") }
            ?: assets.firstOrNull { it.endsWith(".apk") }
    }

    /** 网络检查更新。结果不抛异常，统一包成 UpdateResult。 */
    suspend fun checkForUpdate(currentVersion: String): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(RELEASE_API)
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("User-Agent", "dafeiyu-pet")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateResult.Failed("更新服务器返回 ${resp.code}")
                }
                val root = JSONObject(resp.body?.string() ?: "")
                val tag = root.optString("tag_name").trim()
                val latest = tag.trimStart('v', 'V')
                val note = root.optString("body").ifBlank { root.optString("name") }
                val assets = root.optJSONArray("assets")
                val names = ArrayList<String>()
                val urls = HashMap<String, String>()
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val n = a.optString("name")
                        names.add(n)
                        urls[n] = a.optString("browser_download_url")
                    }
                }
                val picked = pickAsset(names, currentAbi())
                    ?: return@withContext UpdateResult.Failed("最新版里没找到 installable APK")
                if (compareVersion(latest, currentVersion) <= 0) {
                    return@withContext UpdateResult.UpToDate(currentVersion)
                }
                UpdateResult.HasUpdate(
                    version = latest,
                    note = note,
                    url = urls[picked] ?: "",
                    abi = picked
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "check failed: ${e.message}")
            UpdateResult.Failed("连不上更新服务器：${e.message ?: "网络错误"}")
        }
    }

    /** 下载 APK 到私有目录，返回文件。 */
    suspend fun downloadApk(context: Context, url: String, version: String): File? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, "updates").apply { mkdirs() }
                val outFile = File(dir, "dafeiyu-pet-$version.apk")
                val tmp = File(dir, "dafeiyu-pet-$version.apk.part")
                val req = Request.Builder().url(url).addHeader("User-Agent", "dafeiyu-pet").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    resp.body?.byteStream()?.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                if (tmp.length() <= 0L) return@withContext null
                if (outFile.exists()) outFile.delete()
                tmp.renameTo(outFile)
                outFile
            } catch (e: Exception) {
                Log.e(TAG, "download failed: ${e.message}")
                null
            }
        }

    /** 拉起系统安装器。8.0+ 需要「未知来源安装」权限。 */
    fun installApk(context: Context, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val i = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** 语义化版本比较：0.2.2 > 0.2.1。 */
    fun compareVersion(a: String, b: String): Int {
        val pa = a.split(".").mapNotNull { it.toIntOrNull() }
        val pb = b.split(".").mapNotNull { it.toIntOrNull() }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
