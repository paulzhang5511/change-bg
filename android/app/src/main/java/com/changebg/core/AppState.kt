package com.changebg.core

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Route {
    Splash, Onboarding, Home, Picker, Processing, Editor, BgColor, BgImage, Refine, Export,
    Batch, Works, Settings, IdPhoto,
}

data class BatchItem(
    val uri: Uri,
    val name: String,
    val status: Int = ST_QUEUED, // 0 排队 1 处理中 2 完成 3 失败
    val outPath: String? = null,
) {
    companion object {
        const val ST_QUEUED = 0
        const val ST_RUNNING = 1
        const val ST_DONE = 2
        const val ST_FAILED = 3
    }
}

/** 全局 UI 状态（单 Activity，路由用状态机，不引入 Navigation 依赖）。 */
class CherryState(val appContext: Context) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val prefs = appContext.getSharedPreferences("cherry_prefs", Context.MODE_PRIVATE)

    // 主题（多主题切换）
    var themeId by mutableStateOf(prefs.getString("theme", "strawberry") ?: "strawberry")

    var route by mutableStateOf(Route.Splash)
    var onboarded by mutableStateOf(prefs.getString("onboarded", null) != null)
    var warm by mutableStateOf(false)          // 引擎是否完成初始化
    var engineError by mutableStateOf<String?>(null)

    // 当前编辑对象
    var original by mutableStateOf<Bitmap?>(null)
    var cutout by mutableStateOf<Bitmap?>(null)
    var edited by mutableStateOf<Bitmap?>(null)     // 精修后的蒙版图
    var sourceLabel by mutableStateOf("")
    var modelKind by mutableStateOf(ModelKind.FAST)

    // 处理进度
    var running by mutableStateOf(false)
    var stageText by mutableStateOf("准备中")
    var progress by mutableStateOf(0f)

    // 换底参数
    var bgColor by mutableStateOf(0xFFF8C8DC.toInt())
    var bgImage by mutableStateOf<Bitmap?>(null)
    var bgBlur by mutableStateOf(0.12f)
    var bgBright by mutableStateOf(0.04f)
    var feather by mutableStateOf(0)

    // 精修
    var brushSize by mutableStateOf(0.44f)
    var eraseMode by mutableStateOf(true)
    var smartMode by mutableStateOf(false)
    var defringe by mutableStateOf(true)

    // 证件照：选图后直达证件照页
    var pendingIdPhoto by mutableStateOf(false)

    // 作品
    var works by mutableStateOf(WorksRepo.load(appContext))

    // 批量
    var batchBgImage by mutableStateOf<Bitmap?>(null)
    var batch by mutableStateOf(listOf<BatchItem>())
    var batchRunning by mutableStateOf(false)
    var batchDone by mutableStateOf(0)

    // 设置
    var defaultKind by mutableStateOf(
        ModelKind.entries.firstOrNull { it.id == prefs.getString("default_kind", "u2netp") } ?: ModelKind.FAST
    )
    var downloading by mutableStateOf<String?>(null)
    var downloadProgress by mutableStateOf(0f)
    var modelReady by mutableStateOf(mapOf(ModelKind.FAST to true))

    // 提示
    var toast by mutableStateOf<String?>(null)

    fun say(msg: String) {
        toast = msg
        scope.launch {
            kotlinx.coroutines.delay(2200)
            if (toast == msg) toast = null
        }
    }

    init {
        com.changebg.ui.theme.applyTheme(com.changebg.ui.theme.themeById(themeId))
    }

    fun useTheme(id: String) {
        themeId = id
        com.changebg.ui.theme.applyTheme(com.changebg.ui.theme.themeById(id))
        prefs.edit().putString("theme", id).apply()
    }

    fun markOnboarded() {
        onboarded = true
        prefs.edit().putString("onboarded", "v1").apply()
    }

    fun useModel(kind: ModelKind) {
        defaultKind = kind
        prefs.edit().putString("default_kind", kind.id).apply()
    }

    /** 启动即后台加载 ONNX Runtime 与快速档模型，避免首次点击等待。 */
    fun warmUp() {
        scope.launch(Dispatchers.Default) {
            val ok = Engine.init(appContext) && Engine.modelPath(appContext, ModelKind.FAST) != null
            withContext(Dispatchers.Main) {
                warm = ok
                if (!ok) engineError = Engine.error() ?: "引擎初始化失败"
                modelReady = modelReady + (ModelKind.FAST to true)
            }
        }
    }

    fun refreshModelReady() {
        val map = ModelKind.entries.associateWith { Engine.isModelAvailable(appContext, it) }
        modelReady = map
        if (map[defaultKind] != true) useModel(ModelKind.FAST)
    }

    /** 单张抠图：返回透明底结果，同时更新进度。 */
    fun process(
        src: Bitmap,
        label: String,
        onDone: (Bitmap) -> Unit,
        onFail: (String) -> Unit = {},
    ) {
        running = true
        progress = 0.02f
        stageText = "准备图片"
        original = src
        sourceLabel = label
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    Engine.cutout(appContext, src, defaultKind) { stage, p ->
                        scope.launch(Dispatchers.Main) {
                            stageText = stage
                            progress = p
                        }
                    }
                }
                cutout = result
                edited = null
                progress = 1f
                stageText = "完成"
                running = false
                onDone(result)
            } catch (t: Throwable) {
                running = false
                engineError = t.message
                onFail(t.message ?: "抠图失败")
            }
        }
    }

    /** 从已完成的抠图直接进入编辑（作品再次打开）。 */
    fun openWork(work: Work) {
        scope.launch(Dispatchers.Default) {
            val cut = ImageUtils.loadFile(work.cutPath, 1600)
            val src = work.srcPath?.let { runCatching { ImageUtils.loadFile(it, 1600) }.getOrNull() }
            withContext(Dispatchers.Main) {
                original = src ?: cut
                cutout = cut
                edited = null
                sourceLabel = work.title
                modelKind = ModelKind.entries.firstOrNull { it.id == work.kindId } ?: ModelKind.FAST
                bgColor = work.bgColor ?: 0xFFF8C8DC.toInt()
                resetEditHistory()
                route = Route.Editor
            }
        }
    }

    fun resetForNewTask() {
        original = null
        cutout = null
        edited = null
        resetEditHistory()
        progress = 0f
        stageText = "准备中"
        running = false
    }

    fun addWork(cut: Bitmap, bg: Int?, type: String, title: String = sourceLabel) {
        val work = WorksRepo.add(appContext, cut, null, modelKind, title.ifBlank { "未命名" }, bg, type)
        works = WorksRepo.load(appContext)
        return
    }

    fun deleteWork(work: Work) {
        WorksRepo.remove(appContext, work)
        works = WorksRepo.load(appContext)
    }

    fun clearWorks() {
        works.forEach { runCatching { java.io.File(it.cutPath).delete() } }
        WorksRepo.clear(appContext)
        works = emptyList()
    }

    // ---- 编辑器撤销 / 重做（作用于 edited 成品）----
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    private val undoStack = mutableListOf<Bitmap?>()
    private val redoStack = mutableListOf<Bitmap?>()

    fun pushEdit() {
        undoStack.add(edited)
        if (undoStack.size > 8) undoStack.removeAt(0)
        redoStack.clear()
        canUndo = true
        canRedo = false
    }

    fun undoEdit() {
        if (undoStack.isEmpty()) return
        redoStack.add(edited)
        edited = undoStack.removeAt(undoStack.size - 1)
        canUndo = undoStack.isNotEmpty()
        canRedo = true
    }

    fun redoEdit() {
        if (redoStack.isEmpty()) return
        undoStack.add(edited)
        edited = redoStack.removeAt(redoStack.size - 1)
        canRedo = redoStack.isNotEmpty()
        canUndo = true
    }

    fun resetEditHistory() {
        undoStack.clear(); redoStack.clear(); canUndo = false; canRedo = false
    }

    fun downloadModel(kind: ModelKind) {
        if (downloading != null) return
        downloading = kind.id
        downloadProgress = 0f
        scope.launch(Dispatchers.IO) {
            val target = java.io.File(Engine.modelsDir(appContext), "${kind.id}.onnx")
            val tmp = java.io.File(Engine.modelsDir(appContext), "${kind.id}.part")
            val ok = Engine.download(kind, tmp) { p ->
                scope.launch(Dispatchers.Main) { downloadProgress = p }
            }
            if (ok && tmp.length() > 1024 * 1024) {
                tmp.renameTo(target)
            } else {
                tmp.delete()
            }
            withContext(Dispatchers.Main) {
                downloading = null
                downloadProgress = 0f
                refreshModelReady()
                say(if (ok) "模型已就绪：${kind.title}" else "下载失败，请检查网络后重试")
            }
        }
    }

    /** 批量：顺序处理队列，逐张更新状态。 */
    fun runBatch(queue: List<BatchItem>, bg: Int?, transparent: Boolean = true, bgImage: Bitmap? = null) {
        batch = queue
        batchRunning = true
        batchDone = 0
        scope.launch {
            var list = queue
            list.indices.forEach { i ->
                list = list.toMutableList().also { it[i] = it[i].copy(status = BatchItem.ST_RUNNING) }
                batch = list
                val item = list[i]
                try {
                    val src = withContext(Dispatchers.Default) {
                        ImageUtils.loadSampled(appContext, item.uri, 1400)
                    }
                    val cut = withContext(Dispatchers.Default) {
                        Engine.cutout(appContext, src, defaultKind)
                    }
                    val out = java.io.File(appContext.filesDir, "works/batch_${System.currentTimeMillis()}.png")
                    val finalBmp = when {
                        transparent -> cut
                        bgImage != null -> ImageUtils.compositeOnImage(cut, bgImage)
                        else -> bg?.let { ImageUtils.compositeOnColor(cut, it) } ?: cut
                    }
                    ImageUtils.savePng(finalBmp, out)
                    WorksRepo.add(
                        appContext, finalBmp, null, defaultKind, item.name, bg,
                        when {
                            transparent -> "透明底"
                            bgImage != null -> "图片背景"
                            else -> "换底色"
                        },
                    )
                    list = list.toMutableList().also {
                        it[i] = it[i].copy(status = BatchItem.ST_DONE, outPath = out.absolutePath)
                    }
                } catch (t: Throwable) {
                    list = list.toMutableList().also { it[i] = it[i].copy(status = BatchItem.ST_FAILED) }
                }
                batch = list
                batchDone = i + 1
            }
            batchRunning = false
            works = WorksRepo.load(appContext)
            say("批量完成：${list.count { it.status == BatchItem.ST_DONE }} / ${list.size} 张")
        }
    }
}
