package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ShopScanExtendedColors(
    val profitGreen: Color,
    val profitContainer: Color,
    val warningAmber: Color,
    val warningContainer: Color,
    val dangerRed: Color,
    val dangerContainer: Color,
    val brandNavy: Color,
    val onBrandNavy: Color,
    val cardBorder: Color
)

val LocalShopScanColors = staticCompositionLocalOf {
    ShopScanExtendedColors(
        profitGreen = EmeraldPrimary,
        profitContainer = EmeraldContainer,
        warningAmber = AmberTertiary,
        warningContainer = AmberContainer,
        dangerRed = DangerRed,
        dangerContainer = DangerContainer,
        brandNavy = NavySecondary,
        onBrandNavy = Color.White,
        cardBorder = LightOutlineVariant
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = NavySecondary,
    onSecondary = Color.White,
    secondaryContainer = NavyContainer,
    onSecondaryContainer = OnNavyContainer,
    tertiary = AmberTertiary,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerContainer,
    onErrorContainer = OnDangerContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF94A3B8),
    onSecondary = NavySecondary,
    secondaryContainer = NavySurface,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF283548),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkDangerRed,
    onError = Color(0xFF450A0A),
    errorContainer = DarkDangerContainer,
    onErrorContainer = Color(0xFFFECACA)
)

val ShopScanShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShopScanTheme(
    themeMode: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (isDark) {
        ShopScanExtendedColors(
            profitGreen = EmeraldLight,
            profitContainer = Color(0xFF064E3B),
            warningAmber = Color(0xFFFBBF24),
            warningContainer = Color(0xFF451A03),
            dangerRed = DarkDangerRed,
            dangerContainer = DarkDangerContainer,
            brandNavy = Color(0xFF0F172A),
            onBrandNavy = Color(0xFFF8FAFC),
            cardBorder = DarkOutline
        )
    } else {
        ShopScanExtendedColors(
            profitGreen = EmeraldPrimary,
            profitContainer = EmeraldContainer,
            warningAmber = AmberTertiary,
            warningContainer = AmberContainer,
            dangerRed = DangerRed,
            dangerContainer = DangerContainer,
            brandNavy = NavySecondary,
            onBrandNavy = Color.White,
            cardBorder = LightOutlineVariant
        )
    }

    CompositionLocalProvider(LocalShopScanColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShopScanTypography,
            shapes = ShopScanShapes,
            content = content
        )
    }
}
