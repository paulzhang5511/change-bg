package com.changebg.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.changebg.core.CherryState
import com.changebg.core.Effects
import com.changebg.core.IdBgColors
import com.changebg.core.IdSpecs
import com.changebg.core.ImageUtils
import com.changebg.ui.components.CherryAppBar
import com.changebg.ui.components.GradientButton
import com.changebg.ui.components.LabelRow
import com.changebg.ui.components.PillChip
import com.changebg.ui.components.SoftButton
import com.changebg.ui.components.SoftCard
import com.changebg.ui.components.SoftSlider
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.Card
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.Line
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.Pink
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkPale
import kotlin.math.roundToInt

/** 证件照：一寸/二寸/小二寸/护照，白蓝红灰四色底，纯本地合成。 */
@Composable
fun IdPhotoScreen(state: CherryState, onBack: () -> Unit, onPickGallery: () -> Unit) {
    val context = LocalContext.current
    val cut = state.edited ?: state.cutout
    var specIndex by remember { mutableIntStateOf(0) }
    var bgIndex by remember { mutableIntStateOf(0) }
    var saved by remember { mutableStateOf<String?>(null) }
    val spec = IdSpecs[specIndex]
    val bg = IdBgColors[bgIndex].second

    val preview = remember(cut, specIndex, bgIndex) {
        cut?.let { runCatching { Effects.idPhoto(it, spec.w, spec.h, bg) }.getOrNull() }
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "证件照", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 86.dp)) {
            if (preview == null) {
                SoftCard {
                    Text("还没有抠好的照片", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("先选一张人像照片抠图，再生成证件照", fontSize = 11.sp, color = Ink2)
                    Spacer(Modifier.height(10.dp))
                    GradientButton("去选照片", modifier = Modifier.fillMaxWidth()) {
                        state.pendingIdPhoto = true
                        onPickGallery()
                    }
                }
                return@Column
            }

            Box(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .height(360.dp)
                        .aspectRatio(spec.w.toFloat() / spec.h)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Line, RoundedCornerShape(10.dp)),
                ) {
                    Image(
                        preview.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Text(
                "${spec.w} × ${spec.h} px · ${spec.note} · 头顶留白 8.5%，人物占画面 70%",
                fontSize = 10.sp, color = Ink3,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("尺寸规格", spec.label)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    IdSpecs.forEachIndexed { i, s ->
                        PillChip(s.label, selected = i == specIndex, onClick = { specIndex = i })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SoftCard {
                LabelRow("背景颜色", IdBgColors[bgIndex].first)
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    IdBgColors.forEachIndexed { i, pair ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (i == bgIndex) PinkPale else Card)
                                .border(if (i == bgIndex) 2.dp else 1.dp, if (i == bgIndex) Pink else Line, RoundedCornerShape(12.dp))
                                .clickable { bgIndex = i }
                                .padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).clip(RoundedCornerShape(5.dp)).background(Color(pair.second)).border(1.dp, Line, RoundedCornerShape(5.dp)))
                            Spacer(Modifier.width(5.dp))
                            Text(pair.first, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (i == bgIndex) PinkDeep else Ink2)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SoftCard {
                LabelRow("打印排版", "6 寸相纸 8 张")
                Spacer(Modifier.height(6.dp))
                Text(
                    "生成后可保存单张，或用「排版」拼到 6 寸相纸（1800×1200）一次冲印 8 张。",
                    fontSize = 10.5.sp, color = Ink3, lineHeight = 16.sp,
                )
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SoftButton("保存单张", modifier = Modifier.weight(1f)) {
                        preview?.let { bmp ->
                            runCatching {
                                ImageUtils.saveToGallery(context, bmp, "idphoto_${System.currentTimeMillis()}.png", true)
                            }.onSuccess {
                                state.addWork(bmp, bg, "证件照")
                                saved = "已保存到相册 Pictures/CherryCut"
                            }.onFailure { e -> saved = "保存失败：${e.message}" }
                        }
                    }
                    SoftButton("6 寸排版", modifier = Modifier.weight(1f)) {
                        preview?.let { bmp ->
                            val sheet = runCatching { Effects.idSheet(bmp, spec) }.getOrNull()
                            if (sheet != null) {
                                runCatching {
                                    ImageUtils.saveToGallery(context, sheet, "idphoto_sheet_${System.currentTimeMillis()}.png", true)
                                }.onSuccess { saved = "已生成 6 寸排版（8 张）" }
                                    .onFailure { e -> saved = "保存失败：${e.message}" }
                            }
                        }
                    }
                }
            }
            saved?.let {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PinkPale)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✓ $it", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MintInk)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        GradientButton("保存到相册", modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            preview?.let { bmp ->
                runCatching {
                    ImageUtils.saveToGallery(context, bmp, "idphoto_${System.currentTimeMillis()}.png", true)
                }.onSuccess {
                    state.addWork(bmp, bg, "证件照")
                    saved = "已保存到相册 Pictures/CherryCut"
                }.onFailure { e -> saved = "保存失败：${e.message}" }
            }
        }
    }
}

