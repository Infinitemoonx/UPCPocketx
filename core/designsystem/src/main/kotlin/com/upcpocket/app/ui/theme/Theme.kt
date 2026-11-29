package com.upcpocket.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.upcpocket.app.designsystem.DEFAULT_CUSTOM_THEME_SEED_ARGB
import com.upcpocket.app.designsystem.DarkMode
import com.upcpocket.app.designsystem.ThemePreset
import com.upcpocket.app.designsystem.normalizeOpaqueSeedArgb

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** 石大蓝白（#133F62）浅色方案：冷白画布 + 纯白卡片 + 高辨识深海蓝主色。 */
private val UpcBlueLightColorScheme = lightColorScheme(
    primary = Color(0xFF133F62),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4EEF6),
    onPrimaryContainer = Color(0xFF133F62),
    inversePrimary = Color(0xFF7BB4E3),
    secondary = Color(0xFF2B5B84),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8F0F7),
    onSecondaryContainer = Color(0xFF133F62),
    tertiary = Color(0xFF1D6E7A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE2F2F4),
    onTertiaryContainer = Color(0xFF0F464F),
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF0F1720),
    surface = Color(0xFFF4F7FA),
    onSurface = Color(0xFF0F1720),
    surfaceVariant = Color(0xFFE9EFF5),
    onSurfaceVariant = Color(0xFF516070),
    surfaceTint = Color(0xFF133F62),
    inverseSurface = Color(0xFF1A2430),
    inverseOnSurface = Color(0xFFEFF4F9),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE6EDF4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEEF3F8),
    surfaceContainerHigh = Color(0xFFE6EEF5),
    surfaceContainerHighest = Color(0xFFDCE6F0),
    outline = Color(0xFF8FA0B2),
    outlineVariant = Color(0xFFD7E0EA),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A),
)

/** 石大蓝白深色方案：纯净深海炭蓝（零紫调），保证夜间清晰可读。 */
private val UpcBlueDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7BB4E3),
    onPrimary = Color(0xFF082036),
    primaryContainer = Color(0xFF133F62),
    onPrimaryContainer = Color(0xFFE6F1FA),
    inversePrimary = Color(0xFF133F62),
    secondary = Color(0xFF9EC3E3),
    onSecondary = Color(0xFF0E253A),
    secondaryContainer = Color(0xFF1B2D40),
    onSecondaryContainer = Color(0xFFC7DFF3),
    tertiary = Color(0xFF7BCAD4),
    onTertiary = Color(0xFF082C32),
    tertiaryContainer = Color(0xFF14383F),
    onTertiaryContainer = Color(0xFFC5EBF0),
    background = Color(0xFF0D1218),
    onBackground = Color(0xFFEFF4F9),
    surface = Color(0xFF0D1218),
    onSurface = Color(0xFFEFF4F9),
    surfaceVariant = Color(0xFF1A2430),
    onSurfaceVariant = Color(0xFF94A5B8),
    surfaceTint = Color(0xFF7BB4E3),
    inverseSurface = Color(0xFFEFF4F9),
    inverseOnSurface = Color(0xFF111820),
    surfaceBright = Color(0xFF243140),
    surfaceDim = Color(0xFF0A0E13),
    surfaceContainerLowest = Color(0xFF0A0E13),
    surfaceContainerLow = Color(0xFF141C25),
    surfaceContainer = Color(0xFF19222D),
    surfaceContainerHigh = Color(0xFF202C3A),
    surfaceContainerHighest = Color(0xFF283647),
    outline = Color(0xFF566A80),
    outlineVariant = Color(0xFF263547),
    error = Color(0xFFF97066),
    onError = Color(0xFF490B08),
    errorContainer = Color(0xFF641510),
    onErrorContainer = Color(0xFFFEE4E2),
)

/**
 * 全应用主题。
 *
 * 配色仍由用户的动态取色/预设/取色卡决定；M5 统一的是排版层级与形状，而不是把
 * 校园工具做成固定一套品牌皮肤。这样浅色、深色和用户换色后都能保持一致。
 */
@Composable
fun UpcPocketTheme(
    darkMode: DarkMode = DarkMode.SYSTEM,
    preset: ThemePreset = ThemePreset.BLUE,
    customSeedArgb: Int? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val colorScheme = rememberAppColorScheme(
        preset = preset,
        dark = dark,
        customSeedArgb = customSeedArgb,
    )
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides colorScheme.onSurface) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.surface),
            ) {
                content()
            }
        }
    }
}

/**
 * 按预设算出配色。
 *
 * 单独抽出来是给「外观」页做实时预览用的 —— 预览某套配色时，当前主题还不是它。
 */
@Composable
fun rememberAppColorScheme(
    preset: ThemePreset,
    dark: Boolean,
    variant: SchemeVariant = SchemeVariant.TONAL_SPOT,
    customSeedArgb: Int? = null,
): ColorScheme {
    val context = LocalContext.current
    val resolvedCustomSeed = normalizeOpaqueSeedArgb(customSeedArgb ?: DEFAULT_CUSTOM_THEME_SEED_ARGB)
    return remember(preset, dark, variant, resolvedCustomSeed) {
        when (preset) {
            ThemePreset.BLUE -> if (dark) UpcBlueDarkColorScheme else UpcBlueLightColorScheme
            ThemePreset.DYNAMIC -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            ThemePreset.CUSTOM -> MaterialYouScheme.fromSeed(
                seedArgb = resolvedCustomSeed,
                dark = dark,
                variant = variant,
            )
            else -> MaterialYouScheme.fromSeed(
                seedArgb = preset.seedArgb ?: DEFAULT_CUSTOM_THEME_SEED_ARGB,
                dark = dark,
                variant = variant,
            )
        }
    }
}
