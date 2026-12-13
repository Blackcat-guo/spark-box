package com.sparkbox.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 苹果（iOS）设计令牌：颜色 / 字号 / 圆角 / 间距。
 *
 * 色值取自 Apple HIG 的语义色（System Colors + Label / Fill / Separator 三族），
 * 浅色、深色各一套。所有页面都通过 [IosTheme.colors] 读取当前生效的那一套，
 * 不再直接写死 Color(0xFF...)。
 */

// ---------------------------------------------------------------------------
// 颜色
// ---------------------------------------------------------------------------

/**
 * iOS 语义色板。[isDark] 用于少数必须按明暗分支的场合（阴影强度、分段控件指示条底色）。
 */
@Immutable
data class IosPalette(
    // 强调色：iOS systemXxx 家族，深色模式是加亮后的变体
    val systemBlue: Color,
    val systemGreen: Color,
    val systemRed: Color,
    val systemOrange: Color,
    val systemYellow: Color,
    val systemTeal: Color,
    val systemPurple: Color,
    val systemIndigo: Color,
    val systemPink: Color,
    // 背景：分组列表的三层背景
    val groupedBackground: Color,
    val secondarySystemGroupedBackground: Color,
    val tertiarySystemGroupedBackground: Color,
    // 文字：Label 家族（次级色是带透明度的黑/白）
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,
    // 分隔线：separator 带透明度（列表内），separatorOpaque 不透明（描边用）
    val separator: Color,
    val separatorOpaque: Color,
    // 填充：Fill 家族，开关轨道关闭态、分段控件轨道等
    val systemFill: Color,
    val secondarySystemFill: Color,
    val tertiarySystemFill: Color,
    // 是否深色
    val isDark: Boolean
)

/** iOS 浅色语义色板。 */
val IosLightPalette = IosPalette(
    systemBlue = Color(0xFF007AFF),
    systemGreen = Color(0xFF34C759),
    systemRed = Color(0xFFFF3B30),
    systemOrange = Color(0xFFFF9500),
    systemYellow = Color(0xFFFFCC00),
    systemTeal = Color(0xFF30B0C7),
    systemPurple = Color(0xFFAF52DE),
    systemIndigo = Color(0xFF5856D6),
    systemPink = Color(0xFFFF2D55),
    groupedBackground = Color(0xFFF2F2F7),
    secondarySystemGroupedBackground = Color(0xFFFFFFFF),
    tertiarySystemGroupedBackground = Color(0xFFF2F2F7),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),   // rgba(60,60,67,0.60)
    tertiaryLabel = Color(0x4D3C3C43),    // rgba(60,60,67,0.30)
    quaternaryLabel = Color(0x2E3C3C43),  // rgba(60,60,67,0.18)
    separator = Color(0x4A3C3C43),        // rgba(60,60,67,0.29)
    separatorOpaque = Color(0xFFC6C6C8),
    systemFill = Color(0x33787C80),       // rgba(120,120,128,0.20)
    secondarySystemFill = Color(0x29787C80),
    tertiarySystemFill = Color(0x1F767680),
    isDark = false
)

/** iOS 深色语义色板（与浅色一一对应，强调色换成深色模式变体）。 */
val IosDarkPalette = IosPalette(
    systemBlue = Color(0xFF0A84FF),
    systemGreen = Color(0xFF30D158),
    systemRed = Color(0xFFFF453A),
    systemOrange = Color(0xFFFF9F0A),
    systemYellow = Color(0xFFFFD60A),
    systemTeal = Color(0xFF40C8E0),
    systemPurple = Color(0xFFBF5AF2),
    systemIndigo = Color(0xFF5E5CE6),
    systemPink = Color(0xFFFF375F),
    groupedBackground = Color(0xFF000000),
    secondarySystemGroupedBackground = Color(0xFF1C1C1E),
    tertiarySystemGroupedBackground = Color(0xFF2C2C2E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),   // rgba(235,235,245,0.60)
    tertiaryLabel = Color(0x4DEBEBF5),
    quaternaryLabel = Color(0x29EBEBF5),
    separator = Color(0x99545458),        // rgba(84,84,88,0.60)
    separatorOpaque = Color(0xFF38383A),
    systemFill = Color(0x5C787C80),       // rgba(120,120,128,0.36)
    secondarySystemFill = Color(0x52787C80),
    tertiarySystemFill = Color(0x3D767680),
    isDark = true
)

