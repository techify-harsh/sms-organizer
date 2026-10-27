// Compose theme for the clone. This is the Android equivalent of the Tailwind
// mapping: every composable reads these roles, never a raw hex. Values come
// from tokens.json; replica-brand changes them here and there together.
// Drop into app/src/main/java/<package>/ui/theme/ when replica-build scaffolds the project.

package com.example.smsclone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- colour roles (light) ----
object LightTokens {
    val bg = Color(0xFFFFFFFF)
    val bgEmpty = Color(0xFFF9F9F9)
    val surface = Color(0xFFF3F2F1)
    val surfaceComposer = Color(0xFFFAF9F8)
    val surfaceTint = Color(0xFFEEF1FB)
    val surfaceBar = Color(0xFFF4F7FE)
    val border = Color(0xFFE1DFDD)
    val borderInput = Color(0xFF767676)
    val text = Color(0xFF1B1A19)
    val textSecondary = Color(0xFF3B3A39)
    val textMuted = Color(0xFF605E5C)
    val iconMuted = Color(0xFF767676)
    val accent = Color(0xFF3457F0)
    val accentSoft = Color(0xFFCFD7FF)
    val onAccent = Color(0xFFFFFFFF)
    val danger = Color(0xFFC4262A)
    val success = Color(0xFF1F7A4D)
    val warning = Color(0xFFA35A00)
    val avatarText = Color(0xFF605E5C)
    val avatars = listOf(
        Color(0xFFFCEEE9), Color(0xFFE9F0F9), Color(0xFFE6EBFF),
        Color(0xFFE8F2FC), Color(0xFFD6F0F0), Color(0xFFF0E9F7),
    )
}

// ---- colour roles (dark, "Midnight": true black for OLED, like the original) ----
object DarkTokens {
    val bg = Color(0xFF000000)
    val bgEmpty = Color(0xFF000000)
    val surface = Color(0xFF201F1E)
    val surfaceComposer = Color(0xFF201F1E)
    val surfaceTint = Color(0xFF1B1B30)
    val surfaceBar = Color(0xFF1B1B30)
    val border = Color(0xFF3B3A39)
    val borderInput = Color(0xFF8A8886)
    val text = Color(0xFFE1DFDD)
    val textSecondary = Color(0xFFE1DFDD)
    val textMuted = Color(0xFFA19F9D)
    val iconMuted = Color(0xFFA19F9D)
    val accent = Color(0xFF52699F)
    val accentLink = Color(0xFF80A0F0)
    val accentSoft = Color(0xFF2B3A5E)
    val onAccent = Color(0xFFFFFFFF)
    val danger = Color(0xFFF1707B)
    val success = Color(0xFF6CCB8E)
    val warning = Color(0xFFE0A35A)
    val avatarText = Color(0xFFE1DFDD)
    val avatars = listOf(
        Color(0xFF36190F), Color(0xFF14233A), Color(0xFF1A1F3D),
        Color(0xFF12283A), Color(0xFF0F2F2F), Color(0xFF2A1F3A),
    )
}

// ---- accent palettes for the Teal / Rose / Apricot themes (light base, accent roles swapped) ----
object AccentTokens {
    data class Accent(val accent: Color, val accentSoft: Color, val surfaceTint: Color, val surfaceBar: Color)
    val teal = Accent(Color(0xFF0F766E), Color(0xFFCCEFEA), Color(0xFFEAF7F5), Color(0xFFF0FAF8))
    val rose = Accent(Color(0xFFBE185D), Color(0xFFFBD5E5), Color(0xFFFCEEF4), Color(0xFFFEF3F8))
    val apricot = Accent(Color(0xFFC2410C), Color(0xFFFCDCC9), Color(0xFFFDF0E8), Color(0xFFFEF5EF))
}

@Immutable
data class AppColors(
    val bg: Color, val bgEmpty: Color, val surface: Color, val surfaceComposer: Color,
    val surfaceTint: Color, val surfaceBar: Color, val border: Color, val borderInput: Color,
    val text: Color, val textSecondary: Color, val textMuted: Color, val iconMuted: Color,
    val accent: Color, val accentLink: Color, val accentSoft: Color, val onAccent: Color,
    val danger: Color, val success: Color, val warning: Color,
    val avatarText: Color, val avatars: List<Color>,
)

