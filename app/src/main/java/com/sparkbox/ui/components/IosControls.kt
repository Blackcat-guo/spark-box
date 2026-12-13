package com.sparkbox.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sparkbox.ui.theme.IosRadius
import com.sparkbox.ui.theme.IosSize
import com.sparkbox.ui.theme.IosSpacing
import com.sparkbox.ui.theme.IosTheme

/**
 * 按钮外观。
 *
 * 对应 iOS 的几种按钮层级：
 * - [Filled]      主操作，实心蓝底白字（如「保存」「开始发送」）
 * - [Tinted]      次要操作，蓝色淡底蓝字（如「全选」）
 * - [Plain]       最轻，无底色纯蓝字（如「换一个」）
 * - [Destructive] 危险操作，实心红底白字（如「删除账号」）
 */
enum class IosButtonStyle { Filled, Tinted, Plain, Destructive }

/**
 * iOS 风格按钮。
 *
 * 高度固定 [IosSize.buttonHeight]（50dp，接近 iOS 的 50pt 主按钮），
 * 圆角 [IosRadius.button]，按下时整块变暗（用 alpha 模拟，无涟漪）。
 *
 * @param loading 为 true 时显示转圈并禁用点击，避免重复提交。
 */
@Composable
fun IosButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: IosButtonStyle = IosButtonStyle.Filled,
    enabled: Boolean = true,
    loading: Boolean = false,
    leading: (@Composable () -> Unit)? = null
) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    val interactionSource = remember { MutableInteractionSource() }
    val active = enabled && !loading

    val container: Color = when (style) {
        IosButtonStyle.Filled -> palette.systemBlue
        IosButtonStyle.Destructive -> palette.systemRed
        IosButtonStyle.Tinted -> palette.systemBlue.copy(alpha = 0.12f)
        IosButtonStyle.Plain -> Color.Transparent
    }
    val content: Color = when (style) {
        IosButtonStyle.Filled, IosButtonStyle.Destructive -> Color.White
        IosButtonStyle.Tinted, IosButtonStyle.Plain -> palette.systemBlue
    }

    // 禁用时整体降透明度；iOS 里禁用按钮就是「看起来会消失一半」
    val alpha = if (active) 1f else 0.4f

    Row(
        modifier = modifier
            .height(IosSize.buttonHeight)
            .clip(RoundedCornerShape(IosRadius.button))
            .background(container.copy(alpha = container.alpha * alpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = active,
                onClick = onClick
            )
            .padding(horizontal = IosSpacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = content.copy(alpha = alpha)
            )
            Spacer(Modifier.width(IosSpacing.sm))
        } else if (leading != null) {
            leading()
            Spacer(Modifier.width(IosSpacing.xs))
        }
        Text(
            text = text,
            style = typography.body,
            fontWeight = FontWeight.SemiBold,
            color = content.copy(alpha = alpha),
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 无底色的文字按钮，用于「取消」「稍后」这类最轻的操作。 */
@Composable
fun IosTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color? = null
) {
    val palette = IosTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(IosRadius.button))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = IosSpacing.sm, vertical = IosSpacing.xs),
        style = IosTheme.typography.body,
        color = (color ?: palette.systemBlue).copy(alpha = if (enabled) 1f else 0.4f)
    )
}

/**
 * iOS 分段控件（UISegmentedControl）。
 *
 * 白色滑块在灰色轨道上平移，配合 220ms 缓动。用于风控模式的「保守 / 平衡」二选一。
 * 选项多于 4 个时会显得拥挤，[compact] 可控字号。
 */
