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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.toArgb
import com.changebg.ui.theme.PinkDeep
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer

/** 渲染性能埋点（设置页展示，不参与布局） */
object VelloStats {
    @Volatile var lastMs: Float = 0f
    @Volatile var frames: Int = 0

    fun record() {
        if (!VelloNative.loaded) return
        lastMs = runCatching { VelloNative.nativeLastRenderMs() }.getOrDefault(0f)
        frames++
    }
}

/** vello 画布桥（Rust 侧 crates/cherry-render/src/android.rs，纯 CPU 光栅化，日志 tag CherryRender） */
object VelloNative {
    val loaded: Boolean = runCatching { System.loadLibrary("cherry_render") }.isSuccess

    external fun nativeInit(width: Int, height: Int, density: Float): Int
    external fun nativeSetImages(photo: ByteArray, pw: Int, ph: Int, cut: ByteArray, cw: Int, ch: Int): Boolean
    external fun nativeResize(width: Int, height: Int): Boolean
    external fun nativeRenderBytes(frac: Float): ByteArray?
    external fun nativeUpdateCut(cut: ByteArray, cw: Int, ch: Int): Boolean
    external fun nativeRenderRefineBytes(cx: Float, cy: Float, radius: Float, erase: Boolean): ByteArray?
    external fun nativeRenderBgBytes(argb: Int, useImage: Boolean, bright: Float): ByteArray?
    external fun nativeSetTheme(pink: Int, pinkDeep: Int, checkerLight: Int, checkerDark: Int)
    external fun nativeLastRenderMs(): Float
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
 * 用 vello_cpu 光栅化 S6 预览（棋盘 + 抠图 + 左侧原图 + 分割线），
 * Rust 端把 RGBA 输出缓冲直接交给 Compose 转 Bitmap 画。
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

    val density = LocalDensity.current.density
    val accent = PinkDeep.toArgb()
    val requests = remember { Channel<Float>(Channel.CONFLATED) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        val f = frame
        if (f != null) {
            Image(f.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    }

    // 初始化（尺寸/图片变化时重建），随后消费重绘请求；Channel.CONFLATED 保证只画最新一帧
    LaunchedEffect(size, photo, cut, density, accent) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val w = size.width
        val h = size.height
        val ok = withContext(Dispatchers.Default) {
            VelloNative.nativeInit(w, h, density) == 0 && run {
                VelloNative.nativeSetTheme(accent, accent, 0xFFFBF7FA.toInt(), 0xFFEFE7EC.toInt())
                VelloNative.nativeSetImages(photo.toRgba(), photo.width, photo.height, cut.toRgba(), cut.width, cut.height)
            }
        }
        if (!ok) {
            onFail()
            return@LaunchedEffect
        }
        for (value in requests) {
            val pixels = withContext(Dispatchers.Default) {
                val bytes = VelloNative.nativeRenderBytes(value)
                if (bytes != null && bytes.size >= w * h * 4) {
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                    }
                } else null
            }
            if (pixels != null) {
                frame = pixels
                VelloStats.record()
            }
        }
    }

    LaunchedEffect(frac, size) { requests.trySend(frac) }
}

/**
 * S9 精修预览：棋盘格 + 抠图 + 画笔光标全部走 vello_cpu。
 * `rev` 每次落笔自增，触发抠图位图重传（笔刷直接改 Bitmap，这里保证跟屏幕一致）。
 */
