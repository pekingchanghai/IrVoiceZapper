package com.eric.irzapper.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---- 设计规范色板（深色高对比，适合客厅暗光/老人使用） ----
val BgColor = Color(0xFF0F1115)          // 背景
val CardColor = Color(0xFF1B1F27)        // 卡片
val KeyColor = Color(0xFF262E3B)         // 按键（卡片色的浅一档，保持同色系）
val PrimaryColor = Color(0xFF3B82F6)     // 主色
val PowerColor = Color(0xFFEF4444)       // 电源键
val SuccessColor = Color(0xFF22C55E)     // 成功反馈
val WarningColor = Color(0xFFF59E0B)     // 模拟模式/提示
val TextPrimary = Color(0xFFF8FAFC)      // 主文字
val TextSecondary = Color(0xFF94A3B8)    // 次要文字
val OutlineColor = Color(0xFF334155)

private val IrZapperColorScheme = darkColorScheme(
    primary = PrimaryColor,
    onPrimary = Color.White,
    secondary = PrimaryColor,
    onSecondary = Color.White,
    background = BgColor,
    onBackground = TextPrimary,
    surface = CardColor,
    onSurface = TextPrimary,
    surfaceVariant = CardColor,
    onSurfaceVariant = TextSecondary,
    outline = OutlineColor,
    error = PowerColor,
    onError = Color.White
)

@Composable
fun IrZapperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = IrZapperColorScheme, content = content)
}
