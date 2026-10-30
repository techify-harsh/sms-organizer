package net.smsdesk.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import net.smsdesk.data.settings.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG AA for every theme, on the colours the app actually draws: 4.5:1 for text, 3:1 for icons, outlines and
 * the selected state. Prints the table that goes in replica/design/contrast-report-themes.txt.
 */
class ThemeContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance() + 0.05; val l2 = b.luminance() + 0.05
        return maxOf(l1, l2).toDouble() / minOf(l1, l2).toDouble()
    }

    private fun hex(c: Color) = "#%06X".format(0xFFFFFF and (c.value shr 32).toInt())

    /** (what, foreground, background, minimum). */
    private fun pairs(c: AppColors): List<Triple<String, Pair<Color, Color>, Double>> = buildList {
        fun text(name: String, fg: Color, bg: Color) = add(Triple(name, fg to bg, 4.5))
        fun ui(name: String, fg: Color, bg: Color) = add(Triple(name, fg to bg, 3.0))
        text("text on bg", c.text, c.bg)
        text("secondary text on bg", c.textSecondary, c.bg)
        text("muted text on bg", c.textMuted, c.bg)
        text("text on surface (incoming bubble)", c.text, c.surface)
        text("muted text on surface", c.textMuted, c.surface)
        text("text on accent-soft (outgoing bubble, selected row)", c.text, c.accentSoft)
        text("text on surface-tint (headers, banners)", c.text, c.surfaceTint)
        text("text on surface-bar (bottom bar)", c.textSecondary, c.surfaceBar)
        text("on-accent on accent (selected tab, FAB, buttons)", c.onAccent, c.accent)
        text("link text on bg", c.accentLink, c.bg)
        text("danger text on bg", c.danger, c.bg)
        text("success text on bg", c.success, c.bg)
        text("warning text on bg", c.warning, c.bg)
        c.avatars.distinct().forEachIndexed { i, a -> text("avatar letter on avatar ${i + 1}", c.avatarText, a) }
        // The accent is also text (section titles, text buttons, the chosen bottom tab), so it is held to 4.5 too.
        text("accent text on bg (section titles, text buttons)", c.accent, c.bg)
        text("link-accent text on surface-bar (chosen bottom tab)", c.accentLink, c.surfaceBar)
        text("link-accent text on surface-tint (section titles in sheets)", c.accentLink, c.surfaceTint)
        ui("input border on bg", c.borderInput, c.bg)
        ui("muted icon on bg", c.iconMuted, c.bg)
        if (c.outlined) {
            ui("outline on bg", c.border, c.bg)
            ui("selected avatar check (on-accent on accent)", c.onAccent, c.accent)
            ui("selected pill (accent) against bg", c.accent, c.bg)
        }
    }

    @Test
    fun everyThemePassesAA() {
        val failures = mutableListOf<String>()
        val report = StringBuilder()
        for (name in ThemeName.ALL) {
            val c = colorsOf(name)
            report.append("\n== $name ==\n")
            for ((what, colors, min) in pairs(c)) {
                val r = ratio(colors.first, colors.second)
                val ok = r >= min
                report.append("%-52s %s on %s  %5.2f:1  %s\n".format(what, hex(colors.first), hex(colors.second), r, if (ok) "pass" else "FAIL (needs $min)"))
                if (!ok) failures += "$name: $what %.2f < $min".format(r)
            }
        }
        println(report)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** Complete black: everything black, white outlines, the selected state more than a hairline. */
    @Test
    fun blackIsBlackWithWhiteOutlines() {
        val c = colorsOf(ThemeName.BLACK)
        val black = Color(0xFF000000); val white = Color(0xFFFFFFFF)
        listOf(c.bg, c.bgEmpty, c.surface, c.surfaceComposer, c.surfaceTint, c.surfaceBar).forEach { assertEquals(black, it) }
        c.avatars.forEach { assertEquals(black, it) }
        assertEquals(white, c.border); assertEquals(white, c.accent); assertEquals(black, c.onAccent)
        assertTrue(c.outlined && c.dark)
        // A selected row is a filled grey, not only a line: visibly apart from black, with white text still readable.
        assertTrue(ratio(c.accentSoft, black) >= 1.5)
        assertTrue(ratio(c.text, c.accentSoft) >= 7.0)
    }

    @Test
    fun savedNamesKeepTheirMeaning() {
        assertEquals(LightColors, colorsOf("classic"))
        assertEquals(LightColors, colorsOf("teal")) // 0.3's Teal is the brand teal now
        assertEquals(LightColors, colorsOf("something-new"))
        assertEquals(DarkColors, colorsOf("midnight")) // shown as "Dark teal"
        ThemeName.DARK.forEach { assertTrue(it, colorsOf(it).dark) }
        ThemeName.LIGHT.forEach { assertTrue(it, !colorsOf(it).dark) }
    }

    @Test
    fun followingTheSystemUsesTheDayAndNightPicks() {
        assertEquals(colorsOf("rose"), colorsFor("black", systemDark = false, useSystem = true, day = "rose", night = "purple"))
        assertEquals(colorsOf("purple"), colorsFor("black", systemDark = true, useSystem = true, day = "rose", night = "purple"))
        // A pick on the wrong side falls back to the brand pair.
        assertEquals(DarkColors, colorsFor("classic", systemDark = true, useSystem = true, day = "classic", night = "rose"))
        assertEquals(LightColors, colorsFor("classic", systemDark = false, useSystem = true, day = "black", night = "black"))
        // Not following: the one theme, whatever the phone says.
        assertEquals(colorsOf("indigo"), colorsFor("indigo", systemDark = false, useSystem = false))
    }
}