@Composable
fun VelloRefine(
    cut: Bitmap,
    rev: Int,
    cursor: androidx.compose.ui.geometry.Offset?,
    radiusPx: Float,
    erase: Boolean,
    modifier: Modifier = Modifier,
    onFail: () -> Unit = {},
) {
    if (!VelloNative.loaded) {
        LaunchedEffect(Unit) { onFail() }
        return
    }

    class Req(val cx: Float, val cy: Float, val r: Float, val erase: Boolean, val rev: Int, val pixels: ByteArray)

    val density = LocalDensity.current.density
    val accent = PinkDeep.toArgb()
    val requests = remember { Channel<Req>(Channel.CONFLATED) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        val f = frame
        if (f != null) {
            Image(f.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    }

    LaunchedEffect(size, cut, density, accent) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val w = size.width
        val h = size.height
        val ok = withContext(Dispatchers.Default) {
            VelloNative.nativeInit(w, h, density) == 0 && run {
                VelloNative.nativeSetTheme(accent, accent, 0xFFFBF7FA.toInt(), 0xFFEFE7EC.toInt())
                VelloNative.nativeSetImages(cut.toRgba(), cut.width, cut.height, cut.toRgba(), cut.width, cut.height)
            }
        }
        if (!ok) {
            onFail()
            return@LaunchedEffect
        }
        var uploadedRev = rev
        for (req in requests) {
            val pixels = withContext(Dispatchers.Default) {
                if (req.rev != uploadedRev) {
                    VelloNative.nativeUpdateCut(req.pixels, cut.width, cut.height)
                    uploadedRev = req.rev
                }
                val bytes = VelloNative.nativeRenderRefineBytes(req.cx, req.cy, req.r, req.erase)
                if (bytes != null && bytes.size >= w * h * 4) {
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                    }
                } else null
            }
            if (pixels != null) {
                frame = pixels
                VelloStats.record()
            }
        }
    }

    LaunchedEffect(rev, cursor, radiusPx, erase, size) {
        if (size.width <= 0) return@LaunchedEffect
        val scale = cut.width.toFloat() / size.width
        val cx = (cursor?.x ?: -1f) * scale
        val cy = (cursor?.y ?: -1f) * scale
        val r = if (cursor == null) 0f else radiusPx * scale
        requests.trySend(Req(cx, cy, r, erase, rev, cut.toRgba()))
    }
}

/** S8 换背景预览：背景（纯色 / 图片 cover + 亮度）+ 抠图，走 vello_cpu */
@Composable
fun VelloBg(
    cut: Bitmap,
    bg: Bitmap?,
    colorArgb: Int,
    bright: Float,
    blur: Float = 0f,
    modifier: Modifier = Modifier,
    onFail: () -> Unit = {},
) {
    if (!VelloNative.loaded) {
        LaunchedEffect(Unit) { onFail() }
        return
    }

    class Req(val colorArgb: Int, val useImage: Boolean, val bright: Float)

    val density = LocalDensity.current.density
    val accent = PinkDeep.toArgb()
    val requests = remember { Channel<Req>(Channel.CONFLATED) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        val f = frame
        if (f != null) {
            Image(f.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    }

    // 模糊预览用「降采样再放大」近似：逐帧跑真实高斯会让 CPU 光栅化超时
    val bgSource = remember(bg, blur) {
        if (bg == null || blur <= 0.01f) bg
        else {
            val factor = 1f / (1f + blur * 9f)
            Bitmap.createScaledBitmap(bg, (bg.width * factor).toInt().coerceAtLeast(8), (bg.height * factor).toInt().coerceAtLeast(8), true)
        }
    }

    LaunchedEffect(size, cut, bgSource, density, accent) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val w = size.width
        val h = size.height
        val bgPixels = bgSource?.toRgba()
        val ok = withContext(Dispatchers.Default) {
            if (VelloNative.nativeInit(w, h, density) == 0) {
                VelloNative.nativeSetTheme(accent, accent, 0xFFFBF7FA.toInt(), 0xFFEFE7EC.toInt())
                val first = bgPixels ?: cut.toRgba()
                val firstW = if (bgSource != null) bgSource.width else cut.width
                val firstH = if (bgSource != null) bgSource.height else cut.height
                VelloNative.nativeSetImages(first, firstW, firstH, cut.toRgba(), cut.width, cut.height)
            } else false
        }
        if (!ok) {
            onFail()
            return@LaunchedEffect
        }
        for (req in requests) {
            val pixels = withContext(Dispatchers.Default) {
                val bytes = VelloNative.nativeRenderBgBytes(req.colorArgb, req.useImage, req.bright)
                if (bytes != null && bytes.size >= w * h * 4) {
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                    }
                } else null
            }
            if (pixels != null) {
                frame = pixels
                VelloStats.record()
            }
        }
    }

    LaunchedEffect(colorArgb, bg, bright, size) {
        if (size.width <= 0) return@LaunchedEffect
        requests.trySend(Req(colorArgb, bg != null, bright))
    }
}
