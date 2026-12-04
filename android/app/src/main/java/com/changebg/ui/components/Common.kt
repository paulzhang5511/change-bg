package com.changebg.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changebg.ui.theme.Bg
import com.changebg.ui.theme.Card
import com.changebg.ui.theme.Ink
import com.changebg.ui.theme.Ink2
import com.changebg.ui.theme.Ink3
import com.changebg.ui.theme.Line
import com.changebg.ui.theme.Mint
import com.changebg.ui.theme.MintInk
import com.changebg.ui.theme.Pink
import com.changebg.ui.theme.PinkDeep
import com.changebg.ui.theme.PinkPale
import com.changebg.ui.theme.PinkSoft

/** 主按钮渐变：从强调色到「强调+主色」中间调，保证白字对比度 ≥3:1（浅色主题也成立）。 */
val PinkBrush: Brush
    get() = Brush.horizontalGradient(listOf(PinkDeep, lerp(PinkDeep, Pink, .5f)))
val MintBrush: Brush
    get() = Brush.horizontalGradient(listOf(Color(0xFF3FAE85), Color(0xFF5CC9A0)))

/** 页面底色：顶部粉雾 → 奶油底 → 香芋淡紫，对应设计稿 body 的多点径向渐变。 */
@Composable
fun CherryPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to lerp(PinkPale, Color.White, .35f),
                    0.45f to Bg,
                    1f to Bg,
                )
            ),
        content = content,
    )
}

/** 棋盘格透明底（对应设计稿 .checker） */
fun Modifier.checkerboard(cell: Dp = 9.dp): Modifier = drawBehind {
    val s = cell.toPx()
    val cols = (size.width / s).toInt() + 1
    val rows = (size.height / s).toInt() + 1
    drawRect(Color(0xFFFBF7FA))
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            if ((r + c) % 2 == 0) {
                drawRect(
                    color = Color(0xFFEFE7EC),
                    topLeft = Offset(c * s, r * s),
                    size = Size(s, s),
                )
            }
        }
    }
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    color: Color = Card,
    borderColor: Color = Line,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(corner), ambientColor = Pink.copy(alpha = .10f), spotColor = Pink.copy(alpha = .12f))
            .clip(RoundedCornerShape(corner))
            .background(color)
            .border(1.dp, borderColor, RoundedCornerShape(corner))
            .padding(padding),
        content = content,
    )
}

@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    brush: Brush = PinkBrush,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(height)
            .shadow(12.dp, RoundedCornerShape(height / 3.2f), ambientColor = PinkDeep.copy(alpha = .28f), spotColor = PinkDeep.copy(alpha = .3f))
            .clip(RoundedCornerShape(height / 3.2f))
            .background(brush)
            .then(if (enabled) Modifier else Modifier.background(Color.White.copy(alpha = .55f)))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.size(if (height < 40.dp) 14.dp else 17.dp))
            Text(text, color = Color.White, fontSize = if (height < 40.dp) 12.sp else 15.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun SoftButton(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 3.2f))
            .background(Color.White)
            .border(1.5.dp, PinkSoft, RoundedCornerShape(height / 3.2f))
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = PinkDeep, modifier = Modifier.size(if (height < 40.dp) 14.dp else 16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = PinkDeep, fontSize = if (height < 40.dp) 12.sp else 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun IconCircle(
    icon: ImageVector,
    onClick: (() -> Unit)? = null,
    size: Dp = 32.dp,
    tint: Color = Ink2,
    bg: Color = Color.White,
    bordered: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 2.9f))
            .background(bg)
            .then(if (bordered) Modifier.border(1.dp, Line, RoundedCornerShape(size / 2.9f)) else Modifier)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size / 2f))
    }
}

@Composable
fun PillChip(
    text: String,
    selected: Boolean = false,
    color: Color = Pink,
    bgColor: Color = PinkPale,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) bgColor else Color.White)
            .border(1.dp, if (selected) color.copy(alpha = .55f) else Line, RoundedCornerShape(999.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = 34.dp)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) PinkDeep else Ink2,
        )
    }
}

@Composable
fun IconPill(
    text: String,
    icon: ImageVector,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) PinkPale else Color.White)
            .border(1.dp, if (selected) PinkSoft else Line, RoundedCornerShape(999.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = 34.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = if (selected) PinkDeep else Ink2, modifier = Modifier.size(13.dp))
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) PinkDeep else Ink2)
    }
}

/** 顶栏：返回按钮 + 居中标题 + 右侧动作，对应设计稿 .appbar */
@Composable
fun CherryAppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    leftAlign: Boolean = false,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconCircle(
                icon = Icons.Rounded.ArrowBack,
                onClick = onBack,
                tint = Ink2,
                size = 36.dp,
            )
        } else if (leftAlign) {
            Spacer(Modifier.width(2.dp))
        }
        Text(
            title,
            modifier = if (leftAlign) Modifier.padding(start = 4.dp) else Modifier.weight(1f),
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Ink,
            textAlign = if (leftAlign) TextAlign.Start else TextAlign.Center,
        )
        if (!leftAlign) Spacer(Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            actions(this)
        }
    }
}

@Composable
fun SoftSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = modifier.fillMaxWidth().height(22.dp),
        colors = SliderDefaults.colors(
            thumbColor = PinkDeep,
            activeTrackColor = Pink,
            inactiveTrackColor = PinkPale,
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        ),
    )
}

@Composable
fun LabelRow(label: String, value: String, valueColor: Color = PinkDeep) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink2)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    }
}

/** 分段控件（纯色 / 图片 / 透明） */
@Composable
fun SegmentControl(
    items: List<String>,
    index: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(13.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items.forEachIndexed { i, label ->
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (i == index) PinkPale else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (i == index) PinkDeep else Ink2,
                )
            }
        }
    }
}

/** 底部导航（首页 / 作品 / 设置） */
@Composable
fun CherryTabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .navigationBarsPadding()
            .drawBehind { drawLine(Line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            Icons.Rounded.Home to "首页",
            Icons.Rounded.Folder to "作品",
            Icons.Rounded.Tune to "设置",
        ).forEachIndexed { i, (icon, label) ->
            Column(
                Modifier.weight(1f).clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, tint = if (i == selected) PinkDeep else Ink2, modifier = Modifier.size(20.dp))
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (i == selected) PinkDeep else Ink2,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(action, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PinkDeep,
                modifier = Modifier.clickable(enabled = onAction != null) { onAction?.invoke() })
        }
    }
}

@Composable
fun DottedDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Line.copy(alpha = .7f))
    )
}

@Composable
fun BadgeLabel(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

@Composable
fun ThumbImage(
    bitmap: android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    checker: Boolean = true,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop,
) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).then(if (checker) Modifier.checkerboard(7.dp) else Modifier)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmapCompat(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

fun android.graphics.Bitmap.asImageBitmapCompat(): androidx.compose.ui.graphics.ImageBitmap =
    this.asImageBitmap()
