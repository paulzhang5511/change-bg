package com.changebg.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changebg.core.CherryState
import com.changebg.render.VelloNative
import com.changebg.render.VelloBg
import com.changebg.render.VelloPreview
import com.changebg.render.VelloRefine
import com.changebg.core.ImageUtils
import com.changebg.core.ModelKind
import com.changebg.core.Route
import com.changebg.core.Work
import com.changebg.ui.components.BadgeLabel
import com.changebg.ui.components.CherryAppBar
import com.changebg.ui.components.CherryTabBar
import com.changebg.ui.components.GradientButton
import com.changebg.ui.components.IconCircle
import com.changebg.ui.components.IconPill
import com.changebg.ui.components.LabelRow
import com.changebg.ui.components.PillChip
import com.changebg.ui.components.SegmentControl
import com.changebg.ui.components.SoftButton
import com.changebg.ui.components.SoftCard
import com.changebg.ui.components.SoftSlider
import com.changebg.ui.components.checkerboard
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.ButterInk
import com.changebg.ui.theme.Card
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.LavInk
import com.changebg.ui.theme.LavPale
import com.changebg.ui.theme.Line
import com.changebg.ui.theme.MacaronSwatches
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.MintLine
import com.changebg.ui.theme.MintPale
import com.changebg.ui.theme.Pink
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkPale
import com.changebg.ui.theme.PinkSoft
import kotlinx.coroutines.delay

