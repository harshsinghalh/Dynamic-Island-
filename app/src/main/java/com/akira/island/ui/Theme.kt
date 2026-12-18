package com.akira.island.ui

import android.app.Activity
import android.content.res.Resources
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
internal data class UiPalette(
    val Bg: Color,
    val Card: Color,
    val CardBorder: Color,
    val IconBg: Color,
    val Primary: Color,
    val OnPrimary: Color,
    val Text: Color,
    val Sub: Color,
    val Divider: Color,
    val Nav: Color,
    val Outline: Color,
    val InactiveTrack: Color,
    val ValueBg: Color,
    val PreviewStart: Color,
    val PreviewEnd: Color,
    val PreviewLight: Color,
    val PreviewBorder: Color,
    val isLight: Boolean,
)

private val DefaultPalette = UiPalette(
    Bg = Color(0xFF090C11),
    Card = Color(0xFF141920),
    CardBorder = Color(0xFF252D37),
    IconBg = Color(0xFF202C37),
    Primary = Color(0xFF88D6FF),
    OnPrimary = Color(0xFF092A40),
    Text = Color(0xFFF5F8FB),
    Sub = Color(0xFFAAB6C6),
    Divider = Color(0xFF28313D),
    Nav = Color(0xFF141C26),
    Outline = Color(0xFF8A9BAC),
    InactiveTrack = Color(0xFF414E5C),
    ValueBg = Color(0xFF203646),
    PreviewStart = Color(0xFF13283A),
    PreviewEnd = Color(0xFF0D1621),
    PreviewLight = Color(0xFF1C4867),
    PreviewBorder = Color(0xFF324357),
    isLight = false,
)

private val LocalPalette = staticCompositionLocalOf { DefaultPalette }

internal val Ui: UiPalette
    @Composable get() = LocalPalette.current

@Composable
internal fun Activity.AppSystemBars() {
    val light = Ui.isLight
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

/** Цвета значков у пунктов настроек — как в «Настройках» iPhone: у каждой категории свой. */
object Tile {
    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9F0A)
    val Red = Color(0xFFFF453A)
    val Purple = Color(0xFFBF5AF2)
    val Pink = Color(0xFFFF2D78)
    val Teal = Color(0xFF30B0C7)
    val Indigo = Color(0xFF5E5CE6)
    val Yellow = Color(0xFFFFB800)
    val Gray = Color(0xFF8E8E93)
    val Battery = Color(0xFF9BDBB3)
    val Connection = Color(0xFF9FCFFF)
    val Music = Color(0xFFEAAACF)
    val Time = Color(0xFFF2CA94)
    val Device = Color(0xFF99D4DB)
}

private val DefaultScheme = darkColorScheme(
    primary = DefaultPalette.Primary,
    onPrimary = DefaultPalette.OnPrimary,
    secondary = DefaultPalette.Primary,
    background = DefaultPalette.Bg,
    onBackground = DefaultPalette.Text,
    surface = DefaultPalette.Card,
    onSurface = DefaultPalette.Text,
    surfaceVariant = DefaultPalette.IconBg,
    onSurfaceVariant = DefaultPalette.Sub,
    primaryContainer = DefaultPalette.ValueBg,
    onPrimaryContainer = DefaultPalette.Text,
    secondaryContainer = DefaultPalette.ValueBg,
    onSecondaryContainer = DefaultPalette.Primary,
    surfaceContainerHigh = DefaultPalette.Card,
    outline = DefaultPalette.Outline,
    outlineVariant = DefaultPalette.CardBorder,
)

private fun ColorScheme.appPalette(dark: Boolean) = UiPalette(
    Bg = background,
    Card = surfaceContainer,
    CardBorder = outlineVariant,
    IconBg = surfaceContainerHighest,
    Primary = primary,
    OnPrimary = onPrimary,
    Text = onSurface,
    Sub = onSurfaceVariant,
    Divider = outlineVariant,
    Nav = surfaceContainerHigh,
    Outline = outline,
    InactiveTrack = lerp(surfaceVariant, outline, 0.36f),
    ValueBg = secondaryContainer,
    PreviewStart = lerp(surfaceContainer, primaryContainer, 0.48f),
    PreviewEnd = surfaceContainerHigh,
    PreviewLight = primaryContainer.copy(alpha = 0.72f),
    PreviewBorder = outlineVariant,
    isLight = !dark,
)

/** Settings follow Android's palette. The independent island window uses its own styling. */
@Composable
fun IslandTheme(followSystem: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dark = isSystemInDarkTheme()
    val systemScheme = remember(context, configuration, dark, followSystem) {
        if (followSystem && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } catch (_: Resources.NotFoundException) {
                null
            }
        } else null
    }
    val palette = remember(systemScheme, dark) { systemScheme?.appPalette(dark) ?: DefaultPalette }
    ReactionPolicy {
        CompositionLocalProvider(LocalPalette provides palette) {
            MaterialTheme(
                colorScheme = systemScheme ?: DefaultScheme,
                typography = InterTypography,
                shapes = Shapes(
                    small = RoundedCornerShape(10.dp),
                    medium = RoundedCornerShape(14.dp),
                    large = RoundedCornerShape(20.dp),
                    extraLarge = RoundedCornerShape(22.dp),
                ),
                content = content,
            )
        }
    }
}
