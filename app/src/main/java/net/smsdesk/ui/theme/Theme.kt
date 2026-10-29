// Compose theme for SMS Desk. This is the Android equivalent of the Tailwind
// mapping: every composable reads these roles, never a raw hex. Values come
// from tokens.json; replica-brand changes them here and there together.
// Drop into app/src/main/java/<package>/ui/theme/ when replica-build scaffolds the project.

package net.smsdesk.ui.theme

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

// ---- colour roles (light): SMS Desk, vault teal on cool slate (replica/design/tokens-brand.json) ----
object LightTokens {
    val bg = Color(0xFFFFFFFF)
    val bgEmpty = Color(0xFFF6F8F9)
    val surface = Color(0xFFEEF2F3)
    val surfaceComposer = Color(0xFFF7F9FA)
    val surfaceTint = Color(0xFFE7F3F2)
    val surfaceBar = Color(0xFFF1F8F7)
    val border = Color(0xFFDBE2E5)
    val borderInput = Color(0xFF6E777D)
    val text = Color(0xFF14191C)
    val textSecondary = Color(0xFF353D42)
    val textMuted = Color(0xFF58626A)
    val iconMuted = Color(0xFF6E777D)
    val accent = Color(0xFF0B6468)
    val accentSoft = Color(0xFFC9E8E6)
    val onAccent = Color(0xFFFFFFFF)
    val danger = Color(0xFFB42323)
    val success = Color(0xFF1D7448)
    val warning = Color(0xFF8F5200)
    val avatarText = Color(0xFF4A545B)
    val avatars = listOf(
        Color(0xFFFBE9E2), Color(0xFFE3EEF8), Color(0xFFE5F2EE),
        Color(0xFFF6EDD9), Color(0xFFD9EFEF), Color(0xFFEFE6F4),
    )
}

// ---- colour roles (dark, "Midnight": near-black, kind to OLED) ----
object DarkTokens {
    val bg = Color(0xFF0B0F11)
    val bgEmpty = Color(0xFF0B0F11)
    val surface = Color(0xFF172024)
    val surfaceComposer = Color(0xFF172024)
    val surfaceTint = Color(0xFF10272A)
    val surfaceBar = Color(0xFF10272A)
    val border = Color(0xFF2B363B)
    val borderInput = Color(0xFF8A949A)
    val text = Color(0xFFE4E9EB)
    val textSecondary = Color(0xFFE4E9EB)
    val textMuted = Color(0xFFA0ABB1)
    val iconMuted = Color(0xFFA0ABB1)
    val accent = Color(0xFF5CC3BF)
    val accentLink = Color(0xFF7FD6D1)
    val accentSoft = Color(0xFF123C3E)
    val onAccent = Color(0xFF04201F)
    val danger = Color(0xFFFF8C86)
    val success = Color(0xFF6CCB8E)
    val warning = Color(0xFFF0B55A)
    val avatarText = Color(0xFFE4E9EB)
    val avatars = listOf(
        Color(0xFF3A1F16), Color(0xFF14263A), Color(0xFF12302A),
        Color(0xFF33290F), Color(0xFF0F2F2F), Color(0xFF2A1F3A),
    )
}

// ---- accent palettes for the Plum / Rose / Apricot themes (light base, accent roles swapped) ----
object AccentTokens {
    data class Accent(val accent: Color, val accentSoft: Color, val surfaceTint: Color, val surfaceBar: Color)
    val plum = Accent(Color(0xFF7A3B8C), Color(0xFFECDCF2), Color(0xFFF5EDF8), Color(0xFFF9F4FB))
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

/**
 * Picks the colour set for a theme name: midnight is the dark set; plum, rose and apricot re-tint the light set.
 * "teal" (a 0.3 theme) is now the classic set, which is teal.
 */
fun colorsFor(theme: String, systemDark: Boolean, useSystem: Boolean): AppColors {
    if (useSystem) return if (systemDark) DarkColors else LightColors
    val a = when (theme) {
        "plum" -> AccentTokens.plum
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
