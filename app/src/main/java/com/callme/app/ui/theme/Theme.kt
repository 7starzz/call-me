package com.callme.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val WeChatGreen = Color(0xFF07C160)
val WeChatBubbleGreen = Color(0xFF95EC69)
val WeChatBg = Color(0xFFEDEDED)
val SummonOrange = Color(0xFFFF5722)
val DisabledGrayBg = Color(0xFFBDBDBD)
val DisabledGrayText = Color(0xFF757575)

val AvatarPalette = listOf(
    Color(0xFF07C160),
    Color(0xFF10AEFF),
    Color(0xFFFF7043),
    Color(0xFFAB47BC),
    Color(0xFFFFA726),
    Color(0xFF26A69A),
    Color(0xFFEC407A),
    Color(0xFF5C6BC0)
)

private val LightColors = lightColorScheme(
    primary = WeChatGreen,
    onPrimary = Color.White,
    secondary = SummonOrange,
    onSecondary = Color.White,
    background = WeChatBg,
    surface = Color.White,
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A)
)

@Composable
fun CallMeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