/** S5 AI 处理中 */
@Composable
fun ProcessingScreen(state: CherryState, onCancel: () -> Unit, onDone: () -> Unit) {
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(state.running, state.cutout) {
        if (!state.running && state.cutout != null) {
            reveal = true
            delay(700)
            onDone()
        }
    }
    val scan by animateFloatAsState(
        targetValue = if (reveal) 1f else state.progress.coerceIn(0.05f, 0.92f),
        animationSpec = tween(500), label = "scan",
    )

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(
            title = "AI 抠图中",
            onBack = onCancel,
        ) { }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            state.original?.let { src ->
                val ratio = src.width.toFloat() / src.height.coerceAtLeast(1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Line, RoundedCornerShape(18.dp)),
                ) {
                    Image(src.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        val y = size.height * scan
                        // 已扫描区：淡淡的白雾，表示正在被"处理"
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .06f)),
                                startY = 0f,
                                endY = y,
                            ),
                            size = androidx.compose.ui.geometry.Size(size.width, y),
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(listOf(Color(0xFFFF9EBB), PinkDeep)),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 6f,
                        )
                    }
                    BadgeLabel("扫描中 · ${(scan * 100).toInt()}%", Color.White, PinkDeep,
                        Modifier.align(Alignment.TopStart).padding(10.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            SoftCard {
                LabelRow("发丝级分割", if (state.running) "本地推理中" else "已完成")
                Spacer(Modifier.height(6.dp))
                SoftSlider(value = state.progress.coerceIn(0.02f, 1f), onValueChange = {})
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val stages = listOf("载入模型", "推理分割", "边缘去污", "合成")
                    val idx = when {
                        state.progress < 0.2f -> 0
                        state.progress < 0.85f -> 1
                        state.progress < 0.99f -> 2
                        else -> 3
                    }
                    stages.forEachIndexed { i, s ->
                        Text(
                            (if (i < idx) "✓ " else if (i == idx) "● " else "") + s,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                i < idx -> MintInk
                                i == idx -> PinkDeep
                                else -> Ink3
                            },
                        )
                        if (i < stages.size - 1) Text("›", fontSize = 10.5.sp, color = Ink3)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LabelRow("模型档位", if (state.defaultKind == ModelKind.FAST) "本次生效" else "本次生效")
            Spacer(Modifier.height(6.dp))
            SegmentControl(
                items = listOf("⚡ 快速 · 4.4MB", "💎 均衡 · 214MB", "✨ 高清 · 930MB"),
                index = when (state.defaultKind) {
                    ModelKind.FAST -> 0
                    ModelKind.BALANCED -> 1
                    ModelKind.QUALITY -> 2
                },
                onSelect = { i ->
                    val kind = when (i) {
                        0 -> ModelKind.FAST
                        1 -> ModelKind.BALANCED
                        else -> ModelKind.QUALITY
                    }
                    if (state.modelReady[kind] == true) state.useModel(kind)
                    else state.say("请先在设置中下载${kind.title}")
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "复杂背景 / 长发建议高清档；高清档需在设置页「导入」模型（本应用不联网）。",
                fontSize = 10.5.sp, color = Ink3, lineHeight = 16.sp,
            )
            Spacer(Modifier.weight(1f))
            SoftButton("取消", modifier = Modifier.fillMaxWidth(), onClick = onCancel)
            Spacer(Modifier.height(16.dp).navigationBarsPadding())
        }
    }
}

/** S6 结果编辑器（前后对比滑块） */
@Composable
fun EditorScreen(
    state: CherryState,
    onBack: () -> Unit,
    onBgColor: () -> Unit,
    onBgImage: () -> Unit,
    onRefine: () -> Unit,
    onExport: () -> Unit,
) {
    val cut = state.edited ?: state.cutout
    val src = state.original
    android.util.Log.i(
        "CherryCut",
        "editor cut=${cut?.width}x${cut?.height} src=${src?.width}x${src?.height} edited=${state.edited != null}",
    )
    var compare by remember { mutableStateOf(0.34f) }
    var compareOn by remember { mutableStateOf(true) }
    var checkerOn by remember { mutableStateOf(true) }
    var dragTo by remember { mutableStateOf(false) }
    var cropOpen by remember { mutableStateOf(false) }
    var shadowOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "编辑结果", onBack = onBack) {
            IconCircle(
                Icons.Rounded.Undo,
                onClick = { if (!state.canUndo) state.say("还没有可撤销的操作") else state.undoEdit() },
                size = 32.dp, tint = if (state.canUndo) PinkDeep else Ink3,
            )
            IconCircle(
                Icons.Rounded.Redo,
                onClick = { if (!state.canRedo) state.say("没有可重做的操作") else state.redoEdit() },
                size = 32.dp, tint = if (state.canRedo) PinkDeep else Ink3,
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            if (cut != null && src != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .then(if (checkerOn) Modifier.checkerboard(9.dp) else Modifier.background(Card))
                        .border(1.dp, Line, RoundedCornerShape(18.dp)),
                ) {
                    var gpuOk by remember(cut, src) { mutableStateOf(VelloNative.loaded) }
                    if (gpuOk && checkerOn) {
                        VelloPreview(src, cut, if (compareOn) compare else 1f, Modifier.fillMaxSize()) { gpuOk = false }
                    } else if (!checkerOn) {
                        // 关掉棋盘格：直接用 Compose 展示透明抠图（白底预览）
                        Image(
                            cut.asImageBitmap(), null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else Canvas(Modifier.fillMaxSize()) {
                        val frac = compare
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                            val bmpAspect = cut.width.toFloat() / cut.height
                            val viewAspect = size.width / size.height
                            val dst = if (viewAspect > bmpAspect) {
                                val h = size.height.toInt()
                                val w = (h * bmpAspect).toInt()
                                android.graphics.Rect((size.width.toInt() - w) / 2, 0, (size.width.toInt() + w) / 2, h)
                            } else {
                                val w = size.width.toInt()
                                val h = (w / bmpAspect).toInt()
                                android.graphics.Rect(0, (size.height.toInt() - h) / 2, w, (size.height.toInt() + h) / 2)
                            }
                            nc.drawBitmap(cut, null, dst, paint)
                            nc.save()
                            nc.clipRect(0f, 0f, size.width * frac, size.height)
                            nc.drawBitmap(src, null, dst, paint)
                            nc.restore()
                        }
                        val x = size.width * frac
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(x - 1.2f, 0f),
                            size = androidx.compose.ui.geometry.Size(2.4f, size.height),
                        )
                        val knob = Offset(x, size.height / 2)
                        drawCircle(Color.White, radius = 15f, center = knob)
                        drawCircle(Pink, radius = 15f, center = knob, style = Stroke(width = 0f))
                        drawCircle(Pink, radius = 6f, center = knob)
                    }
                    if (compareOn && checkerOn) Box(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { dragTo = true },
                                onDragEnd = { dragTo = false },
                                onDragCancel = { dragTo = false },
                                onDrag = { change, _ ->
                                    compare = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                                },
                            )
                        },
                    )
                    if (compareOn) {
                        BadgeLabel("原图", Color.White, Ink2, Modifier.align(Alignment.TopStart).padding(8.dp))
                        BadgeLabel("抠图后", Pink, Color.White, Modifier.align(Alignment.TopEnd).padding(8.dp))
                    }
                }
                Text(
                    if (compareOn) "拖动分割线对比前后效果" else "左右对比已关闭 · 只看抠图结果",
                    fontSize = 10.5.sp, color = Ink3,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    textAlign = TextAlign.Center,
                )
            } else {
                SoftCard { Text("暂无编辑对象", fontSize = 13.sp, color = Ink2) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                IconPill("对比", Icons.Rounded.Visibility, selected = compareOn, onClick = { compareOn = !compareOn })
                PillChip("棋盘格", selected = checkerOn, onClick = { checkerOn = !checkerOn })
                PillChip("纯色预览", onClick = onBgColor)
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Card)
                .border(1.dp, Line, RoundedCornerShape(18.dp))
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            ToolTab("换背景", Icons.Rounded.Palette, true, onClick = onBgColor)
            ToolTab("精修", Icons.Rounded.Brush, false, onClick = onRefine)
            ToolTab("裁剪", Icons.Rounded.Crop, false) { cropOpen = true }
            ToolTab("阴影", Icons.Rounded.WbSunny, state.edited != null) { shadowOpen = true }
        }
        GradientButton(
            "导出",
            icon = Icons.Rounded.Download,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            onClick = onExport,
        )
    }

    if (cropOpen) {
        CropDialog(onDismiss = { cropOpen = false }) { ratio, label ->
            cropOpen = false
            val base = state.cutout
            if (base != null) {
                val cropped = runCatching { com.changebg.core.Effects.cropToAspect(base, ratio) }.getOrNull()
                if (cropped != null) {
                    state.pushEdit()
                    state.cutout = cropped
                    state.edited = null
                    state.say("已裁剪为 $label")
                }
            }
        }
    }
    if (shadowOpen) {
        ShadowDialog(
            onDismiss = { shadowOpen = false },
            onApply = { strength, offset, _ ->
                shadowOpen = false
                val base = state.cutout
                if (base != null) {
                    val radius = base.width * 0.02f + 4f
                    state.pushEdit()
                    state.edited = com.changebg.core.Effects.addShadow(
                        base, radius, base.height * offset, strength,
                    )
                    state.say("已应用智能投影")
                }
            },
            onRemove = {
                shadowOpen = false
                state.pushEdit()
                state.edited = null
                state.say("已移除投影")
            },
        )
    }
}

