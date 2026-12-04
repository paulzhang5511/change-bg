package com.changebg.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 设计稿「Macaron Light」色板 —— 与 design/樱桃抠图-高保真设计.html 一一对应。
 * 全部为浅色，无纯黑与深色块；正文使用暖紫棕。
 *
 * 主色是一组可切换的顶层状态：切换主题时直接改这几个变量，所有页面会在同一帧重组，
 * 调用方仍然写 `Pink` / `PinkDeep` 即可，不需要 CompositionLocal 或改造每个页面。
 */
var Pink by mutableStateOf(Color(0xFFFF7FA5))          // primary 主色
var PinkDeep by mutableStateOf(Color(0xFFF2568A))      // 强调/渐变
var PinkSoft by mutableStateOf(Color(0xFFFFC2D4))      // 边框
var PinkPale by mutableStateOf(Color(0xFFFFE4EE))      // 选中底
var Bg by mutableStateOf(Color(0xFFFFF6F9))            // 页面背景
var Line by mutableStateOf(Color(0xFFF6E3EB))          // 分隔线

val Card = Color(0xFFFFFFFF)
val Cream = Color(0xFFFFF9F3)

val Mint = Color(0xFF8FDDBE)
val MintPale = Color(0xFFE2F7EE)
val MintInk = Color(0xFF2E9E75)
val MintLine = Color(0xFFCBEDDE)

val Lav = Color(0xFFB9A3F0)
val LavPale = Color(0xFFEFE9FC)
val LavInk = Color(0xFF7A5FD0)

val Butter = Color(0xFFFFD98E)
val ButterPale = Color(0xFFFFF3DC)
val ButterInk = Color(0xFFC08A2D)

val Sky = Color(0xFF8FC7EE)
val SkyPale = Color(0xFFE3F2FC)
val SkyInk = Color(0xFF3D85B8)

val Ink = Color(0xFF5C4451)
val Ink2 = Color(0xFF8A7280)
val Ink3 = Color(0xFFB9A5B0)

/** 马卡龙色卡（换背景用，属于内容色，不随主题变化） */
val MacaronSwatches = listOf(
    Color(0xFFF8C8DC), // 草莓粉
    Color(0xFFFF9EBB), // 珊瑚粉
    Color(0xFFFFE29A), // 奶油黄
    Color(0xFFA8E6CF), // 薄荷绿
    Color(0xFFA9D9F5), // 天空蓝
    Color(0xFFC9B6F5), // 香芋紫
    Color(0xFFFFFFFF), // 纯白
    Color(0xFFF5F0EB), // 燕麦灰
)

/** 主题预设：主色 + 页面底色都跟着走，保持浅色系。 */
data class ThemePreset(
    val id: String,
    val title: String,
    val swatch: Color,
    val pink: Color,
    val deep: Color,
    val soft: Color,
    val pale: Color,
    val bg: Color,
    val line: Color,
)

val ThemePresets = listOf(
    ThemePreset("strawberry", "草莓粉", Color(0xFFFF7FA5), Color(0xFFFF7FA5), Color(0xFFF2568A), Color(0xFFFFC2D4), Color(0xFFFFE4EE), Color(0xFFFFF6F9), Color(0xFFF6E3EB)),
    ThemePreset("mint", "薄荷绿", Color(0xFF8FDDBE), Color(0xFF86D6BA), Color(0xFF3FAE85), Color(0xFFBFEBD9), Color(0xFFE4F7EF), Color(0xFFF4FBF8), Color(0xFFDFF1E9)),
    ThemePreset("taro", "香芋紫", Color(0xFFB9A3F0), Color(0xFFB49DF6), Color(0xFF7C5FD6), Color(0xFFDCD2FA), Color(0xFFEFE9FC), Color(0xFFF8F6FF), Color(0xFFEDE5FA)),
    ThemePreset("sky", "天空蓝", Color(0xFF8FC7EE), Color(0xFF86C3F2), Color(0xFF3F86BE), Color(0xFFC4E2F7), Color(0xFFE7F3FC), Color(0xFFF5FAFE), Color(0xFFDCEEFA)),
    ThemePreset("butter", "奶油黄", Color(0xFFFFD98E), Color(0xFFFFC97A), Color(0xFFC08A2D), Color(0xFFFDECC6), Color(0xFFFFF3DC), Color(0xFFFFFBF3), Color(0xFFF7E9D2)),
)

fun applyTheme(preset: ThemePreset) {
    Pink = preset.pink
    PinkDeep = preset.deep
    PinkSoft = preset.soft
    PinkPale = preset.pale
    Bg = preset.bg
    Line = preset.line
}

fun themeById(id: String?): ThemePreset = ThemePresets.firstOrNull { it.id == id } ?: ThemePresets[0]
