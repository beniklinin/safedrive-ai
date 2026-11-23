package com.safedrive.ui.theme

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safedrive.R

/**
 * "Night" design tokens (see .claude/skills/night-design). WCAG contrast, checked:
 * Text on Bg 15.9, on Surface 14.1 · TextMuted on Bg 7.9, on Surface 7.0 · OnAccent on Accent 7.9 ·
 * Accent on Surface 8.9 · Danger on Surface 6.0. Border (1.3) is decoration only, never the only cue.
 */
object Night {
    val Bg = Color(0xFF0B1220)
    val Surface = Color(0xFF141E33)
    val Border = Color(0xFF22304D)
    val Text = Color(0xFFE6EDF7)
    val TextMuted = Color(0xFF9AA9C1)
    val Accent = Color(0xFF2DD4BF)
    val OnAccent = Color(0xFF052E29)
    val Danger = Color(0xFFF87171)
}

/** Rubik (Google Fonts, OFL; app/licenses/Rubik-OFL.txt), one variable file in res/font. */
val Rubik = FontFamily(
    Font(R.font.rubik, FontWeight.Normal),
    Font(R.font.rubik, FontWeight.Medium),
    Font(R.font.rubik, FontWeight.SemiBold),
    Font(R.font.rubik, FontWeight.Bold),
)

private fun style(size: Int, weight: FontWeight, line: Int = size + 8) =
    TextStyle(fontFamily = Rubik, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val NightTypography = Typography(
    displaySmall = style(32, FontWeight.Bold),
    headlineLarge = style(28, FontWeight.Bold),
    headlineMedium = style(24, FontWeight.SemiBold),
    titleLarge = style(22, FontWeight.SemiBold),
    titleMedium = style(18, FontWeight.SemiBold),
    bodyLarge = style(18, FontWeight.Normal, 26),
    bodyMedium = style(16, FontWeight.Normal, 24),
    labelLarge = style(18, FontWeight.SemiBold),
    labelMedium = style(14, FontWeight.Medium),
)

private val NightShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val NightColorScheme = darkColorScheme(
    primary = Night.Accent,
    onPrimary = Night.OnAccent,
    secondary = Night.Accent,
    onSecondary = Night.OnAccent,
    background = Night.Bg,
    onBackground = Night.Text,
    surface = Night.Surface,
    onSurface = Night.Text,
    surfaceVariant = Night.Surface,
    onSurfaceVariant = Night.TextMuted,
    surfaceContainer = Night.Surface,
    surfaceContainerHigh = Night.Surface, // dialogs
    surfaceContainerHighest = Night.Surface,
    outline = Night.TextMuted, // switch border when off: 3:1 or more
    outlineVariant = Night.Border,
    error = Night.Danger,
    onError = Night.Bg,
)

/** True when the user turned animations off (developer options / accessibility): show still states. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Every screen is wrapped in this: Night colors, Rubik, 24dp corners, always right-to-left.
 * With targetSdk 35 the window is edge-to-edge on Android 15+: the Bg surface fills the whole window
 * (behind the status and navigation bars), and the content is padded clear of the bars and the camera
 * cutout, so screens never add their own inset padding.
 */
@Composable
fun NightTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(colorScheme = NightColorScheme, typography = NightTypography, shapes = NightShapes) {
            Surface(Modifier.fillMaxSize(), color = Night.Bg, contentColor = Night.Text) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                    content()
                }
            }
        }
    }
}
