package com.sparkbox.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkbox.ui.theme.IosRadius
import com.sparkbox.ui.theme.IosSpacing
import com.sparkbox.ui.theme.IosTheme

/**
 * iOS 分组列表（Inset Grouped List）。
 *
 * 结构照 iOS 设置类页面：组标题（13sp 次级灰）→ 圆角 12dp 白色卡片 → 组内行之间
 * 一条 0.5dp 分隔线且左侧内缩 16dp → 组脚注（可选）。
 * 注意：本组件不带左右外边距，由调用方给（一般 padding(horizontal = 16.dp)）。
 */

/** 分组列表容器。 */
@Composable
fun IosListSection(
    title: String? = null,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = IosTheme.colors
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = IosSpacing.md,
                        end = IosSpacing.md,
                        top = 18.dp,
                        bottom = 7.dp
                    ),
                style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(IosRadius.card))
                .background(palette.secondarySystemGroupedBackground),
            content = content
        )
        if (footer != null) {
            Text(
                text = footer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = IosSpacing.md,
                        end = IosSpacing.md,
                        top = 7.dp,
                        bottom = 18.dp
                    ),
                style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel)
            )
        }
    }
}

/**
 * 分组列表里的一行。
 *
 * @param label 主标题（17sp）
 * @param subtitle 副标题（13sp 次级灰，可用 [subtitleColor] 覆盖成红色告警色）
 * @param leading 左侧图标 / 头像
 * @param showDivider 是否在**本行上方**画分隔线；组内第一行传 false
 * @param chevron 右侧是否显示 iOS 风格的 ›
 * @param onClick 点击回调，null 表示不可点（不显示按压反馈）
 * @param trailing 右侧内容（状态胶囊、开关、数值等）
 */
@Composable
fun IosListRow(
    label: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    showDivider: Boolean = true,
    chevron: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = IosTheme.colors
    val interactionSource = remember { MutableInteractionSource() }

    Column(modifier.fillMaxWidth()) {
        // 分隔线在行上方绘制：这样组内第一行不画、最后一行后面不留线，与 iOS 一致
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = IosSpacing.separatorInset),
                thickness = 0.5.dp,
                color = palette.separator
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        // indication = null：iOS 列表行没有 Material 波纹
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = enabled,
                            onClick = onClick
                        )
                    } else {
                        Modifier
                    }
                )
                .defaultMinSize(minHeight = IosSpacing.rowMinHeight)
                .padding(horizontal = IosSpacing.md, vertical = IosSpacing.rowVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = IosTheme.typography.body.copy(color = palette.label),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        modifier = Modifier.padding(top = 2.dp),
                        style = IosTheme.typography.footnote.copy(
                            color = subtitleColor ?: palette.secondaryLabel
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
            if (chevron) {
                Spacer(Modifier.width(6.dp))
                IosChevron(color = palette.tertiaryLabel)
            }
        }
    }
}

/** 列表行右侧的 › 箭头，用 Canvas 画两条圆头线，避免引入图标依赖。 */
@Composable
fun IosChevron(
    modifier: Modifier = Modifier,
    color: Color = IosTheme.colors.tertiaryLabel
) {
    Canvas(modifier.size(width = 8.dp, height = 13.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/** 组标题，单独拿出来给自绘卡片的页面复用。 */
@Composable
fun IosSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = IosSpacing.md, end = IosSpacing.md, top = 18.dp, bottom = 7.dp),
        style = IosTheme.typography.footnote.copy(color = IosTheme.colors.secondaryLabel)
    )
}

/** 组脚注，单独拿出来给自绘卡片的页面复用。 */
@Composable
fun IosSectionFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = IosSpacing.md, end = IosSpacing.md, top = 7.dp, bottom = 18.dp),
        style = IosTheme.typography.footnote.copy(color = IosTheme.colors.secondaryLabel)
    )
}

/** 行内的小号数值文字（右侧次要信息，15sp 次级灰）。 */
@Composable
fun IosRowValue(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(
        text = text,
        modifier = modifier,
        style = IosTheme.typography.subheadline.copy(
            color = color ?: IosTheme.colors.secondaryLabel
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** 行内图标位：给列表行用的 28dp 方形色底图标占位（无图标资源时显示首字）。 */
@Composable
fun IosListIcon(
    symbol: String,
    modifier: Modifier = Modifier,
    tint: Color = IosTheme.colors.systemBlue
) {
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = IosTheme.typography.subheadline.copy(color = tint),
            fontSize = 14.sp
        )
    }
}

/** 供自绘卡片使用的行分隔线（0.5dp，左内缩 16dp）。 */
@Composable
fun IosRowDivider(modifier: Modifier = Modifier, startInset: Boolean = true) {
    HorizontalDivider(
        modifier = if (startInset) {
            modifier.padding(start = IosSpacing.separatorInset)
        } else {
            modifier
        },
        thickness = 0.5.dp,
        color = IosTheme.colors.separator
    )
}
