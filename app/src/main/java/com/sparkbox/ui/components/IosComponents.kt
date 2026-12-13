package com.sparkbox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sparkbox.ui.theme.IosSpacing
import com.sparkbox.ui.theme.IosTheme

/**
 * v0.1 起的通用小组件集合。
 *
 * 这一版全部改成 iOS 外观，但**对外签名保持不变**：
 * 首页 / 记录 / 设置 / 登录 / 诊断五个页面、以及备份/绑定/诊断等子页面都在用
 * [SectionCard] / [IosRow] / [StatusPill]，改外观不能改签名。
 * 新的 iOS 组件见 IosList.kt / IosSwitch.kt / IosButton.kt / IosTopBar.kt 等。
 */

/** 状态胶囊的语气。 */
enum class StatusTone { Success, Warning, Danger, Accent, Muted }

/** 语气对应的颜色，统一走 iOS 语义色。 */
@Composable
private fun toneColor(tone: StatusTone): Color {
    val palette = IosTheme.colors
    return when (tone) {
        StatusTone.Success -> palette.systemGreen
        StatusTone.Warning -> palette.systemOrange
        StatusTone.Danger -> palette.systemRed
        StatusTone.Accent -> palette.systemBlue
        StatusTone.Muted -> palette.secondaryLabel
    }
}

/**
 * 状态胶囊：iOS 风格的「浅色底 + 同色文字」，圆角胶囊，12sp。
 *
 * 旧实现是白字 + 饱和色底（偏 Material），现在改成 iOS 通知/标签那种淡底描字。
 */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone = StatusTone.Muted,
    modifier: Modifier = Modifier
) {
    val color = toneColor(tone)
    Text(
        text = text,
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        style = IosTheme.typography.caption.copy(color = color, fontWeight = FontWeight.Medium),
        maxLines = 1
    )
}

/**
 * 分组卡片（兼容旧调用点的入口）。
 *
 * 签名与 v0.1 一致：`SectionCard(title) { ... }`，内部左右各 16dp 外边距也照旧，
 * 所以已经在用的页面（设置 / 备份 / 绑定 / 诊断）布局不会位移。
 * 内部改成 iOS 分组列表的样子：组标题在卡片**外面**上方、13sp 次级灰，卡片 12dp 圆角。
 */
@Composable
fun SectionCard(
    title: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = IosSpacing.md, vertical = 6.dp)
    ) {
        IosListSection(title = title) {
            content()
        }
    }
}

/**
 * 单行「标签 — 内容」（兼容旧调用点的入口）。
 *
 * 签名与 v0.1 一致：`IosRow("执行时刻") { Text(...) }`，右侧内容是尾随 lambda。
 * 外观换成 iOS 列表行：17sp 标签、最小高度 44dp、无 Material 波纹。
 */
@Composable
fun IosRow(
    label: String,
    content: @Composable () -> Unit
) {
    IosListRow(
        label = label,
        showDivider = false,
        trailing = content
    )
}

/**
 * 「图标 / 头像 + 标题 + 副标题」的行内组合，给需要自己拼行的页面用。
 */
@Composable
fun IosRowContent(
    label: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = IosTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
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
                maxLines = 2
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = IosTheme.typography.footnote.copy(color = palette.secondaryLabel),
                    maxLines = 2
                )
            }
        }
    }
}
