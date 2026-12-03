package com.changebg.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.changebg.ChangeBg
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 模型规格。体积/许可与 PC 端 README 一致：
 *  - 快速档 u2netp：4.4MB，随 APK 打包，秒级
 *  - 均衡档 birefnet-lite：214MB，按需下载（MIT）
 *  - 高清档 birefnet：930MB，按需下载（MIT）
 */
enum class ModelKind(
    val id: String,
    val title: String,
    val desc: String,
    val assetName: String?,
    val downloadUrl: String?,
    val approxSize: String,
) {
    FAST(
        id = "u2netp",
        title = "快速档 U2Netp",
        desc = "4.4 MB · 秒级 · 简单背景",
        assetName = "models/u2netp.onnx",
        downloadUrl = null,
        approxSize = "4.4 MB",
    ),
    BALANCED(
        id = "birefnet-lite",
        title = "均衡档 BiRefNet-lite",
        desc = "214 MB · 已下载",
        assetName = null,
        downloadUrl = "https://hf-mirror.com/onnx-community/BiRefNet_lite-ONNX/resolve/main/onnx/model.onnx",
        approxSize = "214 MB",
    ),
    QUALITY(
        id = "birefnet",
        title = "高清档 BiRefNet",
        desc = "930 MB · 复杂背景发丝最佳",
        assetName = null,
        downloadUrl = "https://hf-mirror.com/onnx-community/BiRefNet-ONNX/resolve/main/onnx/model.onnx",
        approxSize = "930 MB",
    )
}

/** 抠图引擎：Rust change-bg 的动态库 + ONNX Runtime，全程本地推理。 */
object Engine {

    @Volatile
    private var ready = false
    private var lastError: String? = null

    fun isReady() = ready
    fun error() = lastError

    /** 初始化 ONNX Runtime（libonnxruntime.so 由 jniLibs 提供）。 */
    @Synchronized
    fun init(context: Context): Boolean {
        if (ready) return true
        return try {
            val ort = File(context.applicationInfo.nativeLibraryDir, "libonnxruntime.so").absolutePath
            android.util.Log.i("CherryCut", "init: nativeLibDir=${context.applicationInfo.nativeLibraryDir}")
            ready = ChangeBg.init(context.applicationInfo.nativeLibraryDir)
            android.util.Log.i("CherryCut", "init result=$ready")
            if (!ready) lastError = "ONNX Runtime 初始化失败：$ort"
            ready
        } catch (t: Throwable) {
            android.util.Log.e("CherryCut", "init crashed", t)
            lastError = t.message
            false
        }
    }

    fun modelsDir(context: Context): File =
        File(context.filesDir, "models").apply { mkdirs() }

    /** 返回模型文件的绝对路径；快速档从 assets 释放，其余读取已下载文件。 */
    fun modelPath(context: Context, kind: ModelKind): File? {
        val out = File(modelsDir(context), "${kind.id}.onnx")
        if (out.exists() && out.length() > 1024 * 1024) return out
        val asset = kind.assetName ?: return null
        return try {
            context.assets.open(asset).use { input ->
                FileOutputStream(out).use { fos -> input.copyTo(fos) }
            }
            out
        } catch (t: Throwable) {
            lastError = t.message
            null
        }
    }

    /** 模型是否可用（已下载/已释放）。 */
    fun isModelAvailable(context: Context, kind: ModelKind): Boolean {
        val f = File(modelsDir(context), "${kind.id}.onnx")
        return (f.exists() && f.length() > 1024 * 1024) || kind.assetName != null
    }

    /**
     * 执行抠图，返回透明底 Bitmap。
     * @param src 原图
     * @param onStage (阶段描述, 0..1 进度)
     */
    fun cutout(
        context: Context,
        src: Bitmap,
        kind: ModelKind = ModelKind.FAST,
        onStage: (String, Float) -> Unit = { _, _ -> },
    ): Bitmap {
        if (!init(context)) throw IllegalStateException(lastError ?: "引擎初始化失败")
        val model = modelPath(context, kind) ?: throw IllegalStateException("模型未就绪：${kind.title}")
        onStage("载入模型", 0.12f)

        val work = File(context.cacheDir, "cbg").apply { mkdirs() }
        val inFile = File(work, "in_${System.nanoTime()}.png")
        val outFile = File(work, "out_${System.nanoTime()}.png")
        FileOutputStream(inFile).use { src.compress(Bitmap.CompressFormat.PNG, 100, it) }
        onStage("推理分割", 0.35f)

        val ok = ChangeBg.nativeProcess(
            inFile.absolutePath,
            outFile.absolutePath,
            model.absolutePath,
            kind.id,
            ChangeBg.MODE_TRANSPARENT,
            null,
            0,
        )
        if (!ok) {
            inFile.delete()
            throw IllegalStateException("抠图失败：原生库返回错误")
        }
        onStage("边缘去污", 0.88f)
        val result = BitmapFactory.decodeFile(outFile.absolutePath)
            ?: throw IllegalStateException("结果解析失败")
        onStage("合成完成", 1f)
        inFile.delete()
        outFile.delete()
        return result
    }

    /** 下载模型（无进度回调版本留给设置页调用，带简单进度回调）。 */
    fun download(kind: ModelKind, target: File, onProgress: (Float) -> Unit): Boolean {
        val url = kind.downloadUrl ?: return false
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input ->
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                FileOutputStream(target).use { fos ->
                    val buf = ByteArray(1 shl 15)
                    var read: Int
                    var done = 0L
                    while (input.read(buf).also { read = it } > 0) {
                        fos.write(buf, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()
            true
        } catch (t: Throwable) {
            lastError = t.message
            target.delete()
            false
        }
    }

    fun deviceSummary(): String = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
}
