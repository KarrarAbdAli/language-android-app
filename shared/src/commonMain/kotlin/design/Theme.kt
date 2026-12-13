package com.karrarabdali.languages.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karrarabdali.languages.models.Level
import com.karrarabdali.languages.models.Role

/// Night mode for the screen tree: the system's, set once at the top (LanguageApp).
val LocalDark = staticCompositionLocalOf { false }

/// The website's colours (site/assets/site.css), light and dark, and the app's type.
object Theme {
    val ink: Color @Composable @ReadOnlyComposable get() = pick("#1D2A44", "#E9EEF6")
    val inkSoft: Color @Composable @ReadOnlyComposable get() = pick("#5B6478", "#A9B3C6")
    val accent: Color @Composable @ReadOnlyComposable get() = pick("#D9472F", "#F06B52")
    val sun: Color = hex("#F4C04A")
    /// Dark blue that stays dark in both modes: text and borders on sun yellow.
    val navy: Color = hex("#1D2A44")
    val sky: Color @Composable @ReadOnlyComposable get() = pick("#6DB6E3", "#7CC3EE")
    val violet: Color @Composable @ReadOnlyComposable get() = pick("#7F72C2", "#A99CF0")
    val leaf: Color @Composable @ReadOnlyComposable get() = pick("#3E8A4B", "#5CBF6E")
    val teal: Color = hex("#4FB3A9")
    val good: Color @Composable @ReadOnlyComposable get() = pick("#2F8A4C", "#6CD38A")
    val bad: Color @Composable @ReadOnlyComposable get() = pick("#C2412D", "#FF8A74")

    /// The page behind the cards: warm paper by day, deep blue at night.
    val paper: Color @Composable @ReadOnlyComposable get() = pick("#FBF8F1", "#121A2B")
    /// Cards and panels.
    val card: Color @Composable @ReadOnlyComposable get() = pick("#FFFFFF", "#1F2B45")
    val hair: Color @Composable @ReadOnlyComposable get() = pick("#1D2A44", "#E9EEF6").copy(alpha = 0.09f)
    val tintSun: Color @Composable @ReadOnlyComposable get() = pick("#FFF4D6", "#3A3524")
    val tintViolet: Color @Composable @ReadOnlyComposable get() = pick("#F3F0FF", "#2E2F4F")
    val tintSky: Color @Composable @ReadOnlyComposable get() = pick("#E9F5FC", "#1E3348")

    val radius: Dp = 22.dp

    /// One colour for light mode and one for dark mode.
    @Composable
    @ReadOnlyComposable
    fun pick(light: String, dark: String): Color = hex(if (LocalDark.current) dark else light)
}

/// Headings: heavy and a little tight, like the website's display face.
fun display(size: TextUnit, weight: FontWeight = FontWeight.Black): TextStyle =
    TextStyle(fontSize = size, fontWeight = weight, letterSpacing = (-0.3).sp)

/// Numbers and badges.
fun badge(size: TextUnit): TextStyle = TextStyle(fontSize = size, fontWeight = FontWeight.Bold)

/// The system type ramp of the iOS app, for the sizes the screens use.
object Type {
    val largeTitle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.4).sp)
    val title2 = TextStyle(fontSize = 22.sp)
    val title3 = TextStyle(fontSize = 20.sp)
    val headline = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 17.sp)
    val callout = TextStyle(fontSize = 16.sp)
    val subheadline = TextStyle(fontSize = 15.sp)
    val footnote = TextStyle(fontSize = 13.sp)
    val caption = TextStyle(fontSize = 12.sp)
    val caption2 = TextStyle(fontSize = 11.sp)
    val mono = FontFamily.Monospace
}

/// Each level's colour, as on the website's level tabs.
val Level.tone: Color
    @Composable @ReadOnlyComposable get() = when (this) {
        Level.A1 -> Theme.sun
        Level.A2 -> Theme.sky
        Level.B1 -> Theme.violet
        Level.B2 -> Theme.leaf
        Level.C1 -> Theme.accent
        Level.C2 -> Theme.teal
    }

/// The role's colour in roles.json, light or dark.
val Role.composeColor: Color
    @Composable @ReadOnlyComposable get() = Theme.pick(color.light, color.dark)

/// `#rrggbb`
fun hex(hex: String): Color {
    val value = hex.trim().removePrefix("#").toLongOrNull(16) ?: 0
    return Color(0xFF000000 or value)
}

/// Every `#rrggbb` in a CSS value, for swatches written as gradients.
fun allColorsInCSS(css: String): List<Color> = Regex("#[0-9a-fA-F]{6}").findAll(css).map { hex(it.value) }.toList()
