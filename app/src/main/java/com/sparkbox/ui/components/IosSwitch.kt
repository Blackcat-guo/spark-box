package com.sparkbox.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sparkbox.ui.theme.IosSize
import com.sparkbox.ui.theme.IosTheme

/**
 * iOS 开关（模拟 UISwitch）。
 *
 * 尺寸 52×32dp（UISwitch 是 51×31pt），轨道为胶囊、拇指 28dp 纯白无阴影，
 * 关闭态轨道用 iOS 的 systemFill（rgba(120,120,128,0.20)），打开态是 systemGreen。
 * 切换时拇指位移与轨道颜色用同一段 180ms 动画一起走。
 *
 * 刻意不用 Material3 的 Switch：它的轨道是描边 + 拇指带阴影 + 尺寸 52×32 但内边距不同，
 * 一眼就不是 iOS。
 *
 * 对外签名与 v0.1 的 IosSwitch(checked, onCheckedChange) 兼容（新增参数都有默认值），
 * 所以设置页的 `IosSwitch(state.retryEnabled, onRetryEnabled)` 不需要改。
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = IosTheme.colors

    // 0f = 关，1f = 开；拇指位置与轨道颜色共用这个值，保证过渡一致
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "iosSwitchThumb"
    )

    val trackColor = lerp(palette.systemFill, palette.systemGreen, position)
    val interactionSource = remember { MutableInteractionSource() }

    // 拇指可移动距离 = 轨道宽 - 拇指直径 - 左右各 2dp 内缩
    val thumbInset = IosSize.switchThumbInset
    val travel = IosSize.switchWidth - IosSize.switchThumb - thumbInset * 2

    Box(
        modifier = modifier
            .size(width = IosSize.switchWidth, height = IosSize.switchHeight)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(CircleShape) // 52×32 的胶囊
            .background(trackColor)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null, // iOS 开关没有 Material 波纹
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset(x = thumbInset + travel * position)
                .size(IosSize.switchThumb)
                .background(Color.White, CircleShape)
        )
    }
}
