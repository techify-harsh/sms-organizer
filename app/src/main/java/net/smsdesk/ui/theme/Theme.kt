// Compose theme for SMS Desk. This is the Android equivalent of the Tailwind
// mapping: every composable reads these roles, never a raw hex. Values come
// from tokens.json; replica-brand changes them here and there together.
// Drop into app/src/main/java/<package>/ui/theme/ when replica-build scaffolds the project.

package net.smsdesk.ui.theme

import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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

/**
 * Colour roles. [dark] picks Material's dark scheme and light status-bar icons. [outlined] is Complete black: every
 * surface is black and shapes show by a thin white line, so components that fill a surface draw [border] around it
 * instead, and a selected state is a white fill with black text.
 */
@Immutable
data class AppColors(
    val bg: Color, val bgEmpty: Color, val surface: Color, val surfaceComposer: Color,
    val surfaceTint: Color, val surfaceBar: Color, val border: Color, val borderInput: Color,
    val text: Color, val textSecondary: Color, val textMuted: Color, val iconMuted: Color,
    val accent: Color, val accentLink: Color, val accentSoft: Color, val onAccent: Color,
    val danger: Color, val success: Color, val warning: Color,
    val avatarText: Color, val avatars: List<Color>,
    val dark: Boolean = false,
    val outlined: Boolean = false,
)

val LightColors = AppColors(
    LightTokens.bg, LightTokens.bgEmpty, LightTokens.surface, LightTokens.surfaceComposer,
    LightTokens.surfaceTint, LightTokens.surfaceBar, LightTokens.border, LightTokens.borderInput,
    LightTokens.text, LightTokens.textSecondary, LightTokens.textMuted, LightTokens.iconMuted,
    LightTokens.accent, LightTokens.accent, LightTokens.accentSoft, LightTokens.onAccent,
    LightTokens.danger, LightTokens.success, LightTokens.warning,
    LightTokens.avatarText, LightTokens.avatars,
)

/** Dark teal (was "Midnight"): the brand teal on near-black. */
val DarkColors = AppColors(
    DarkTokens.bg, DarkTokens.bgEmpty, DarkTokens.surface, DarkTokens.surfaceComposer,
    DarkTokens.surfaceTint, DarkTokens.surfaceBar, DarkTokens.border, DarkTokens.borderInput,
    DarkTokens.text, DarkTokens.textSecondary, DarkTokens.textMuted, DarkTokens.iconMuted,
    DarkTokens.accent, DarkTokens.accentLink, DarkTokens.accentSoft, DarkTokens.onAccent,
    DarkTokens.danger, DarkTokens.success, DarkTokens.warning,
    DarkTokens.avatarText, DarkTokens.avatars,
    dark = true,
)

/** Graphite: soft dark greys with white text, the brand teal for the accent. Not OLED black. */
val GraphiteColors = DarkColors.copy(
    bg = Color(0xFF1E2124), bgEmpty = Color(0xFF1E2124), surface = Color(0xFF2A2E32), surfaceComposer = Color(0xFF2A2E32),
    surfaceTint = Color(0xFF2E3337), surfaceBar = Color(0xFF26292D), border = Color(0xFF3D4349), borderInput = Color(0xFF9AA2A9),
    text = Color(0xFFEDEFF1), textSecondary = Color(0xFFEDEFF1), textMuted = Color(0xFFB4BBC1), iconMuted = Color(0xFFB4BBC1),
    accentSoft = Color(0xFF1F4446),
    avatars = listOf(Color(0xFF45302A), Color(0xFF2C3A4A), Color(0xFF2B4038), Color(0xFF4A4129), Color(0xFF284343), Color(0xFF3D3149)),
)

/**
 * Dark indigo: the 0.2 dark theme (Fluent greys on true black, indigo accent) brought back. The accent is a shade
 * lighter than 0.2's #52699F (3.9:1 as text on black): #5B75AD passes 4.5:1 both as text on black and under white text.
 */
val IndigoColors = DarkColors.copy(
    bg = Color(0xFF000000), bgEmpty = Color(0xFF000000), surface = Color(0xFF201F1E), surfaceComposer = Color(0xFF201F1E),
    surfaceTint = Color(0xFF1B1B30), surfaceBar = Color(0xFF1B1B30), border = Color(0xFF3B3A39), borderInput = Color(0xFF8A8886),
    text = Color(0xFFE1DFDD), textSecondary = Color(0xFFE1DFDD), textMuted = Color(0xFFA19F9D), iconMuted = Color(0xFFA19F9D),
    accent = Color(0xFF5B75AD), accentLink = Color(0xFF80A0F0), accentSoft = Color(0xFF2B3A5E), onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFF1707B), warning = Color(0xFFE0A35A), avatarText = Color(0xFFE1DFDD),
    avatars = listOf(Color(0xFF36190F), Color(0xFF14233A), Color(0xFF1A1F3D), Color(0xFF12283A), Color(0xFF0F2F2F), Color(0xFF2A1F3A)),
)

/** Dark purple: a very dark violet ground with a lavender accent. */
val PurpleColors = DarkColors.copy(
    bg = Color(0xFF0E0914), bgEmpty = Color(0xFF0E0914), surface = Color(0xFF1B1325), surfaceComposer = Color(0xFF1B1325),
    surfaceTint = Color(0xFF20162E), surfaceBar = Color(0xFF20162E), border = Color(0xFF342846), borderInput = Color(0xFF9C8FB0),
    text = Color(0xFFEDE6F5), textSecondary = Color(0xFFEDE6F5), textMuted = Color(0xFFB3A6C4), iconMuted = Color(0xFFB3A6C4),
    accent = Color(0xFFC39BEA), accentLink = Color(0xFFD2B3F0), accentSoft = Color(0xFF3A2557), onAccent = Color(0xFF1E0B33),
    avatarText = Color(0xFFEDE6F5),
    avatars = listOf(Color(0xFF3A1F2A), Color(0xFF231F45), Color(0xFF1F2E3A), Color(0xFF3A2A1F), Color(0xFF1F3A38), Color(0xFF34204A)),
)