@Composable
fun <T> IosSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (T) -> String = { it.toString() }
) {
    if (options.isEmpty()) return
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    BoxWithConstraints(
        modifier = modifier
            .height(IosSize.segmentHeight)
            .clip(RoundedCornerShape(IosRadius.segment))
            .background(palette.tertiarySystemFill)
    ) {
        val segWidth: Dp = maxWidth / options.size
        val selectedIndex = options.indexOf(selected).coerceAtLeast(0)

        val thumbOffset by animateDpAsState(
            targetValue = segWidth * selectedIndex,
            animationSpec = tween(durationMillis = 220),
            label = "iosSegmentThumb"
        )

        // 滑块画在底层，文字压在上面
        Box(
            Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .padding(2.dp)
                .clip(RoundedCornerShape(IosRadius.segmentThumb))
                .background(palette.secondarySystemGroupedBackground)
        )

        Row(Modifier.fillMaxSize()) {
            options.forEach { option ->
                val isSelected = option == selected
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = enabled,
                            onClick = { onSelect(option) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label(option),
                        style = typography.footnote,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            !enabled -> palette.tertiaryLabel
                            isSelected -> palette.label
                            else -> palette.secondaryLabel
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 大标题页头（iOS 的 Large Title + 可选副标题）。
 *
 * 与 Material 的 TopAppBar 不同：iOS 大标题贴左、字号大、下方留白多。
 */
@Composable
fun IosTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = IosSpacing.pageInset,
                    end = IosSpacing.pageInset,
                    top = IosSpacing.sm
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = typography.largeTitle,
                fontWeight = FontWeight.Bold,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (actions != null) {
                actions()
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                modifier = Modifier.padding(
                    start = IosSpacing.pageInset,
                    end = IosSpacing.pageInset,
                    top = IosSpacing.xxs
                ),
                style = typography.footnote,
                color = palette.secondaryLabel
            )
        }
        Spacer(Modifier.height(IosSpacing.sm))
    }
}

/**
 * iOS 风格确认弹窗（UIAlertController.alert）。
 *
 * 用 Material3 的 AlertDialog 承渲染，但配色/文案排版走 iOS 令牌，
 * 保证和 App 其它部分一致。
 */
@Composable
fun IosAlert(
    title: String,
    message: String,
    confirmText: String = "确定",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = "取消",
    destructive: Boolean = false
) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.secondarySystemGroupedBackground,
        titleContentColor = palette.label,
        textContentColor = palette.secondaryLabel,
        title = {
            Text(
                text = title,
                style = typography.title3,
                fontWeight = FontWeight.SemiBold,
                color = palette.label
            )
        },
        text = {
            Text(
                text = message,
                style = typography.callout,
                color = palette.secondaryLabel
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    style = typography.body,
                    fontWeight = FontWeight.SemiBold,
                    color = if (destructive) palette.systemRed else palette.systemBlue
                )
            }
        },
        dismissButton = if (dismissText != null) {
            {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = dismissText,
                        style = typography.body,
                        color = palette.systemBlue
                    )
                }
            }
        } else null
    )
}

/**
 * 底部动作面板（UIAlertController.actionSheet）。
 *
 * 用底对齐的 Dialog 实现，避免依赖 Material3 的实验性 ModalBottomSheet，
 * 这样在任意 compose-material3 版本上都能编译。
 */
@Composable
fun IosActionSheet(
    title: String?,
    message: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = IosTheme.colors
    val typography = IosTheme.typography

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(IosSpacing.xs)
            ) {
                // 标题块与选项块分开，与 iOS 一致（两者之间留 8dp）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(IosRadius.sheet))
                        .background(palette.secondarySystemGroupedBackground)
                        .padding(vertical = IosSpacing.md, horizontal = IosSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = typography.footnote,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.secondaryLabel,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (message != null) {
                        Spacer(Modifier.height(IosSpacing.xxs))
                        Text(
                            text = message,
                            style = typography.caption,
                            color = palette.tertiaryLabel,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(IosSpacing.sm))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(IosRadius.sheet))
                        .background(palette.secondarySystemGroupedBackground)
                ) {
                    content()
                }
                Spacer(Modifier.height(IosSpacing.sm))
                IosActionSheetCancel(onDismiss)
            }
        }
    }
}

/** 动作面板底部的「取消」条（单独一块，不与选项连在一起）。 */
@Composable
fun IosActionSheetCancel(onDismiss: () -> Unit, text: String = "取消") {
    val palette = IosTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IosSize.buttonHeight)
            .clip(RoundedCornerShape(IosRadius.sheet))
            .background(palette.secondarySystemGroupedBackground)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = IosTheme.typography.body,
            fontWeight = FontWeight.SemiBold,
            color = palette.systemBlue
        )
    }
}

/** 动作面板里的单个选项行；[destructive] 时文字变红。 */
@Composable
fun IosActionSheetItem(
    text: String,
    onClick: () -> Unit,
    destructive: Boolean = false
) {
    val palette = IosTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IosSize.buttonHeight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = IosTheme.typography.body,
            color = if (destructive) palette.systemRed else palette.systemBlue
        )
    }
}

/** 圆点 + 文字的轻量标签，用于分段控件旁的状态提示。 */
@Composable
fun IosDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}