/** 当前主题色板，由 [SparkBoxTheme] 提供。 */
val LocalIosPalette = staticCompositionLocalOf<IosPalette> { IosLightPalette }

// ---------------------------------------------------------------------------
// 字号（对应 iOS Dynamic Type 的 default 尺寸）
// ---------------------------------------------------------------------------

/**
 * iOS 字号表：largeTitle 34 / title2 22 / title3 20 / body 17 / callout 16 /
 * subheadline 15 / footnote 13 / caption 12，行高按 iOS 的 1.2 倍左右给。
 */
@Immutable
data class IosTypography(
    val largeTitle: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val body: TextStyle,
    val callout: TextStyle,
    val subheadline: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle
)

/** 字号令牌（明暗通用）。 */
val IosDefaultTypography = IosTypography(
    // 34pt Bold，iOS 大标题字距 -0.4
    largeTitle = TextStyle(
        fontSize = 34.sp,
        lineHeight = 41.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    // 22pt Bold
    title2 = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.26).sp
    ),
    // 20pt Semibold
    title3 = TextStyle(
        fontSize = 20.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.45).sp
    ),
    // 17pt Regular，iOS 正文字号
    body = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.24).sp
    ),
    // 16pt Regular
    callout = TextStyle(
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.32).sp
    ),
    // 15pt Regular
    subheadline = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.24).sp
    ),
    // 13pt Regular，iOS 脚注 / 分组列表组标题
    footnote = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.08).sp
    ),
    // 12pt Regular，角标
    caption = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    )
)

// ---------------------------------------------------------------------------
// 圆角
// ---------------------------------------------------------------------------

/** 圆角令牌：卡片 12、按钮 10、弹层 14，均对应 iOS 的常用取值。 */
object IosRadius {
    /** 分组卡片 / 卡片容器（iOS inset grouped 列表圆角 10–12，取 12） */
    val card: Dp = 12.dp

    /** 填充按钮（iOS 胶囊按钮在方角设计里是 10–12） */
    val button: Dp = 10.dp

    /** 底部弹层 / 弹窗（UIAlertController 是 14） */
    val sheet: Dp = 14.dp

    /** 分段控件外框（iOS 是 8.91） */
    val segment: Dp = 9.dp

    /** 分段控件选中指示条（iOS 是 6.93） */
    val segmentThumb: Dp = 7.dp

    /** 列表行（用于单行卡片） */
    val listRow: Dp = 10.dp

    /** 胶囊 */
    val capsule: Dp = 999.dp
}

// ---------------------------------------------------------------------------
// 间距（8 网格）
// ---------------------------------------------------------------------------

/** 间距令牌，全部落在 8 的网格上。 */
object IosSpacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp

    /** 页面左右外边距 / 列表行左右内边距 */
    val pageInset: Dp = 16.dp

    /** iOS 列表分隔线左侧内缩：16dp（对齐行内文字） */
    val separatorInset: Dp = 16.dp

    /** 分组之间（以及组标题上方）的间距 */
    val sectionGap: Dp = 20.dp

    /** 列表行上下内边距，配合最小高度 44dp 达到 iOS 行高 */
    val rowVertical: Dp = 11.dp

    /** iOS 列表行最小高度 44pt */
    val rowMinHeight: Dp = 44.dp
}

// ---------------------------------------------------------------------------
// 控件尺寸
// ---------------------------------------------------------------------------

/** 控件尺寸令牌。 */
object IosSize {
    /** UISwitch 尺寸：51×31pt，这里取 52×32dp */
    val switchWidth: Dp = 52.dp
    val switchHeight: Dp = 32.dp

    /** 开关拇指直径 28dp，四周留 2dp */
    val switchThumb: Dp = 28.dp
    val switchThumbInset: Dp = 2.dp

    /** 大按钮高度（iOS 满宽按钮 50pt） */
    val buttonHeight: Dp = 50.dp

    /** 分段控件高度（UISegmentedControl 32pt） */
    val segmentHeight: Dp = 32.dp

    /** 列表行头像 */
    val avatar: Dp = 40.dp
}

// ---------------------------------------------------------------------------
// 主题读取入口
// ---------------------------------------------------------------------------

/** 读取当前主题令牌的统一入口，用法与 MaterialTheme 一致。 */
object IosTheme {

    /** 当前明暗对应的 iOS 语义色板。 */
    val colors: IosPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalIosPalette.current

    /** 字号表（明暗通用）。 */
    val typography: IosTypography = IosDefaultTypography
}
