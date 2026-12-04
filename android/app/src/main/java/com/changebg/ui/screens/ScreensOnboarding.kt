package com.changebg.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changebg.core.CherryState
import com.changebg.ui.components.GradientButton
import com.changebg.ui.components.PillChip
import com.changebg.ui.components.SoftSlider
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.LavPale
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.MintLine
import com.changebg.ui.theme.MintPale
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkSoft
import com.changebg.ui.theme.PinkPale
import kotlinx.coroutines.delay

/** S1 启动页 */
@Composable
fun LaunchScreen(state: CherryState, onNext: () -> Unit) {
    LaunchedEffect(state.warm) {
        if (state.warm) {
            delay(800)
            onNext()
        }
    }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.96f, targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "p",
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to Color(0xFFFFE9F1), 0.45f to Bg, 1f to LavPale))
            .statusBarsPadding(),
    ) {
        Column(
            Modifier.fillMaxSize().padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .shadow(22.dp, RoundedCornerShape(30.dp), ambientColor = PinkDeep.copy(alpha = .35f), spotColor = PinkDeep.copy(alpha = .4f))
                    .clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(PinkSoft, PinkDeep))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ContentCut, null, tint = Color.White, modifier = Modifier.size(46.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("樱桃抠图", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Ink)
            Text("CHERRYCUT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink3, letterSpacing = 4.sp)
            Spacer(Modifier.height(26.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
                    .border(1.dp, Color(0xFFF6E3EB), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🍓", fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                Text("照片不出手机 · 本地 AI 抠图", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Ink2)
            }
            Spacer(Modifier.height(44.dp))
            Box(Modifier.width(150.dp)) {
                Column {
                    SoftSlider(value = if (state.warm) 1f else 0.62f, onValueChange = {})
                    Text(
                        if (state.warm) "本地引擎已就绪" else "正在准备快速模型 · 62%",
                        fontSize = 11.sp,
                        color = Ink3,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private data class GuidePage(
    val title: String,
    val desc: String,
    val tint: Color,
    val tintBg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val chips: List<String>,
)

/** S2 隐私与能力引导（3 页） */
@Composable
fun OnboardingScreen(state: CherryState, onDone: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }

    val pages = listOf(
        GuidePage(
            title = "你的照片，只属于你",
            desc = "抠图全程在手机本地完成，不联网上传、无需注册。卸载即带走全部数据。",
            tint = MintInk, tintBg = MintPale, icon = Icons.Rounded.Shield,
            chips = listOf("✓ 无账号", "✓ 无水印", "✓ 免费"),
        ),
        GuidePage(
            title = "快也行，准也行",
            desc = "快速档 4.4MB 秒级出图；遇到长发、复杂背景，一键切到高清档 BiRefNet，发丝级边缘。",
            tint = PinkDeep, tintBg = PinkPale, icon = Icons.Rounded.AutoFixHigh,
            chips = listOf("⚡ 快速档", "💎 均衡档", "✨ 高清档"),
        ),
        GuidePage(
            title = "抠完还能细修",
            desc = "擦除 / 恢复双画笔放大到像素级修边，马卡龙色卡与本地图片随意换底，导出原分辨率 PNG。",
            tint = Color(0xFF7A5FD0), tintBg = LavPale, icon = Icons.Rounded.Style,
            chips = listOf("🖌 双画笔", "🎨 马卡龙色卡", "🏞 图片换底"),
        ),
    )

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            PillChip("跳过", onClick = {
                state.markOnboarded(); onDone()
            })
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val p = pages[page]
            Box(
                Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(40.dp))
                    .background(p.tintBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(p.icon, null, tint = p.tint, modifier = Modifier.size(56.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(p.title, fontSize = 21.sp, fontWeight = FontWeight.Black, color = Ink)
            Spacer(Modifier.height(10.dp))
            Text(p.desc, fontSize = 13.sp, color = Ink2, textAlign = TextAlign.Center, lineHeight = 21.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                p.chips.forEach { c ->
                    PillChip(c, selected = true, color = p.tint, bgColor = p.tintBg)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pages.size) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(if (i == page) 18.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (i == page) com.changebg.ui.theme.Pink else PinkPale)
                )
            }
        }
        GradientButton(
            text = if (page < pages.size - 1) "继续" else "开始使用",
            icon = Icons.Rounded.AutoFixHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(),
        ) {
            if (page < pages.size - 1) page++ else {
                state.markOnboarded(); onDone()
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}
