package com.example.tuna.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = TunerAmber,
    onPrimary = Color(0xFF1A1200),
    primaryContainer = Color(0xFF3B2C08),
    onPrimaryContainer = TunerAmber,
    secondary = TunerEmerald,
    onSecondary = Color(0xFF002114),
    secondaryContainer = Color(0xFF0C3526),
    onSecondaryContainer = TunerEmerald,
    tertiary = TunerAmber,
    error = TunerCoral,
    onError = Color(0xFF2B0007),
    errorContainer = Color(0xFF3E1219),
    onErrorContainer = TunerCoral,
    background = StudioBackground,
    onBackground = TunerTextPrimary,
    surface = StudioSurface,
    onSurface = TunerTextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TunerTextSecondary,
    outline = StudioOutline,
    outlineVariant = StudioOutline.copy(alpha = 0.6f),
)

private val LightColorScheme = DarkColorScheme

@Composable
fun TunaTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
