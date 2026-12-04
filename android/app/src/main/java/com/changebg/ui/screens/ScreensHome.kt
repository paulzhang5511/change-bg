package com.changebg.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changebg.core.CherryState
import com.changebg.core.ImageUtils
import com.changebg.core.Route
import com.changebg.ui.components.BadgeLabel
import com.changebg.ui.components.CherryTabBar
import com.changebg.ui.components.GradientButton
import com.changebg.ui.components.IconCircle
import com.changebg.ui.components.PillChip
import com.changebg.ui.components.SoftButton
import com.changebg.ui.components.SoftCard
import com.changebg.ui.components.checkerboard
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.ButterInk
import com.changebg.ui.theme.ButterPale
import com.changebg.ui.theme.Card
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.LavInk
import com.changebg.ui.theme.LavPale
import com.changebg.ui.theme.Line
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.MintLine
import com.changebg.ui.theme.MintPale
import com.changebg.ui.theme.Pink
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkPale
import com.changebg.ui.theme.PinkSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** S3 首页 */
@Composable
fun HomeScreen(
    state: CherryState,
    onPickGallery: () -> Unit,
    onPickCamera: () -> Unit,
    onOpenWorks: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBatch: () -> Unit,
    onOpenIdPhoto: () -> Unit = {},
) {
    var sampleThumbs by remember { mutableStateOf<List<android.graphics.Bitmap>>(emptyList()) }
    var workThumbs by remember { mutableStateOf<List<android.graphics.Bitmap>>(emptyList()) }

    LaunchedEffect(state.works) {
        sampleThumbs = withContext(Dispatchers.IO) {
            listOfNotNull(
                runCatching { ImageUtils.loadAsset(state.appContext, "samples/precut_portrait.png", 420) }.getOrNull(),
                runCatching { ImageUtils.loadAsset(state.appContext, "samples/precut_hard.png", 420) }.getOrNull(),
            )
        }
        workThumbs = withContext(Dispatchers.IO) {
            state.works.take(4).mapNotNull { w ->
                runCatching { ImageUtils.loadFile(w.cutPath, 420) }.getOrNull()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to PinkPale, 0.4f to Bg, 1f to Bg))
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(PinkSoft, PinkDeep))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ContentCut, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(8.dp))
            Text("樱桃抠图", fontSize = 16.sp, fontWeight = FontWeight.Black, color = PinkDeep)
            Spacer(Modifier.weight(1f))
            IconCircle(Icons.Rounded.Tune, onClick = onOpenSettings, size = 32.dp)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            // Hero
            Column(
                Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(18.dp), ambientColor = Pink.copy(alpha = .14f), spotColor = Pink.copy(alpha = .16f))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(listOf(PinkPale, Bg)))
                    .border(1.dp, PinkSoft, RoundedCornerShape(18.dp))
                    .padding(16.dp),
            ) {
                Text("一键移除背景 ✨", fontSize = 19.sp, fontWeight = FontWeight.Black, color = Ink)
                Text("选择照片，AI 自动抠出发丝级边缘", fontSize = 11.5.sp, color = Ink2)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton("相册选图", icon = Icons.Rounded.PhotoLibrary, height = 42.dp, modifier = Modifier.weight(1f), onClick = onPickGallery)
                    SoftButton("拍照", icon = Icons.Rounded.CameraAlt, height = 42.dp, modifier = Modifier.weight(1f), onClick = onPickCamera)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickEntry("换个背景", "纯色 · 图片", Icons.Rounded.Style, LavPale, LavInk, Modifier.weight(1f)) { onPickGallery() }
                QuickEntry("批量处理", "最多 50 张", Icons.Rounded.Dataset, MintPale, MintInk, Modifier.weight(1f)) { onOpenBatch() }
                QuickEntry("证件照", "一寸 · 二寸", Icons.Rounded.Badge, ButterPale, ButterInk, Modifier.weight(1f)) {
                    onOpenIdPhoto()
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("最近作品", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f))
                Text("全部 ›", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PinkDeep,
                    modifier = Modifier.clickable { onOpenWorks() })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                val thumbs = workThumbs.ifEmpty { sampleThumbs }
                thumbs.take(2).forEach { bmp ->
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.8f)
                            .clip(RoundedCornerShape(14.dp))
                            .checkerboard(7.dp)
                            .border(1.dp, Line, RoundedCornerShape(14.dp)),
                    ) {
                        Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(0.8f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Card)
                        .border(1.dp, Line, RoundedCornerShape(14.dp))
                        .clickable { onPickGallery() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Add, null, tint = Ink3, modifier = Modifier.size(20.dp))
                        Text("新建", fontSize = 11.sp, color = Ink3)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MintPale)
                    .border(1.dp, MintLine, RoundedCornerShape(14.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shield, null, tint = MintInk, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    if (state.warm) "本地模式已开启 · 照片不会离开手机" else "正在初始化本地引擎…",
                    fontSize = 11.sp, color = Color(0xFF2E7D5F), fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        CherryTabBar(selected = 0, onSelect = { i ->
            when (i) {
                1 -> onOpenWorks()
                2 -> onOpenSettings()
            }
        })
    }
}