val LightColors = AppColors(
    LightTokens.bg, LightTokens.bgEmpty, LightTokens.surface, LightTokens.surfaceComposer,
    LightTokens.surfaceTint, LightTokens.surfaceBar, LightTokens.border, LightTokens.borderInput,
    LightTokens.text, LightTokens.textSecondary, LightTokens.textMuted, LightTokens.iconMuted,
    LightTokens.accent, LightTokens.accent, LightTokens.accentSoft, LightTokens.onAccent,
    LightTokens.danger, LightTokens.success, LightTokens.warning,
    LightTokens.avatarText, LightTokens.avatars,
)

val DarkColors = AppColors(
    DarkTokens.bg, DarkTokens.bgEmpty, DarkTokens.surface, DarkTokens.surfaceComposer,
    DarkTokens.surfaceTint, DarkTokens.surfaceBar, DarkTokens.border, DarkTokens.borderInput,
    DarkTokens.text, DarkTokens.textSecondary, DarkTokens.textMuted, DarkTokens.iconMuted,
    DarkTokens.accent, DarkTokens.accentLink, DarkTokens.accentSoft, DarkTokens.onAccent,
    DarkTokens.danger, DarkTokens.success, DarkTokens.warning,
    DarkTokens.avatarText, DarkTokens.avatars,
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

// ---- type scale (sp), system Roboto ----
object AppType {
    private val sans = FontFamily.Default
    val xs = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp)
    val sm = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp)
    val base = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp)
    val md = TextStyle(fontFamily = sans, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val lg = TextStyle(fontFamily = sans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
    val xl = TextStyle(fontFamily = sans, fontSize = 28.sp, lineHeight = 34.sp)
    val display = TextStyle(fontFamily = sans, fontSize = 32.sp, lineHeight = 38.sp)
    val otp = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
}

// ---- spacing and sizes (dp) ----
object Space {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp
    val xl = 20.dp; val xxl = 24.dp; val xxxl = 32.dp; val huge = 48.dp
}

object Size {
    val touch = 48.dp; val avatar = 40.dp; val icon = 24.dp; val iconSm = 20.dp
    val chip = 34.dp; val row = 76.dp; val settingsRow = 56.dp; val fab = 56.dp
    val bottomBar = 64.dp; val composer = 52.dp; val button = 40.dp; val badge = 18.dp
    val gutter = 16.dp
    val recipientChip = 32.dp; val recipientRemove = 24.dp; val recipientInputMin = 120.dp; val hairline = 1.dp
    const val bubbleMaxWidthFraction = 0.75f
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
)

/** Picks the colour set for a theme name: midnight is the dark set; teal, rose and apricot re-tint the light set. */
fun colorsFor(theme: String, systemDark: Boolean, useSystem: Boolean): AppColors {
    if (useSystem) return if (systemDark) DarkColors else LightColors
    val a = when (theme) {
        "teal" -> AccentTokens.teal
        "rose" -> AccentTokens.rose
        "apricot" -> AccentTokens.apricot
        "midnight" -> return DarkColors
        else -> return LightColors
    }
    return LightColors.copy(accent = a.accent, accentLink = a.accent, accentSoft = a.accentSoft, surfaceTint = a.surfaceTint, surfaceBar = a.surfaceBar)
}

@Composable
fun AppTheme(
    theme: String = "classic",
    useSystemTheme: Boolean = true,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val colors = colorsFor(theme, isSystemInDarkTheme(), useSystemTheme)
    val darkTheme = colors === DarkColors
    val scheme = if (darkTheme) darkColorScheme(
        primary = colors.accent, onPrimary = colors.onAccent, primaryContainer = colors.accentSoft,
        background = colors.bg, onBackground = colors.text,
        surface = colors.bg, onSurface = colors.text, surfaceVariant = colors.surface,
        onSurfaceVariant = colors.textMuted, outline = colors.border, outlineVariant = colors.border,
        error = colors.danger,
    ) else lightColorScheme(
        primary = colors.accent, onPrimary = colors.onAccent, primaryContainer = colors.accentSoft,
        background = colors.bg, onBackground = colors.text,
        surface = colors.bg, onSurface = colors.text, surfaceVariant = colors.surface,
        onSurfaceVariant = colors.textMuted, outline = colors.border, outlineVariant = colors.border,
        error = colors.danger,
    )
    val typography = Typography(
        displaySmall = AppType.display, headlineSmall = AppType.xl, titleLarge = AppType.lg,
        titleMedium = AppType.md, bodyLarge = AppType.base, bodyMedium = AppType.sm,
        labelLarge = AppType.base, labelMedium = AppType.sm, labelSmall = AppType.xs,
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(
        LocalAppColors provides colors,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * fontScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = AppShapes, content = content)
    }
}

object AppTheme {
    val colors: AppColors @Composable get() = LocalAppColors.current
}
