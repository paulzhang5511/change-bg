package com.changebg.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changebg.core.BatchItem
import com.changebg.core.CherryState
import com.changebg.core.ImageUtils
import com.changebg.core.ModelKind
import com.changebg.ui.components.BadgeLabel
import com.changebg.ui.components.CherryAppBar
import com.changebg.ui.components.CherryTabBar
import com.changebg.ui.components.GradientButton
import com.changebg.ui.components.IconCircle
import com.changebg.ui.components.LabelRow
import com.changebg.ui.components.PillChip
import com.changebg.ui.components.SoftButton
import com.changebg.ui.components.SoftCard
import com.changebg.ui.components.SoftSlider
import com.changebg.ui.components.checkerboard
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.ButterInk
import com.changebg.ui.theme.ButterPale
import com.changebg.ui.theme.Card
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.Line
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.MintLine
import com.changebg.ui.theme.MintPale
import com.changebg.ui.theme.Pink
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkPale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** S11 批量处理 */
@Composable
fun BatchScreen(
    state: CherryState,
    onBack: () -> Unit,
    onPickMore: () -> Unit,
    onExport: () -> Unit,
    onPickBgImage: () -> Unit = {},
) {
    var transparent by remember { mutableStateOf(true) }
    var useImage by remember { mutableStateOf(false) }
    val items = state.batch
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        CherryAppBar(
            title = "批量处理 · ${items.size} 张",
            onBack = onBack,
        ) {
            PillChip(if (state.batchRunning) "处理中" else "已完成", selected = state.batchRunning)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            SoftCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("统一背景", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                    Text(
                        when {
                            useImage -> "图片背景"
                            transparent -> "透明底 PNG"
                            else -> "纯色底"
                        },
                        fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = PinkDeep,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    PillChip("▦ 透明", selected = transparent, onClick = { transparent = true; useImage = false })
                    PillChip("🎨 纯色", selected = !transparent && !useImage, onClick = { transparent = false; useImage = false })
                    PillChip("🏞 图片", selected = useImage, onClick = { transparent = false; useImage = true; onPickBgImage() })
                }
                if (useImage) {
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).border(1.dp, Line, RoundedCornerShape(9.dp)),
                        ) {
                            state.batchBgImage?.let {
                                Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } ?: Box(Modifier.fillMaxSize().background(com.changebg.ui.theme.PinkPale), contentAlignment = Alignment.Center) {
                                Text("＋", fontSize = 14.sp, color = PinkDeep)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.batchBgImage == null) "选择一张背景图，全部照片统一套用" else "已选择背景图 · 点击可更换",
                            fontSize = 10.5.sp, color = Ink3,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SoftCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("总进度", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                    Text("${state.batchDone} / ${items.size}", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = PinkDeep)
                }
                Spacer(Modifier.height(6.dp))
                SoftSlider(
                    value = if (items.isEmpty()) 0f else state.batchDone.toFloat() / items.size,
                    onValueChange = {},
                )
                Text(
                    if (state.batchRunning) "本地处理中 · 可继续使用其他功能" else "点击右下角开始，或继续添加图片",
                    fontSize = 10.5.sp, color = Ink3,
                )
            }
            Spacer(Modifier.height(10.dp))
            items.forEachIndexed { i, item ->
                BatchRow(item, index = i)
                Spacer(Modifier.height(7.dp))
            }
            if (items.size < 50) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Card)
                        .border(1.dp, Line, RoundedCornerShape(14.dp))
                        .clickable { onPickMore() },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, null, tint = PinkDeep, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("继续添加图片", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PinkDeep)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton("清空", modifier = Modifier.weight(1f), onClick = {
                state.batch = emptyList(); state.batchDone = 0
            })
            GradientButton(
                if (state.batchRunning) "处理中…" else "开始批量处理",
                modifier = Modifier.weight(2f),
                enabled = items.isNotEmpty() && !state.batchRunning,
                onClick = {
                    state.runBatch(
                        items, state.bgColor, transparent && !useImage,
                        if (useImage) state.batchBgImage else null,
                    )
                },
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BatchRow(item: BatchItem, index: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(item.uri) {
        thumb = withContext(Dispatchers.IO) {
            runCatching { ImageUtils.loadSampled(context, item.uri, 240) }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Card)
            .border(1.dp, if (item.status == BatchItem.ST_RUNNING) Pink.copy(alpha = .35f) else Line, RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).checkerboard(6.dp)) {
            thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(10.dp))
        Text(item.name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
        when (item.status) {
            BatchItem.ST_DONE -> BadgeLabel("✓ 完成", MintPale, MintInk)
            BatchItem.ST_RUNNING -> BadgeLabel("● 处理中", PinkPale, PinkDeep)
            BatchItem.ST_FAILED -> BadgeLabel("⟳ 重试", ButterPale, ButterInk)
            else -> BadgeLabel("排队", com.changebg.ui.theme.Cream, Ink3)
        }
    }
}

/** S12 作品库 */
@Composable
fun WorksScreen(state: CherryState, onBack: () -> Unit, onOpen: (com.changebg.core.Work) -> Unit, onOpenSettings: () -> Unit = {}) {
    var filter by remember { mutableStateOf(0) }
    var listMode by remember { mutableStateOf(false) }
    var clearOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<com.changebg.core.Work?>(null) }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding()) {
        CherryAppBar(title = "我的作品", leftAlign = true) {
            IconCircle(
                Icons.Rounded.Dataset, size = 32.dp,
                tint = if (listMode) PinkDeep else Ink3,
                onClick = { listMode = !listMode; state.say(if (listMode) "已切换为列表视图" else "已切换为网格视图") },
            )
            IconCircle(Icons.Rounded.Delete, size = 32.dp, onClick = {
                if (state.works.isEmpty()) state.say("还没有作品") else clearOpen = true
            })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip("全部 ${state.works.size}", selected = filter == 0, onClick = { filter = 0 })
                PillChip("透明底", selected = filter == 1, onClick = { filter = 1 })
                PillChip("换底色", selected = filter == 2, onClick = { filter = 2 })
            }
            Spacer(Modifier.height(12.dp))
            if (state.works.isEmpty()) {
                SoftCard {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
                        Icon(Icons.Rounded.Folder, null, tint = Ink3, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("还没有作品", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text("导出或换背景后会自动保存在这里", fontSize = 11.sp, color = Ink3)
                    }
                }
            } else {
                val filtered = when (filter) {
                    1 -> state.works.filter { it.bgColor == null }
                    2 -> state.works.filter { it.bgColor != null }
                    else -> state.works
                }
                if (listMode) {
                    filtered.forEach { work ->
                        WorkRow(work, onOpen = { onOpen(work) }, onDelete = { pendingDelete = work })
                        Spacer(Modifier.height(8.dp))
                    }
                } else {
                    filtered.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { work ->
                                WorkCell(work, Modifier.weight(1f), onClick = { onOpen(work) }, onLongClick = { pendingDelete = work })
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        CherryTabBar(selected = 1, onSelect = { i ->
            if (i == 0) onBack()
            if (i == 2) onOpenSettings()
        })
    }

    if (clearOpen) {
        ConfirmDialog(
            title = "清空全部作品？",
            body = "会删除 ${state.works.size} 个作品记录与本地文件，无法恢复。",
            confirm = "清空",
            onDismiss = { clearOpen = false },
            onConfirm = { state.clearWorks(); clearOpen = false; state.say("已清空作品") },
        )
    }
    pendingDelete?.let { work ->
        ConfirmDialog(
            title = "删除这个作品？",
            body = "${work.title} · ${work.timeLabel}",
            confirm = "删除",
            onDismiss = { pendingDelete = null },
            onConfirm = { state.deleteWork(work); pendingDelete = null; state.say("已删除") },
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text(body, fontSize = 11.sp, color = Ink3, lineHeight = 16.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip("取消", selected = false, modifier = Modifier.weight(1f), onClick = onDismiss)
                PillChip(confirm, selected = true, modifier = Modifier.weight(1f), onClick = onConfirm)
            }
        }
    }
}

@Composable
private fun WorkRow(
    work: com.changebg.core.Work,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    var bmp by remember(work.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(work.id) {
        bmp = withContext(Dispatchers.IO) { runCatching { ImageUtils.loadFile(work.cutPath, 240) }.getOrNull() }
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Card)
            .border(1.dp, Line, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                .then(if (work.bgColor != null) Modifier.background(Color(work.bgColor!!)) else Modifier.checkerboard(6.dp)),
        ) { bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(work.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("${work.timeLabel} · ${work.typeLabel}", fontSize = 10.sp, color = Ink3)
        }
        IconCircle(Icons.Rounded.Delete, size = 30.dp, tint = PinkDeep, onClick = onDelete)
    }
}

@Composable
private fun WorkCell(
    work: com.changebg.core.Work,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    var bmp by remember(work.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(work.id) {
        bmp = withContext(Dispatchers.IO) {
            runCatching { ImageUtils.loadFile(work.cutPath, 420) }.getOrNull()
        }
    }
    Column(
        modifier.pointerInput(work.id) {
            detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick() })
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(16.dp))
                .then(if (work.bgColor != null) Modifier.background(Color(work.bgColor!!)) else Modifier.checkerboard(8.dp))
                .border(1.dp, Line, RoundedCornerShape(16.dp)),
        ) {
            bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Text(work.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 6.dp))
        Text("${work.timeLabel} · ${work.typeLabel}", fontSize = 10.sp, color = Ink3)
    }
}

/** S13 设置 */
@Composable
fun SettingsScreen(state: CherryState, onBack: () -> Unit, onOpenWorks: () -> Unit = {}, onOpenHome: () -> Unit = onBack) {
    var privacyOpen by remember { mutableStateOf(false) }
    var importKind by remember { mutableStateOf<ModelKind?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding()) {
        CherryAppBar(title = "设置", leftAlign = true)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            SoftCard {
                Text("🧠 模型管理", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Spacer(Modifier.height(9.dp))
                ModelKind.entries.forEachIndexed { i, kind ->
                    ModelRow(
                        kind = kind,
                        ready = state.modelReady[kind] == true,
                        isDefault = state.defaultKind == kind,
                        onImport = { importKind = kind },
                        onSetDefault = { state.useModel(kind) },
                    )
                    if (i < ModelKind.entries.size - 1) {
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = .8f)))
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SoftCard {
                Text("🎀 外观", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Spacer(Modifier.height(10.dp))
                Text("主题色", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.changebg.ui.theme.ThemePresets.forEach { preset ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(preset.swatch)
                                .border(
                                    if (preset.id == state.themeId) 2.5.dp else 0.dp,
                                    if (preset.id == state.themeId) Pink else Color.Transparent,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    state.useTheme(preset.id)
                                    state.say("已切换主题：${preset.title}")
                                },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "当前：${com.changebg.ui.theme.themeById(state.themeId).title} · 全部浅色，无深色块",
                    fontSize = 10.sp, color = Ink3,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("界面模式", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
                    Text("☀ 始终浅色", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = PinkDeep)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { privacyOpen = true }
                    .background(MintPale)
                    .border(1.dp, MintLine, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shield, null, tint = MintInk, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("隐私说明", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2E7D5F))
                    Text("无网络权限也可完整使用 · 查看开源许可", fontSize = 10.sp, color = Color(0xFF5FA98B))
                }
                Icon(Icons.Rounded.ArrowBackIosNew, null, tint = Color(0xFF5FA98B), modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.height(12.dp))
            SoftCard {
                LabelRow("vello 画布", if (com.changebg.render.VelloStats.lastMs > 0f) "${"%.1f".format(com.changebg.render.VelloStats.lastMs)} ms / 帧" else "未渲染")
                Spacer(Modifier.height(6.dp))
                Text(
                    "vello_cpu 0.4 纯 CPU 光栅化（场景 + 光栅复用缓冲）；已绘制 ${com.changebg.render.VelloStats.frames} 帧",
                    fontSize = 10.sp, color = Ink3, lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "樱桃抠图 v1.0.0 · 引擎 change-bg (Rust + ONNX Runtime) · 模型 MIT / Apache-2.0 可商用\n本地推理设备：${com.changebg.core.Engine.deviceSummary()}",
                fontSize = 10.sp, color = Ink3, lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
        }
        CherryTabBar(selected = 2, onSelect = { i ->
            if (i == 1) onOpenWorks()
            if (i == 0) onOpenHome()
        })
    }

    importKind?.let { kind ->
        val dir = com.changebg.core.Engine.modelsDir(ctx)
        Dialog(onDismissRequest = { importKind = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp)) {
                Text("导入${kind.title}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "本应用不申请网络权限，模型需手动放入手机（${kind.approxSize}）。\n" +
                        "1. 下载 ${kind.id}.onnx（MIT 许可）\n" +
                        "2. 放到下面这个目录，文件名保持 ${kind.id}.onnx\n" +
                        "3. 点「检查目录」，就绪后即可设为默认",
                    fontSize = 11.sp, color = Ink2, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    dir.absolutePath,
                    fontSize = 10.sp, color = PinkDeep,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PinkPale).padding(9.dp),
                )
                Spacer(Modifier.height(12.dp))
                PillChip("检查目录", onClick = {
                    state.refreshModelReady()
                    val ok = state.modelReady[kind] == true
                    state.say(if (ok) "已导入：${kind.title}" else "目录里还没找到 ${kind.id}.onnx")
                    if (ok) importKind = null
                }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                PillChip("关闭", onClick = { importKind = null }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (privacyOpen) {
        Dialog(onDismissRequest = { privacyOpen = false }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
            ) {
                Text("隐私与开源许可", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "· 抠图、换背景、证件照、批量全部在手机本地计算，不上传任何照片。\n" +
                        "· 应用不申请网络权限，卸载即清除全部数据。\n" +
                        "· 不需要账号，也不含统计 SDK 与广告 SDK。\n" +
                        "· 推理引擎：ONNX Runtime（MIT）。抠图模型：BiRefNet / RMBG（MIT / Apache-2.0，可商用）。\n" +
                        "· 渲染：vello_cpu 0.4（Apache-2.0 / MIT）。",
                    fontSize = 11.sp, color = Ink2, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(14.dp))
                PillChip("知道了", selected = true, modifier = Modifier.fillMaxWidth(), onClick = { privacyOpen = false })
            }
        }
    }
}

@Composable
private fun ModelRow(
    kind: ModelKind,
    ready: Boolean,
    isDefault: Boolean,
    onImport: () -> Unit,
    onSetDefault: () -> Unit,
) {
    val tintBg = when (kind) {
        ModelKind.FAST -> ButterPale
        ModelKind.BALANCED -> com.changebg.ui.theme.LavPale
        else -> PinkPale
    }
    val tint = when (kind) {
        ModelKind.FAST -> ButterInk
        ModelKind.BALANCED -> com.changebg.ui.theme.LavInk
        else -> PinkDeep
    }
    val icon = when (kind) {
        ModelKind.FAST -> Icons.Rounded.Bolt
        ModelKind.BALANCED -> Icons.Rounded.AutoAwesome
        else -> Icons.Rounded.Favorite
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tintBg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(kind.title, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Text(
                if (ready) kind.desc else "${kind.approxSize} · 未导入",
                fontSize = 10.sp, color = Ink3,
            )
        }
        when {
            isDefault -> PillChip("默认 ✓", selected = true)
            ready -> PillChip("设默认", onClick = onSetDefault)
            else -> PillChip("导入", onClick = onImport)
        }
    }
}