@Composable
private fun QuickEntry(
    title: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tintBg: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Card)
            .border(1.dp, Line, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tintBg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Text(sub, fontSize = 11.sp, color = Ink3)
    }
}

/** S4 相册选择器（内置示例 + 作品 + 系统相册导入；多选进入批量） */
@Composable
fun PickerScreen(
    state: CherryState,
    onBack: () -> Unit,
    onPickGallery: () -> Unit,
    onPickCamera: () -> Unit,
    onStartProcess: (android.graphics.Bitmap, String) -> Unit,
    onStartBatch: (List<android.net.Uri>) -> Unit,
) {
    var samples by remember { mutableStateOf<List<Pair<String, android.graphics.Bitmap>>>(emptyList()) }
    var multi by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(Unit) {
        samples = withContext(Dispatchers.IO) {
            listOf(
                "职业照" to "samples/portrait.jpg",
                "长发人像" to "samples/clean.jpg",
                "海边风景" to "samples/beach.jpg",
            ).mapNotNull { (name, asset) ->
                runCatching { name to ImageUtils.loadAsset(state.appContext, asset, 1600) }.getOrNull()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(Icons.Rounded.ArrowBack, onClick = onBack, size = 32.dp)
            Text("选择照片", Modifier.weight(1f), fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = Ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            PillChip(if (multi) "已选 ${selected.size}" else "多选", selected = multi, onClick = { multi = !multi; selected = emptySet() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            var cat by remember { mutableStateOf(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("全部", "人像", "风景").forEachIndexed { i, label ->
                    PillChip(label, selected = cat == i, onClick = { cat = i })
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("今天 · 内置样例", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink3)
            Spacer(Modifier.height(6.dp))
            val visible = samples.filter {
                when (cat) {
                    1 -> it.first.contains("人像") || it.first.contains("职业照")
                    2 -> it.first.contains("风景")
                    else -> true
                }
            }
            // 样例 + 系统相册 + 拍照，按 3 列排布
            val slots: List<Any?> = visible.map { it as Any? } + listOf("album", "camera")
            slots.chunked(3).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    rowItems.forEach { slot ->
                        when (slot) {
                            null -> Box(Modifier.weight(1f).aspectRatio(1f))
                            is Pair<*, *> -> {
                                @Suppress("UNCHECKED_CAST")
                                val p = slot as Pair<String, android.graphics.Bitmap>
                                GridCell(
                                    bmp = p.second,
                                    selected = selected.contains(p.first),
                                    multi = multi,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (multi) {
                                        selected = if (selected.contains(p.first)) selected - p.first else selected + p.first
                                    } else onStartProcess(p.second, p.first)
                                }
                            }
                            "album" -> Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFFFFE5A0), Color(0xFFFFC2D4))))
                                    .clickable { onPickGallery() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.PhotoLibrary, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text("系统相册", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            "camera" -> Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFFB8E6D9), Color(0xFFA9D9F5))))
                                    .clickable { onPickCamera() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.height(4.dp))
                                    Text("拍照", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            else -> Box(Modifier.weight(1f).aspectRatio(1f))
                        }
                    }
                    repeat((3 - rowItems.size).coerceAtLeast(0)) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                    }
                }
                Spacer(Modifier.height(7.dp))
            }

            if (state.works.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("我的作品", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink3)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    state.works.take(3).forEach { w ->
                        var bmp by remember(w.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
                        LaunchedEffect(w.id) {
                            bmp = withContext(Dispatchers.IO) { runCatching { ImageUtils.loadFile(w.cutPath, 420) }.getOrNull() }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .checkerboard(6.dp)
                                .border(1.dp, Line, RoundedCornerShape(12.dp))
                                .clickable { state.openWork(w) },
                        ) {
                            bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                    }
                    repeat((3 - state.works.take(3).size).coerceAtLeast(0)) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Card)
                .border(1.dp, Line, RoundedCornerShape(16.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已选 ${selected.size} 张",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (multi) {
                GradientButton("开始批量", icon = Icons.Rounded.ContentCut, height = 34.dp,
                    enabled = selected.isNotEmpty(),
                    onClick = {
                        val chosen = samples.filter { selected.contains(it.first) }
                        onStartBatch(chosen.map { uriOfAsset(state.appContext, it.second) })
                    })
            } else {
                GradientButton("相册选图", icon = Icons.Rounded.ContentCut, height = 34.dp, onClick = onPickGallery)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** 内置样例没有 Uri，这里借缓存文件生成临时 Uri 供批量队列使用。 */
private fun uriOfAsset(context: android.content.Context, bmp: android.graphics.Bitmap): android.net.Uri {
    val f = java.io.File(context.cacheDir, "tmp_${bmp.hashCode()}.png")
    ImageUtils.savePng(bmp, f)
    return android.net.Uri.fromFile(f)
}

@Composable
private fun GridCell(
    bmp: android.graphics.Bitmap?,
    selected: Boolean,
    multi: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) Pink else Line, RoundedCornerShape(12.dp))
            .clickable { onClick() },
    ) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (multi) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) Pink else Color.White)
                    .border(1.5.dp, if (selected) Pink else PinkSoft, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}
