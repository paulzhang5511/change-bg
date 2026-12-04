package com.changebg

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.changebg.core.BatchItem
import com.changebg.core.CherryState
import com.changebg.core.ImageUtils
import com.changebg.core.Route
import com.changebg.ui.screens.BatchScreen
import com.changebg.ui.screens.BgColorScreen
import com.changebg.ui.screens.BgImageScreen
import com.changebg.ui.screens.EditorScreen
import com.changebg.ui.screens.ExportScreen
import com.changebg.ui.screens.HomeScreen
import com.changebg.ui.screens.IdPhotoScreen
import com.changebg.ui.screens.LaunchScreen
import com.changebg.ui.screens.OnboardingScreen
import com.changebg.ui.screens.PickerScreen
import com.changebg.ui.screens.ProcessingScreen
import com.changebg.ui.screens.RefineScreen
import com.changebg.ui.screens.SettingsScreen
import com.changebg.ui.screens.WorksScreen
import com.changebg.ui.theme.CherryTheme
import com.changebg.ui.theme.PinkDeep
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var state: CherryState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        state = CherryState(applicationContext)
        state.warmUp()
        state.refreshModelReady()
        setContent {
            CherryTheme {
                AppRoot(state)
            }
        }
    }
}

@Composable
private fun AppRoot(state: CherryState) {
    val context = LocalContext.current
    val scope = remember { state.scope }

    fun startProcess(uri: Uri, label: String) {
        state.resetForNewTask()
        state.route = Route.Processing
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching { ImageUtils.loadSampled(context, uri, 1600) }.getOrNull()
            }
            if (bmp == null) {
                state.running = false
                state.say("图片读取失败")
                state.route = Route.Picker
                return@launch
            }
            state.process(bmp, label, onDone = { })
        }
    }

    fun startProcessBitmap(bmp: Bitmap, label: String) {
        state.resetForNewTask()
        state.route = Route.Processing
        state.process(bmp, label, onDone = { })
    }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) startProcess(uri, "相册照片")
    }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) {
            val items = uris.map { BatchItem(it, "IMG_${System.currentTimeMillis() % 10000}.jpg") }
            state.batch = (state.batch + items).take(50)
            state.route = Route.Batch
        }
    }
    val batchBgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching { ImageUtils.loadSampled(context, uri, 1400) }.getOrNull()
                }
                if (bmp != null) {
                    state.batchBgImage = bmp
                    state.say("已选择批量背景图")
                }
            }
        }
    }
    var cameraUri by remember { androidx.compose.runtime.mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) startProcess(uri, "相机照片")
    }

    fun pickFromGallery() {
        singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun takePhoto() {
        val file = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "com.changebg.fileprovider", file)
        cameraUri = uri
        cameraLauncher.launch(uri)
    }

    // 返回键：逐级回退
    BackHandler(enabled = state.route !in listOf(Route.Splash, Route.Home)) {
        state.route = when (state.route) {
            Route.Onboarding -> Route.Home
            Route.Picker, Route.Batch, Route.Works, Route.Settings -> Route.Home
            Route.IdPhoto -> Route.Home
            Route.Processing -> Route.Picker
            Route.Editor -> Route.Home
            Route.BgColor, Route.BgImage, Route.Refine -> Route.Editor
            Route.Export -> Route.Editor
            else -> Route.Home
        }
    }

    Box(Modifier.fillMaxSize().background(com.changebg.ui.theme.Bg)) {
        when (state.route) {
            Route.Splash -> LaunchScreen(state) {
                state.route = if (state.onboarded) Route.Home else Route.Onboarding
            }
            Route.Onboarding -> OnboardingScreen(state) { state.route = Route.Home }

            Route.Home -> HomeScreen(
                state = state,
                onPickGallery = { state.route = Route.Picker },
                onPickCamera = { takePhoto() },
                onOpenWorks = { state.route = Route.Works },
                onOpenSettings = { state.route = Route.Settings },
                onOpenBatch = {
                    state.route = Route.Batch
                },
                onOpenIdPhoto = {
                    if (state.cutout != null) {
                        state.route = Route.IdPhoto
                    } else {
                        state.pendingIdPhoto = true
                        state.route = Route.Picker
                    }
                },
            )

            Route.Picker -> PickerScreen(
                state = state,
                onBack = { state.route = Route.Home },
                onPickGallery = { pickFromGallery() },
                onPickCamera = { takePhoto() },
                onStartProcess = { bmp, label -> startProcessBitmap(bmp, label) },
                onStartBatch = { uris ->
                    state.batch = uris.map { BatchItem(it, "示例图 ${System.currentTimeMillis() % 1000}") }
                    state.route = Route.Batch
                },
            )

            Route.Processing -> ProcessingScreen(
                state = state,
                onCancel = {
                    state.running = false
                    state.route = Route.Home
                },
                onDone = {
                    state.route = if (state.pendingIdPhoto) {
                        state.pendingIdPhoto = false
                        Route.IdPhoto
                    } else {
                        Route.Editor
                    }
                },
            )

            Route.Editor -> EditorScreen(
                state = state,
                onBack = { state.route = Route.Home },
                onBgColor = { state.route = Route.BgColor },
                onBgImage = { state.route = Route.BgImage },
                onRefine = { state.route = Route.Refine },
                onExport = { state.route = Route.Export },
            )

            Route.BgColor -> BgColorScreen(
                state = state,
                onBack = { state.route = Route.Editor },
                onPickImage = { state.route = Route.BgImage },
                onApply = {
                    val cut = state.edited ?: state.cutout
                    if (cut != null) {
                        val composited = ImageUtils.compositeOnColor(cut, state.bgColor)
                        state.addWork(composited, state.bgColor, "换底色")
                        state.say("已应用纯色背景")
                    }
                    state.route = Route.Editor
                },
            )

            Route.BgImage -> BgImageScreen(
                state = state,
                onBack = { state.route = Route.Editor },
                onPickGallery = { pickFromGallery() },
                onApply = {
                    val cut = state.edited ?: state.cutout
                    val bg = state.bgImage
                    if (cut != null && bg != null) {
                        state.addWork(ImageUtils.compositeOnImage(cut, bg), null, "图片背景")
                        state.say("已应用图片背景")
                    }
                    state.route = Route.Editor
                },
            )

            Route.Refine -> RefineScreen(state) { state.route = Route.Editor }

            Route.IdPhoto -> IdPhotoScreen(
                state = state,
                onBack = { state.route = Route.Home },
                onPickGallery = { pickFromGallery() },
            )

            Route.Export -> ExportScreen(
                state = state,
                onBack = { state.route = Route.Editor },
                onSaved = { state.route = Route.Works },
            )

            Route.Batch -> BatchScreen(
                state = state,
                onBack = { state.route = Route.Home },
                onPickMore = { multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onExport = { state.route = Route.Works },
                onPickBgImage = { batchBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            )

            Route.Works -> WorksScreen(
                state = state,
                onBack = { state.route = Route.Home },
                onOpen = { work -> state.openWork(work) },
                onOpenSettings = { state.route = Route.Settings },
            )

            Route.Settings -> SettingsScreen(
                state,
                onBack = { state.route = Route.Home },
                onOpenWorks = { state.route = Route.Works },
                onOpenHome = { state.route = Route.Home },
            )
        }

        // 轻提示
        state.toast?.let { msg ->
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PinkDeep)
                }
            }
        }
    }
}