/** 裁剪：选比例，围绕主体中心裁。 */
@Composable
fun CropDialog(onDismiss: () -> Unit, onApply: (Float, String) -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val ratios = listOf(1f to "1:1", 0.8f to "4:5", 0.5625f to "16:9", 0.6667f to "3:2", 0.5625f to "9:16")
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
        ) {
            Text("裁剪画布", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("围绕人物中心裁切，透明区域不会被裁掉", fontSize = 10.5.sp, color = Ink3)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ratios.forEachIndexed { i, pair ->
                    PillChip(pair.second, selected = i == index, onClick = { index = i })
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("取消", modifier = Modifier.weight(1f), onClick = onDismiss)
                GradientButton("应用裁剪", modifier = Modifier.weight(1.4f)) {
                    onApply(ratios[index].first, ratios[index].second)
                }
            }
        }
    }
}

/** 阴影：三档强度 + 偏移，实时烘焙到画布。 */
@Composable
fun ShadowDialog(onDismiss: () -> Unit, onApply: (Float, Float, Float) -> Unit, onRemove: () -> Unit) {
    var strength by remember { mutableFloatStateOf(0.45f) }
    var offset by remember { mutableFloatStateOf(0.12f) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp)) {
            Text("智能投影", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text("在人物后方加一层柔和投影，导出时一并烘焙", fontSize = 10.5.sp, color = Ink3)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("轻" to 0.28f, "中" to 0.45f, "重" to 0.68f).forEach { pair ->
                    PillChip(pair.first, selected = kotlin.math.abs(strength - pair.second) < 0.05f, onClick = { strength = pair.second })
                }
            }
            Spacer(Modifier.height(10.dp))
            LabelRow("强度", "${(strength * 100).toInt()}%")
            SoftSlider(strength, onValueChange = { strength = it })
            LabelRow("下移", "${(offset * 100).toInt()}%")
            SoftSlider(offset, onValueChange = { offset = it })
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("移除", modifier = Modifier.weight(1f), onClick = onRemove)
                GradientButton("应用投影", modifier = Modifier.weight(1.4f)) {
                    onApply(strength, offset, 0.5f)
                }
            }
        }
    }
}

/** 自定义取色：色相条 + 饱和度/明度方板。 */
@Composable
fun HsvPickDialog(initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1].coerceAtLeast(0.35f)) }
    var valueV by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.35f)) }
    val color = remember(hue, sat, valueV) { Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, valueV))) }

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp)) {
            Text("自定义取色", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(10.dp))
            // 饱和度 / 明度 方板
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(hue) {
                        detectTapGestures { pos ->
                            sat = (pos.x / size.width).coerceIn(0f, 1f)
                            valueV = (1f - pos.y / size.height).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(hue) {
                        detectDragGestures { change, _ ->
                            sat = (change.position.x / size.width).coerceIn(0f, 1f)
                            valueV = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    drawCircle(
                        color = Color.White,
                        radius = 7f,
                        center = Offset(size.width * sat, size.height * (1f - valueV)),
                    )
                    drawCircle(
                        color = color,
                        radius = 5f,
                        center = Offset(size.width * sat, size.height * (1f - valueV)),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // 色相条
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { pos -> hue = (pos.x / size.width * 360f).coerceIn(0f, 359f) }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ -> hue = (change.position.x / size.width * 360f).coerceIn(0f, 359f) }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val hues = (0..360 step 30).map { android.graphics.Color.HSVToColor(floatArrayOf(it.toFloat(), 0.62f, 0.95f)) }
                    drawRect(Brush.horizontalGradient(hues.map { Color(it) }))
                    val x = size.width * (hue / 360f)
                    drawRect(
                        Color.White,
                        topLeft = Offset(x - 2f, 0f),
                        size = Size(4f, size.height),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(color).border(1.dp, Line, RoundedCornerShape(9.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    "#%06X".format(0xFFFFFF and color.toArgb()),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink2,
                )
                Spacer(Modifier.weight(1f))
                Text("纯本地 · 无网络", fontSize = 10.sp, color = Ink3)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("取消", modifier = Modifier.weight(1f), onClick = onDismiss)
                GradientButton("用这个颜色", modifier = Modifier.weight(1.5f)) { onPick(color) }
            }
        }
    }
}


