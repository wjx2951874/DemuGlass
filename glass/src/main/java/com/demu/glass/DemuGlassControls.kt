package com.demu.glass

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 圆形玻璃按钮：返回键、更多、悬浮操作。
 *
 * 点击反馈走 [onClick]，不叠涟漪：涟漪是矩形图案，会在圆角外露出方角。
 */
@Composable
fun DemuGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    style: DemuGlassStyle = DemuGlassStyle(edge = 4.dp, depth = 5.dp, tintAlpha = 0.12f, rim = 1.1f),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .demuGlass(style = style, shape = DemuGlassShape.Circle, backdrop = backdrop)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** 胶囊玻璃条：底栏、日期切换条、工具条。 */
@Composable
fun DemuGlassBar(
    modifier: Modifier = Modifier,
    style: DemuGlassStyle = DemuGlassStyle(edge = 5.dp, depth = 7.dp, tintAlpha = 0.10f),
    backdrop: DemuGlassBackdrop? = rememberDemuGlassBackdrop(style.sourceWidth),
    contentPadding: Dp = 6.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .demuGlass(style = style, shape = DemuGlassShape.Capsule, backdrop = backdrop)
            .defaultMinSize(minHeight = 42.dp)
            .padding(horizontal = contentPadding, vertical = contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
