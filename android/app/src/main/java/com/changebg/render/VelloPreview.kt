package com.changebg.render

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** vello_gpu 渲染器（Rust 侧 crates/cherry-render/src/android.rs，日志 tag CherryVello） */
object VelloNative {
    val loaded: Boolean = runCatching { System.loadLibrary("cherry_render") }.isSuccess

    external fun nativeInit(width: Int, height: Int): Int
    external fun nativeSetImages(photo: ByteArray, pw: Int, ph: Int, cut: ByteArray, cw: Int, ch: Int): Boolean
    external fun nativeResize(width: Int, height: Int): Boolean
    external fun nativeRenderBytes(frac: Float): ByteArray?
    external fun nativeRelease()
}

private fun Bitmap.toRgba(): ByteArray {
    val buf = ByteBuffer.allocateDirect(width * height * 4)
    copyPixelsToBuffer(buf)
    buf.rewind()
    val bytes = ByteArray(width * height * 4)
    buf.get(bytes)
    return bytes
}

/**
 * 用 vello_gpu 离屏渲染 S6 预览（棋盘 + 抠图 + 左侧原图 + 分割线），
 * Rust 端读回 RGBA，这里转 Bitmap 交给 Compose 画。
 */
@Composable
fun VelloPreview(
    photo: Bitmap,
    cut: Bitmap,
    frac: Float,
    modifier: Modifier = Modifier,
    onFail: () -> Unit = {},
) {
    if (!VelloNative.loaded) {
        LaunchedEffect(Unit) { onFail() }
        return
    }

    val main = remember { Handler(Looper.getMainLooper()) }
    val worker = remember { Executors.newSingleThreadExecutor() }
    val busy = remember { AtomicBoolean(false) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var ready by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        val f = frame
        if (f != null) {
            Image(f.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    }

    // 尺寸确定后初始化并上传图片
    LaunchedEffect(size, photo, cut) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val w = size.width
        val h = size.height
        worker.execute {
            val initCode = runCatching { VelloNative.nativeInit(w, h) }.getOrDefault(-1)
            if (initCode != 0) {
                main.post { onFail() }
                return@execute
            }
            val ok = runCatching {
                VelloNative.nativeSetImages(photo.toRgba(), photo.width, photo.height, cut.toRgba(), cut.width, cut.height)
            }.getOrDefault(false)
            main.post { ready = ok; if (!ok) onFail() }
        }
    }

    LaunchedEffect(frac, ready) {
        if (!ready || size.width <= 0) return@LaunchedEffect
        if (!busy.compareAndSet(false, true)) return@LaunchedEffect
        val w = size.width
        val h = size.height
        worker.execute {
            try {
                val bytes = runCatching { VelloNative.nativeRenderBytes(frac) }.getOrNull()
                if (bytes != null && bytes.size >= w * h * 4) {
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                    main.post { frame = bmp }
                }
            } finally {
                busy.set(false)
            }
        }
    }
}
