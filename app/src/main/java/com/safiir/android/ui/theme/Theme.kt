package com.safiir.android.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val SafiirColorScheme = darkColorScheme(
    primary = SafiirPrimary,
    onPrimary = SafiirBackground,
    secondary = SafiirAccent,
    onSecondary = SafiirBackground,
    background = SafiirBackground,
    onBackground = SafiirTextPrimary,
    surface = SafiirSurface,
    onSurface = SafiirTextPrimary,
    surfaceVariant = SafiirSurfaceHigh,
    onSurfaceVariant = SafiirTextSecondary,
    outline = SafiirOutline,
    error = SafiirDanger,
)

val SafiirTypography = Typography(
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodySmall = Typography().bodySmall.copy(lineHeight = 16.sp),
    labelSmall = Typography().labelSmall.copy(letterSpacing = 0.4.sp),
)

@Composable
fun SafiirTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SafiirColorScheme,
        typography = SafiirTypography,
        content = content,
    )
}
