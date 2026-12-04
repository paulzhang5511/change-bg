package com.changebg.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 画布类特效：裁剪 / 投影 / 贴纸 / 渐变 / 证件照 / 导出到文件。纯本地、无网络。 */
object Effects {

    /** 包含 alpha 的内容包围盒；全透明时退回整张图。 */
    fun alphaBounds(bmp: Bitmap): Rect {
        var minX = bmp.width
        var minY = bmp.height
        var maxX = -1
        var maxY = -1
        val pixels = IntArray(bmp.width)
        for (y in 0 until bmp.height) {
            bmp.getPixels(pixels, 0, bmp.width, 0, y, bmp.width, 1)
            for (x in 0 until bmp.width) {
                if (pixels[x] ushr 24 > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return Rect(0, 0, bmp.width, bmp.height)
        return Rect(minX, minY, maxX + 1, maxY + 1)
    }

    /** 按比例裁剪，围绕主体内容中心（内容包围盒中心）。 */
    fun cropToAspect(bmp: Bitmap, ratio: Float): Bitmap {
        val bounds = alphaBounds(bmp)
        val cx = (bounds.left + bounds.right) / 2
        val cy = (bounds.top + bounds.bottom) / 2
        var w = bmp.width
        var h = (w / ratio).roundToInt()
        if (h > bmp.height) {
            h = bmp.height
            w = (h * ratio).roundToInt()
        }
        // 保证裁剪框能包住主体，最多扩到整图
        if (w < bounds.width()) {
            w = min(bmp.width, bounds.width())
            h = (w / ratio).roundToInt().coerceAtMost(bmp.height)
        }
        if (h < bounds.height()) {
            h = min(bmp.height, bounds.height())
            w = (h * ratio).roundToInt().coerceAtMost(bmp.width)
        }
        val left = (cx - w / 2).coerceIn(0, bmp.width - w)
        val top = (cy - h / 2).coerceIn(0, bmp.height - h)
        return Bitmap.createBitmap(bmp, left, top, w, h)
    }

    /** 给抠图加柔和投影（黑/白可选），返回同尺寸新图。 */
    fun addShadow(
        cut: Bitmap,
        radiusPx: Float,
        offsetY: Float,
        opacity: Float,
        white: Boolean = false,
    ): Bitmap {
        val out = Bitmap.createBitmap(cut.width, cut.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val tint = if (white) Color.WHITE else Color.BLACK
        val alpha = (opacity.coerceIn(0f, 1f) * 255).roundToInt()
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.argb(alpha, Color.red(tint), Color.green(tint), Color.blue(tint)), PorterDuff.Mode.SRC_IN)
            if (radiusPx > 0.5f) maskFilter = BlurMaskFilter(radiusPx, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawBitmap(cut, 0f, offsetY, shadowPaint)
        canvas.drawBitmap(cut, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** 存为贴纸：白色描边 + 轻微投影，输出 size×size 方形 PNG。 */
    fun stickerize(cut: Bitmap, size: Int = 1200): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val padding = size * 0.12f
        val inner = size - padding * 2
        val k = min(inner / cut.width, inner / cut.height)
        val w = (cut.width * k).roundToInt()
        val h = (cut.height * k).roundToInt()
        val left = (size - w) / 2f
        val top = (size - h) / 2f
        val dst = RectF(left, top, left + w, top + h)
        val border = (size * 0.035f).coerceAtLeast(12f)

        // 白色描边：把轮廓按小圆环多次偏移绘制，形成外扩
        val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        val steps = 24
        for (i in 0 until steps) {
            val a = (Math.PI * 2 * i / steps)
            val dx = (kotlin.math.cos(a) * border).toFloat()
            val dy = (kotlin.math.sin(a) * border).toFloat()
            canvas.drawBitmap(cut, null, RectF(dst.left + dx, dst.top + dy, dst.right + dx, dst.bottom + dy), white)
        }
        canvas.drawBitmap(cut, null, RectF(dst.left, dst.top, dst.right, dst.bottom), white)

        // 投影
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.argb(60, 60, 40, 50), PorterDuff.Mode.SRC_IN)
            maskFilter = BlurMaskFilter(size * 0.02f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawBitmap(cut, null, RectF(dst.left, dst.top + size * 0.02f, dst.right, dst.bottom + size * 0.02f), shadow)

        // 原图
        canvas.drawBitmap(cut, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** 线性渐变位图（角度按 0/45/90/135 度）。 */
    fun gradientBitmap(width: Int, height: Int, colors: List<Int>, angleDeg: Float = 135f): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rad = Math.toRadians(angleDeg.toDouble())
        val dx = (kotlin.math.cos(rad) * width).toFloat()
        val dy = (kotlin.math.sin(rad) * height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                width / 2f - dx / 2f, height / 2f - dy / 2f,
                width / 2f + dx / 2f, height / 2f + dy / 2f,
                colors.toIntArray(), null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return out
    }

    /**
     * 证件照：把抠图按"头顶留白 8%、下巴以下留 22%"的比例放进 spec 画布。
     * 纯本地合成，输出精确像素尺寸。
     */
    fun idPhoto(cut: Bitmap, specW: Int, specH: Int, bgColor: Int): Bitmap {
        val out = Bitmap.createBitmap(specW, specH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgColor)
        val bounds = alphaBounds(cut)
        val subjectH = max(1, bounds.height())
        // 人物高度占画面 70%
        val targetH = specH * 0.70f
        val k = targetH / subjectH
        val drawW = cut.width * k
        val drawH = cut.height * k
        val left = specW / 2f - (bounds.centerX()) * k
        val top = specH * 0.085f - bounds.top * k
        canvas.drawBitmap(cut, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** 6 寸相纸排版：1800×1200，4×2 共 8 张，白底 + 细虚线裁切位。 */
    fun idSheet(single: Bitmap, spec: IdSpec): Bitmap {
        val sheetW = 1800
        val sheetH = 1200
        val out = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val cols = 4
        val rows = 2
        val gap = 12f
        val cellW = (sheetW - gap * (cols + 1)) / cols
        val cellH = (sheetH - gap * (rows + 1)) / rows
        val k = min(cellW / single.width, cellH / single.height)
        val w = single.width * k
        val h = single.height * k
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cellLeft = gap + c * (cellW + gap)
                val cellTop = gap + r * (cellH + gap)
                val left = cellLeft + (cellW - w) / 2f
                val top = cellTop + (cellH - h) / 2f
                canvas.drawBitmap(single, null, RectF(left, top, left + w, top + h), paint)
            }
        }
        return out
    }

    /** 写入系统「下载/CherryCut」，返回 Uri；用于「导出到文件」。 */
    fun saveToDownloads(context: Context, bitmap: Bitmap, name: String, jpeg: Boolean = false): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, if (jpeg) "image/jpeg" else "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CherryCut")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("下载目录写入失败")
        context.contentResolver.openOutputStream(uri)!!.use {
            if (jpeg) bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
            else bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
        }
        return uri
    }

    /**
     * 智能笔：只在"边缘带"上擦除。
     * 命中条件：笔刷半径内，像素或 3×3 邻域存在半透明/透明像素（即离边缘足够近）。
     */
    /**
     * 颜色去污（防白边）：半透明边缘像素的 RGB 会被原背景（白/灰）污染，
     * 换底后会出现一圈白边。这里把边缘像素的 RGB 拉向邻近最不透明像素，
     * alpha 保持不变，等于把“白边”换成主体自身的颜色。
     */
    fun decontaminate(cut: Bitmap): Bitmap {
        val w = cut.width; val h = cut.height
        val out = cut.copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        val src = px.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = src[y * w + x]
                val a = c ushr 24
                if (a == 0 || a >= 250) continue
                var bestA = a
                var bestC = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        val n = src[yy * w + xx]
                        val na = n ushr 24
                        if (na > bestA) { bestA = na; bestC = n }
                    }
                }
                if (bestC != 0) {
                    val t = (a / 255f).coerceIn(0f, 1f)       // 越透明，越按邻居色回填
                    val mix = 1f - t * t                       // 边缘越淡改动越大
                    val r = ((c shr 16 and 0xFF) * (1 - mix) + (bestC shr 16 and 0xFF) * mix).toInt()
                    val g = ((c shr 8 and 0xFF) * (1 - mix) + (bestC shr 8 and 0xFF) * mix).toInt()
                    val b = ((c and 0xFF) * (1 - mix) + (bestC and 0xFF) * mix).toInt()
                    px[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    fun smartErase(cut: Bitmap, cx: Float, cy: Float, radius: Float) {
        val left = (cx - radius).toInt().coerceAtLeast(0)
        val top = (cy - radius).toInt().coerceAtLeast(0)
        val right = (cx + radius).toInt().coerceAtMost(cut.width - 1)
        val bottom = (cy + radius).toInt().coerceAtMost(cut.height - 1)
        if (right <= left || bottom <= top) return
        val w = right - left + 1
        val h = bottom - top + 1
        val pixels = IntArray(w * h)
        cut.getPixels(pixels, 0, w, left, top, w, h)
        val r2 = radius * radius
        var changed = false
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = left + x - cx
                val dy = top + y - cy
                val d2 = dx * dx + dy * dy
                if (d2 > r2) continue
                val a = pixels[y * w + x] ushr 24
                val nearEdge = a < 210 || edgeNear(pixels, w, h, x, y)
                if (!nearEdge) continue
                // 半径边缘做柔化：越靠外擦得越轻
                val falloff = (1f - (kotlin.math.sqrt(d2) / radius).coerceIn(0f, 1f))
                // 中心也留一点残余 alpha，避免笔刷中心出现硬边的“圆洞”
                val alpha = (a * (1f - 0.30f - 0.55f * falloff)).toInt().coerceIn(0, 255)
                pixels[y * w + x] = (pixels[y * w + x] and 0x00FFFFFF) or (alpha shl 24)
                changed = true
            }
        }
        if (changed) cut.setPixels(pixels, 0, w, left, top, w, h)
    }

    private fun edgeNear(pixels: IntArray, w: Int, h: Int, x: Int, y: Int): Boolean {
        for (yy in (y - 1)..(y + 1)) {
            if (yy < 0 || yy >= h) continue
            for (xx in (x - 1)..(x + 1)) {
                if (xx < 0 || xx >= w) continue
                val a = pixels[yy * w + xx] ushr 24
                if (a < 170) return true
            }
        }
        return false
    }

    /** 清理画布外的透明像素，导出时用（避免 1px 脏边）。 */
    fun trimTransparent(bmp: Bitmap, margin: Int = 0): Bitmap {
        val bounds = alphaBounds(bmp)
        val l = (bounds.left - margin).coerceAtLeast(0)
        val t = (bounds.top - margin).coerceAtLeast(0)
        val r = (bounds.right + margin).coerceAtMost(bmp.width)
        val b = (bounds.bottom + margin).coerceAtMost(bmp.height)
        if (l == 0 && t == 0 && r == bmp.width && b == bmp.height) return bmp
        return Bitmap.createBitmap(bmp, l, t, r - l, b - t)
    }
}

/** 证件照规格 */
data class IdSpec(val label: String, val w: Int, val h: Int, val note: String)

val IdSpecs = listOf(
    IdSpec("一寸", 295, 413, "2.5×3.5cm"),
    IdSpec("二寸", 413, 579, "3.5×4.9cm"),
    IdSpec("小二寸", 413, 531, "3.3×4.8cm"),
    IdSpec("护照", 413, 531, "33×48mm"),
)

val IdBgColors = listOf(
    "白底" to Color.WHITE,
    "蓝底" to Color.rgb(67, 118, 179),
    "红底" to Color.rgb(200, 66, 66),
    "灰底" to Color.rgb(232, 232, 232),
)