/** Complete black: black everywhere, thin white outlines, white for the selected state with black on it. */
val BlackColors = DarkColors.copy(
    bg = Color(0xFF000000), bgEmpty = Color(0xFF000000), surface = Color(0xFF000000), surfaceComposer = Color(0xFF000000),
    surfaceTint = Color(0xFF000000), surfaceBar = Color(0xFF000000), border = Color(0xFFFFFFFF), borderInput = Color(0xFFFFFFFF),
    text = Color(0xFFFFFFFF), textSecondary = Color(0xFFFFFFFF), textMuted = Color(0xFFC7C7C7), iconMuted = Color(0xFFC7C7C7),
    accent = Color(0xFFFFFFFF), accentLink = Color(0xFFFFFFFF), accentSoft = Color(0xFF333333), onAccent = Color(0xFF000000),
    avatarText = Color(0xFFFFFFFF), avatars = List(6) { Color(0xFF000000) },
    outlined = true,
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

/** Every theme by its saved name. Light ones re-tint the light set; "teal" (a 0.3 theme) and unknown names are Teal. */
fun colorsOf(theme: String): AppColors {
    val a = when (theme) {
        "plum" -> AccentTokens.plum
        "rose" -> AccentTokens.rose
        "apricot" -> AccentTokens.apricot
        "midnight" -> return DarkColors
        "graphite" -> return GraphiteColors
        "indigo" -> return IndigoColors
        "purple" -> return PurpleColors
        "black" -> return BlackColors
        else -> return LightColors
    }
    return LightColors.copy(accent = a.accent, accentLink = a.accent, accentSoft = a.accentSoft, surfaceTint = a.surfaceTint, surfaceBar = a.surfaceBar)
}

/**
 * Picks the colour set: [theme] when the user chose one, or, following the system, [day] in light mode and [night] in
 * dark mode. A day pick that is dark (or a night pick that is light) falls back to Teal / Dark teal.
 */
fun colorsFor(theme: String, systemDark: Boolean, useSystem: Boolean, day: String = "classic", night: String = "midnight"): AppColors {
    if (!useSystem) return colorsOf(theme)
    val picked = colorsOf(if (systemDark) night else day)
    return when {
        systemDark && !picked.dark -> DarkColors
        !systemDark && picked.dark -> LightColors
        else -> picked
    }
}

@Composable
fun AppTheme(
    theme: String = "classic",
    useSystemTheme: Boolean = true,
    fontScale: Float = 1f,
    dayTheme: String = "classic",
    nightTheme: String = "midnight",
    content: @Composable () -> Unit,
) {
    val colors = colorsFor(theme, isSystemInDarkTheme(), useSystemTheme, dayTheme, nightTheme)
    val darkTheme = colors.dark
    val scheme = if (darkTheme) darkColorScheme(
        primary = colors.accent, onPrimary = colors.onAccent, primaryContainer = colors.accentSoft,
        background = colors.bg, onBackground = colors.text,
        surface = colors.bg, onSurface = colors.text, surfaceVariant = colors.surface,
        onSurfaceVariant = colors.textMuted, outline = colors.border, outlineVariant = colors.border,
        error = colors.danger,
    ).let { s ->
        // Complete black: the date and time pickers and menus draw on black too, not Material's dark greys.
        if (!colors.outlined) s else s.copy(
            surfaceContainerLowest = colors.bg, surfaceContainerLow = colors.bg, surfaceContainer = colors.bg,
            surfaceContainerHigh = colors.bg, surfaceContainerHighest = colors.bg, secondaryContainer = colors.accentSoft,
            onSecondaryContainer = colors.text, tertiary = colors.accent, onTertiary = colors.onAccent,
        )
    } else lightColorScheme(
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
    // Status and navigation bar icons follow the app's theme, not the phone's: a dark theme on a light phone needs light icons.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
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

/** A white line along the bottom edge in Complete black: headers and bars that sit on black. */
@Composable
fun Modifier.bottomLineIfBlack(): Modifier {
    val c = AppTheme.colors
    if (!c.outlined) return this
    return this.drawBehind { val y = size.height - 0.5f * density; drawLine(c.border, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = density) }
}

/** A white line along the top edge in Complete black: the bottom bars. */
@Composable
fun Modifier.topLineIfBlack(): Modifier {
    val c = AppTheme.colors
    if (!c.outlined) return this
    return this.drawBehind { val y = 0.5f * density; drawLine(c.border, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = density) }
}

/** The white line round a menu or card in Complete black; none in the other themes. */
@Composable
fun blackOutline(width: Dp = Size.hairline): androidx.compose.foundation.BorderStroke? {
    val c = AppTheme.colors
    return if (c.outlined) androidx.compose.foundation.BorderStroke(width, c.border) else null
}

/** Complete black draws a thin white line where the other themes let a surface's colour show the shape. */
@Composable
fun Modifier.outlineIfBlack(shape: Shape, width: Dp = Size.hairline): Modifier {
    val c = AppTheme.colors
    return if (c.outlined) this.border(width, c.border, shape) else this
}