@Composable
private fun ToolTab(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, dim: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Icon(icon, null, tint = if (active) PinkDeep else if (dim) Ink3.copy(alpha = .45f) else Ink2, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) PinkDeep else Ink3)
    }
}

/** S7 换背景 · 纯色 */
@Composable
fun BgColorScreen(state: CherryState, onBack: () -> Unit, onPickImage: () -> Unit, onApply: () -> Unit) {
    val cut = state.edited ?: state.cutout
    var selected by remember {
        mutableIntStateOf(MacaronSwatches.indexOfFirst { it.toArgb() == state.bgColor }.takeIf { it >= 0 } ?: 0)
    }
    // 自定义取色：选中后 selected = -1，颜色单独存，避免负下标
    var custom by remember {
        mutableStateOf(
            if (MacaronSwatches.none { it.toArgb() == state.bgColor }) Color(state.bgColor) else null
        )
    }
    val current: Color = custom ?: MacaronSwatches[selected.coerceIn(0, MacaronSwatches.lastIndex)]
    var feather by remember { mutableStateOf(state.feather.toFloat()) }
    var pickOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "换背景", onBack = onBack) {
            IconCircle(Icons.Rounded.Check, onClick = onApply, tint = PinkDeep, size = 32.dp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (cut != null) {
                var gpuOk by remember(cut) { mutableStateOf(VelloNative.loaded) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(cut.width.toFloat() / cut.height)
                        .clip(RoundedCornerShape(18.dp))
                        .background(current)
                        .border(1.dp, Line, RoundedCornerShape(18.dp)),
                ) {
                    if (gpuOk) {
                        VelloBg(
                            cut = cut,
                            bg = null,
                            colorArgb = current.toArgb(),
                            bright = 0f,
                            modifier = Modifier.fillMaxSize(),
                        ) { gpuOk = false }
                    } else {
                        Image(cut.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SegmentControl(listOf("🎨 纯色", "🏞 图片", "▦ 透明"), 0, onSelect = {
                when (it) {
                    1 -> onPickImage()
                    2 -> { state.bgImage = null; state.edited = null; onApply() }
                }
            })
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("马卡龙色卡", custom?.let { "自定义 ${hexOf(it)}" } ?: colorName(selected))
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MacaronSwatches.take(6).forEachIndexed { i, c ->
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c)
                                .border(if (i == selected) 2.5.dp else 0.dp, if (i == selected) Pink else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { selected = i; state.bgColor = c.toArgb() }
                        )
                    }
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                            .background(
                                custom?.let { androidx.compose.ui.graphics.SolidColor(it) }
                                    ?: androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color(0xFFFF9EBB), Color(0xFFFFE29A), Color(0xFFA8E6CF), Color(0xFFC9B6F5))
                                    )
                            )
                            .border(if (custom != null) 2.5.dp else 0.dp, if (custom != null) Pink else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable { pickOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (custom == null) Icon(androidx.compose.material.icons.Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Style, null, tint = Ink3, modifier = Modifier.size(15.dp))
                    Text("我的收藏", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                    listOf(Color(0xFFFDE6EF), Color(0xFFE7F6EF), Color(0xFFEFE9FC)).forEach {
                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(it))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("边缘羽化", "${feather.toInt()} px")
                SoftSlider(feather / 12f, onValueChange = { feather = it * 12f; state.feather = feather.toInt() })
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { state.defringe = !state.defringe }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("颜色去污（防白边）", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                        Text(
                            if (state.defringe) "开：换底时沿边缘回填主体色，减少白边" else "关：直接合成，边缘保留原像素",
                            fontSize = 9.5.sp, color = Ink3,
                        )
                    }
                    Text(
                        if (state.defringe) "开 ●" else "关 ○",
                        fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (state.defringe) MintInk else Ink3,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        GradientButton("应用背景", modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), onClick = {
            state.cutout?.let {
                state.pushEdit()
                val base = if (state.defringe) com.changebg.core.Effects.decontaminate(it) else it
                state.edited = ImageUtils.compositeOnColor(base, state.bgColor)
            }
            onApply()
        })
    }

    if (pickOpen) {
        HsvPickDialog(
            initial = Color(state.bgColor),
            onDismiss = { pickOpen = false },
            onPick = { c ->
                pickOpen = false
                state.bgColor = c.toArgb()
                custom = c
                selected = -1
            },
        )
    }
}

private fun hexOf(c: Color): String = "#" + String.format("%06X", c.toArgb() and 0xFFFFFF)

private fun colorName(index: Int): String = when (index) {
    0 -> "草莓粉 #F8C8DC"
    1 -> "珊瑚粉 #FF9EBB"
    2 -> "奶油黄 #FFE29A"
    3 -> "薄荷绿 #A8E6CF"
    4 -> "天空蓝 #A9D9F5"
    5 -> "香芋紫 #C9B6F5"
    6 -> "纯白 #FFFFFF"
    else -> "燕麦灰 #F5F0EB"
}

/** S8 换背景 · 图片 */
@Composable
fun BgImageScreen(state: CherryState, onBack: () -> Unit, onPickGallery: () -> Unit, onApply: () -> Unit) {
    val cut = state.edited ?: state.cutout
    var bgBitmap by remember { mutableStateOf<Bitmap?>(state.bgImage) }
    var blur by remember { mutableStateOf(state.bgBlur) }
    var bright by remember { mutableStateOf(state.bgBright) }
    var scenes by remember { mutableStateOf(listOf<Bitmap>()) }
    var gradientIndex by remember { mutableIntStateOf(-1) }
    var sceneIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        scenes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            (1..4).mapNotNull { i ->
                runCatching { ImageUtils.loadAsset(state.appContext, "samples/scene_$i.jpg", 900) }.getOrNull()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (bgBitmap == null) {
            bgBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ImageUtils.loadAsset(state.appContext, "samples/beach.jpg", 1200) }.getOrNull()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "换背景", onBack = onBack) {
            IconCircle(Icons.Rounded.Check, onClick = onApply, tint = PinkDeep, size = 32.dp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (cut != null) {
                var gpuOk by remember(cut) { mutableStateOf(VelloNative.loaded) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(cut.width.toFloat() / cut.height)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Line, RoundedCornerShape(18.dp)),
                ) {
                    if (gpuOk) {
                        VelloBg(
                            cut = cut,
                            bg = bgBitmap,
                            colorArgb = 0,
                            bright = bright,
                            blur = blur,
                            modifier = Modifier.fillMaxSize(),
                        ) { gpuOk = false }
                    } else {
                        bgBitmap?.let {
                            Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = 0.06f))
                        )
                        Image(cut.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SegmentControl(listOf("🎨 纯色", "🏞 图片", "▦ 透明"), 1, onSelect = { if (it == 0) onBack() })
            Spacer(Modifier.height(12.dp))
            LabelRow("选择背景图", "＋ 从相册添加", PinkDeep)
            Spacer(Modifier.height(8.dp))
            val gradients = listOf(
                listOf(Color(0xFFFFD9E6), Color(0xFFC9B6F5)),
                listOf(Color(0xFFA8E6CF), Color(0xFFA9D9F5)),
                listOf(Color(0xFFFFE29A), Color(0xFFFF9EBB)),
                listOf(Color(0xFFF6E3EB), Color(0xFFFFF6F9)),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .border(2.5.dp, Pink, RoundedCornerShape(13.dp))
                        .clickable { onPickGallery() },
                ) {
                    bgBitmap?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                gradients.forEachIndexed { i, pair ->
                    Box(
                        Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .border(if (i == gradientIndex) 2.5.dp else 0.dp, if (i == gradientIndex) Pink else Color.Transparent, RoundedCornerShape(13.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(pair))
                            .clickable {
                                val cut = state.edited ?: state.cutout
                                gradientIndex = i
                                sceneIndex = -1
                                bgBitmap = com.changebg.core.Effects.gradientBitmap(
                                    cut?.width ?: 900, cut?.height ?: 600, pair.map { it.toArgb() }, 135f,
                                )
                            },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (scenes.isNotEmpty()) {
                Text("AI 场景（本地预置 · 免登录）", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    scenes.forEachIndexed { i, bmp ->
                        Box(
                            Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .border(if (i == sceneIndex) 2.5.dp else 0.dp, if (i == sceneIndex) Pink else Color.Transparent, RoundedCornerShape(13.dp))
                                .clickable {
                                    sceneIndex = i
                                    gradientIndex = -1
                                    bgBitmap = bmp
                                },
                        ) {
                            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Text("内置渐变 / AI 场景均为本地素材，不联网、不上传照片", fontSize = 10.sp, color = Ink3)
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("背景模糊", "${(blur * 100).toInt()}%")
                SoftSlider(blur, onValueChange = { blur = it; state.bgBlur = it })
                Spacer(Modifier.height(6.dp))
                LabelRow("背景亮度", "+${(bright * 100).toInt()}%")
                SoftSlider(bright, onValueChange = { bright = it; state.bgBright = it })
            }
            Spacer(Modifier.height(14.dp))
        }
        GradientButton("应用背景", modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), onClick = {
            bgBitmap?.let { bg ->
                state.bgImage = bg
                state.cutout?.let {
                    state.pushEdit()
                    val base = if (state.defringe) com.changebg.core.Effects.decontaminate(it) else it
                    state.edited = ImageUtils.compositeOnImage(base, bg, blur)
                }
            }
            onApply()
        })
    }
}

/** S9 边缘精修：擦除 / 恢复双画笔 */
@Composable
fun RefineScreen(state: CherryState, onBack: () -> Unit) {
    val originalCut = remember { state.cutout }
    var working by remember { mutableStateOf(originalCut?.copy(Bitmap.Config.ARGB_8888, true)) }
    var version by remember { mutableIntStateOf(0) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    // 撤销/重做：每一笔落笔前存一份快照，最多保留 8 步（1067×600 ≈ 2.5MB/份）
    val undoStack = remember { mutableStateListOf<Bitmap>() }
    val redoStack = remember { mutableStateListOf<Bitmap>() }
    fun snapshot(bmp: Bitmap): Bitmap = bmp.copy(Bitmap.Config.ARGB_8888, false)

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "边缘精修", onBack = onBack) {
            IconCircle(Icons.Rounded.Check, tint = PinkDeep, size = 32.dp, onClick = {
                state.edited = working
                onBack()
            })
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            val bmp = working
            if (bmp != null) {
                val ratio = bmp.width.toFloat() / bmp.height
                var gpuOk by remember(bmp) { mutableStateOf(VelloNative.loaded) }
                val density = androidx.compose.ui.platform.LocalDensity.current.density
                val radiusPx = state.brushSize * 24f * density
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(18.dp))
                        .checkerboard(9.dp)
                        .border(1.dp, Line, RoundedCornerShape(18.dp))
                        .pointerInput(state.eraseMode, state.brushSize, bmp) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    working?.let {
                                        undoStack.add(snapshot(it))
                                        if (undoStack.size > 8) undoStack.removeAt(0)
                                        redoStack.clear()
                                    }
                                    touch = pos
                                    paintAt(bmp, originalCut, pos.x, pos.y, size.width.toFloat(), state, density)
                                    version++
                                },
                                onDrag = { change, _ ->
                                    touch = change.position
                                    paintAt(bmp, originalCut, change.position.x, change.position.y, size.width.toFloat(), state, density)
                                    version++
                                },
                                onDragEnd = { touch = null },
                                onDragCancel = { touch = null },
                            )
                        },
                ) {
                    if (gpuOk) {
                        VelloRefine(
                            cut = bmp,
                            rev = version,
                            cursor = touch,
                            radiusPx = radiusPx,
                            erase = state.eraseMode,
                            modifier = Modifier.fillMaxSize(),
                        ) { gpuOk = false }
                    } else {
                        Canvas(Modifier.fillMaxSize()) {
                            drawIntoCanvas { cb ->
                                cb.nativeCanvas.drawBitmap(
                                    bmp,
                                    null,
                                    android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
                                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
                                )
                            }
                            touch?.let { p ->
                                drawCircle(
                                    color = if (state.smartMode) ButterInk.copy(alpha = .6f) else if (state.eraseMode) Pink.copy(alpha = .55f) else MintInk.copy(alpha = .55f),
                                    radius = radiusPx * (if (state.smartMode) 0.62f else 1f),
                                    center = p,
                                    style = Stroke(width = 2.5f * density),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ModeCard("擦除", Icons.Rounded.Brush, state.eraseMode && !state.smartMode, Modifier.weight(1f)) {
                    state.eraseMode = true; state.smartMode = false
                }
                ModeCard("恢复", Icons.Rounded.AutoFixHigh, !state.eraseMode && !state.smartMode, Modifier.weight(1f)) {
                    state.eraseMode = false; state.smartMode = false
                }
                ModeCard("智能笔", Icons.Rounded.Edit, state.smartMode, Modifier.weight(1f)) {
                    state.eraseMode = true; state.smartMode = true
                }
            }
            if (state.smartMode) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "智能笔只清除边缘碎屑（发丝、轮廓毛边），主体内部不会被削掉；要整片擦除请切「擦除」。",
                    fontSize = 10.5.sp, color = Ink3, lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("笔刷大小", "半径 ${(state.brushSize * 24).toInt()} dp")
                SoftSlider(state.brushSize, onValueChange = { state.brushSize = it })
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PillChip("撤销", onClick = {
                        working?.let { current ->
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(snapshot(current))
                                working = undoStack.removeAt(undoStack.size - 1).copy(Bitmap.Config.ARGB_8888, true)
                                version++
                            }
                        }
                    })
                    PillChip("重做", onClick = {
                        working?.let { current ->
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(snapshot(current))
                                working = redoStack.removeAt(redoStack.size - 1).copy(Bitmap.Config.ARGB_8888, true)
                                version++
                            }
                        }
                    })
                    PillChip("重置全部", onClick = {
                        originalCut?.let {
                            working?.let { current ->
                                undoStack.add(snapshot(current))
                                if (undoStack.size > 8) undoStack.removeAt(0)
                                redoStack.clear()
                            }
                            working = it.copy(Bitmap.Config.ARGB_8888, true)
                            version++
                        }
                    })
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

private fun paintAt(
    target: Bitmap,
    source: Bitmap?,
    x: Float,
    y: Float,
    viewWidth: Float,
    state: CherryState,
    density: Float,
) {
    val scale = target.width / viewWidth
    // 屏幕半径按 dp 定义，换算到位图像素：dp → 屏幕 px（密度）→ 图片 px（scale）
    val radius = state.brushSize * 24f * density * scale
    val canvas = android.graphics.Canvas(target)
    val px = x * scale
    val py = y * scale
    if (state.smartMode) {
        // 智能笔：只擦边缘带，保护内部实心区域
        com.changebg.core.Effects.smartErase(target, px, py, radius * 0.62f)
    } else if (state.eraseMode) {
        val paint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            isAntiAlias = true
        }
        canvas.drawCircle(px, py, radius, paint)
    } else if (source != null) {
        val path = android.graphics.Path()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { isAntiAlias = true }
        canvas.save()
        path.addCircle(px, py, radius, android.graphics.Path.Direction.CW)
        canvas.clipPath(path)
        canvas.drawBitmap(source, 0f, 0f, paint)
        canvas.restore()
    }
}

@Composable
private fun ModeCard(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) PinkPale else Card)
            .border(if (active) 2.dp else 1.dp, if (active) Pink else Line, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (active) PinkDeep else Ink2, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = if (active) PinkDeep else Ink)
    }
}

/** S10 导出与分享 */
@Composable
fun ExportScreen(
    state: CherryState,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val cut = state.edited ?: state.cutout
    var formatIndex by remember { mutableIntStateOf(0) }
    var sizeIndex by remember { mutableIntStateOf(0) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(title = "导出", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            if (cut != null) {
                SoftCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).checkerboard(8.dp),
                        ) { Image(cut.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("cherry_${System.currentTimeMillis() % 100000}.${if (formatIndex == 0) "png" else "jpg"}",
                                fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                            Text("${cut.width} × ${cut.height} · ${if (formatIndex == 0) "透明底" else "白底"}",
                                fontSize = 11.sp, color = Ink3)
                            Spacer(Modifier.height(6.dp))
                            PillChip("✓ 无水印 · 原分辨率", selected = true)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SoftCard {
                    LabelRow("格式", if (formatIndex == 0) "PNG 保留透明" else "JPG 白底")
                    Spacer(Modifier.height(8.dp))
                    SegmentControl(listOf("PNG · 透明", "JPG · 白底"), formatIndex, onSelect = { formatIndex = it })
                    Spacer(Modifier.height(12.dp))
                    LabelRow("尺寸", when (sizeIndex) {
                        0 -> "原始 ${cut.width}px"; 1 -> "2048px"; else -> "1080px"
                    })
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("原始", "2048px", "1080px").forEachIndexed { i, s ->
                            PillChip(s, selected = i == sizeIndex, onClick = { sizeIndex = i })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SoftCard {
                    LabelRow("快速分享到", "")
                    Spacer(Modifier.height(9.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        ShareTile("相册", Icons.Rounded.Download, MintPale, MintInk) {
                            doSave(context, state, cut, formatIndex, sizeIndex, "编辑后") { msg ->
                                savedMsg = msg
                                onSaved()
                            }
                        }
                        ShareTile("系统分享", Icons.Rounded.IosShare, com.changebg.ui.theme.SkyPale, com.changebg.ui.theme.SkyInk) {
                            shareImage(context, cut, formatIndex)
                        }
                        ShareTile("文件", Icons.Rounded.Check, com.changebg.ui.theme.LavPale, LavInk) {
                            val bmp = if (formatIndex == 0) cut else ImageUtils.compositeOnColor(cut, android.graphics.Color.WHITE)
                            val sized = when (sizeIndex) {
                                1 -> ImageUtils.scaleTo(bmp, 2048)
                                2 -> ImageUtils.scaleTo(bmp, 1080)
                                else -> bmp
                            }
                            val ext = if (formatIndex == 0) "png" else "jpg"
                            runCatching {
                                com.changebg.core.Effects.saveToDownloads(
                                    context, sized, "cherry_${System.currentTimeMillis()}.$ext", formatIndex == 1,
                                )
                            }.onSuccess { savedMsg = "已导出到 下载/CherryCut（${sized.width}×${sized.height} $ext）" }
                                .onFailure { savedMsg = "导出失败：${it.message}" }
                        }
                        ShareTile("存为贴纸", Icons.Rounded.Style, com.changebg.ui.theme.ButterPale, com.changebg.ui.theme.ButterInk) {
                            runCatching {
                                val sticker = com.changebg.core.Effects.stickerize(cut, 1200)
                                ImageUtils.saveToGallery(context, sticker, "sticker_${System.currentTimeMillis()}.png", true)
                                sticker
                            }.onSuccess { sticker ->
                                state.addWork(sticker, null, "贴纸")
                                savedMsg = "已存为 1200×1200 贴纸"
                            }.onFailure { savedMsg = "贴纸导出失败：${it.message}" }
                        }
                    }
                }
                savedMsg?.let {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MintPale)
                            .border(1.dp, MintLine, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Check, null, tint = MintInk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(it, fontSize = 11.5.sp, color = Color(0xFF2E7D5F), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        GradientButton(
            "保存到相册", icon = Icons.Rounded.Download,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            onClick = { doSave(context, state, cut, formatIndex, sizeIndex, "编辑后") { savedMsg = it; onSaved() } },
        )
        Text("保存后可在「作品」中继续编辑", fontSize = 10.5.sp, color = Ink3,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).navigationBarsPadding(),
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
    }
}

private fun doSave(
    context: android.content.Context,
    state: CherryState,
    cut: Bitmap?,
    formatIndex: Int,
    sizeIndex: Int,
    workLabel: String = "透明底",
    onResult: (String) -> Unit,
) {
    if (cut == null) return
    val scaled = when (sizeIndex) {
        1 -> ImageUtils.scaleTo(cut, 2048)
        2 -> ImageUtils.scaleTo(cut, 1080)
        else -> cut
    }
    val finalBmp = if (formatIndex == 0) scaled else ImageUtils.compositeOnColor(scaled, android.graphics.Color.WHITE)
    runCatching {
        ImageUtils.saveToGallery(context, finalBmp, "cherry_${System.currentTimeMillis()}.${if (formatIndex == 0) "png" else "jpg"}", formatIndex == 0)
    }.onSuccess {
        // 作品里存「透明抠图 + 背景色」，再次打开是干净的抠图，不会背景套背景；
        // 只有图片背景（无法用单色复现）才直接存成品。
        val storeCut = if (state.bgImage != null) finalBmp else (state.cutout ?: finalBmp)
        val storeBg = when {
            state.bgImage != null -> null
            formatIndex == 1 -> android.graphics.Color.WHITE
            else -> state.bgColor
        }
        state.addWork(storeCut, storeBg, if (storeBg == null) "透明底" else if (formatIndex == 1) "白底" else workLabel)
        onResult("已保存到相册 Pictures/CherryCut")
    }.onFailure {
        onResult("保存失败：${it.message}")
    }
}

private fun shareImage(context: android.content.Context, cut: Bitmap?, formatIndex: Int) {
    if (cut == null) return
    val f = java.io.File(context.cacheDir, "share_${System.currentTimeMillis()}.${if (formatIndex == 0) "png" else "jpg"}")
    java.io.FileOutputStream(f).use {
        if (formatIndex == 0) cut.compress(Bitmap.CompressFormat.PNG, 100, it)
        else cut.compress(Bitmap.CompressFormat.JPEG, 95, it)
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "com.changebg.fileprovider", f)
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = if (formatIndex == 0) "image/png" else "image/jpeg"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(intent, "分享到"))
}

@Composable
private fun ShareTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, bg: Color, fg: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Ink3)
    }
}
