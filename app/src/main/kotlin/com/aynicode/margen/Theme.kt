package com.aynicode.margen

import androidx.annotation.StringRes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable

enum class Mode(@StringRes val label: Int) {
    System(R.string.system),
    Light(R.string.light),
    Sepia(R.string.sepia),
    Dark(R.string.dark),
}

/** Bento Quiet (soft corners) and Titanium Deck (tight corners, greyer paper). */
enum class VisualSystem(val label: String) {
    Bento("Bento Quiet"),
    Titanium("Titanium Deck"),
}

/** One shade per mode, both readable and vivid (Tailwind CSS palette, MIT). */
enum class Accent(@StringRes val label: Int, val light: Color, val dark: Color) {
    Blue(R.string.blue, Color(0xFF155DFC), Color(0xFF51A2FF)),
    Green(R.string.green, Color(0xFF007A55), Color(0xFF00D492)),
    Purple(R.string.purple, Color(0xFF7F22FE), Color(0xFFA684FF)),
    Magenta(R.string.magenta, Color(0xFFC6005C), Color(0xFFFB64B6)),
    Orange(R.string.orange, Color(0xFFCA3500), Color(0xFFFF8904)),
}

/** Everything the person can change about how the app looks; the same themes as Praxis. */
@Serializable
data class Look(
    val mode: Mode = Mode.System,
    val system: VisualSystem = VisualSystem.Bento,
    val accent: Accent = Accent.Blue,
    val textSize: Int = 19,
) {
    fun page(systemDark: Boolean) =
        when (mode) {
            Mode.System -> if (systemDark) Page.Night else Page.Light
            Mode.Light -> Page.Light
            Mode.Sepia -> Page.Sepia
            Mode.Dark -> Page.Night
        }
}

enum class Page(
    val dark: Boolean,
    val canvas: Color,
    val steelCanvas: Color,
    val card: Color,
    val raised: Color,
    val border: Color,
    val outline: Color,
    val text: Color,
    val muted: Color,
) {
    Light(
        false,
        canvas = Color(0xFFF4F4F5),
        steelCanvas = Color(0xFFECECEE),
        card = Color.White,
        raised = Color(0xFFE9E9EC),
        border = Color(0xFFE6E6E9),
        outline = Color(0xFF7E7F88),
        text = Color(0xFF131316),
        muted = Color(0xFF5C5D66),
    ),
    Sepia(
        false,
        canvas = Color(0xFFF4E9D3),
        steelCanvas = Color(0xFFECDFC5),
        card = Color(0xFFFCF5E6),
        raised = Color(0xFFE8DABD),
        border = Color(0xFFE5D7BA),
        outline = Color(0xFF8A7A5E),
        text = Color(0xFF3B2F1E),
        muted = Color(0xFF66573F),
    ),
    Night(
        true,
        canvas = Color(0xFF0B0B0D),
        steelCanvas = Color(0xFF111113),
        card = Color(0xFF17171A),
        raised = Color(0xFF27272B),
        border = Color(0xFF2A2A2F),
        outline = Color(0xFF7C7C86),
        text = Color(0xFFE4E4E7),
        muted = Color(0xFFA3A3AD),
    ),
}

/** The four highlighters; [Mark.color][com.aynicode.margen.core.Mark] is the position here. */
val Highlighters =
    listOf(
        R.string.yellow to Color(0xFFFFC53D),
        R.string.green to Color(0xFF5FC27E),
        R.string.blue to Color(0xFF5AA9F0),
        R.string.pink to Color(0xFFF27BA5),
    )

private fun colorsOf(page: Page, system: VisualSystem, shades: Accent) =
    (if (page.dark) darkColorScheme() else lightColorScheme()).run {
        val accent = if (page.dark) shades.dark else shades.light
        val canvas = if (system == VisualSystem.Titanium) page.steelCanvas else page.canvas
        val onAccent = if (page.dark) page.canvas else Color.White
        val tint = accent.copy(alpha = if (page.dark) 0.16f else 0.08f).compositeOver(page.card)
        copy(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = tint,
            onPrimaryContainer = accent,
            secondaryContainer = tint,
            onSecondaryContainer = accent,
            primaryFixed = shades.light,
            onPrimaryFixed = Color.White,
            background = canvas,
            onBackground = page.text,
            surface = canvas,
            onSurface = page.text,
            onSurfaceVariant = page.muted,
            surfaceContainerLowest = page.card,
            surfaceContainerLow = page.card,
            surfaceContainer = canvas,
            surfaceContainerHigh = page.card,
            surfaceContainerHighest = page.raised,
            outline = page.outline,
            outlineVariant = page.border,
        )
    }

/** Inter is one variable file: each style picks its weight and optical size from it. */
@OptIn(ExperimentalTextApi::class)
private fun inter(opticalSize: Float) =
    FontFamily(
        listOf(400, 500, 600, 700).map {
            Font(
                R.font.inter,
                FontWeight(it),
                variationSettings =
                    FontVariation.Settings(
                        FontVariation.weight(it),
                        FontVariation.Setting("opsz", opticalSize),
                    ),
            )
        },
    )

private val InterText = inter(14f)
private val InterDisplay = inter(32f)

private val MargenTypography =
    Typography().run {
        fun TextStyle.display(size: Int, spacing: Float) =
            copy(
                fontFamily = InterDisplay,
                fontSize = size.sp,
                lineHeight = (size * 1.15f).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = spacing.em,
            )
        fun TextStyle.text(weight: FontWeight = FontWeight.Normal) =
            copy(fontFamily = InterText, fontWeight = weight, letterSpacing = 0.sp)
        copy(
            headlineLarge = headlineLarge.display(32, -0.03f),
            headlineSmall = headlineSmall.display(24, -0.02f),
            titleLarge = titleLarge.display(20, -0.015f),
            titleMedium = titleMedium.text(FontWeight.SemiBold),
            titleSmall = titleSmall.text(FontWeight.Medium),
            bodyLarge = bodyLarge.text(),
            bodyMedium = bodyMedium.text(),
            bodySmall = bodySmall.text(),
            labelLarge = labelLarge.text(FontWeight.SemiBold),
            labelMedium = labelMedium.text(FontWeight.Medium),
            labelSmall = labelSmall.text(FontWeight.Medium),
        )
    }

private val Rounded =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
        extraExtraLarge = CircleShape,
    )

private val Technical =
    Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(4.dp),
        medium = RoundedCornerShape(6.dp),
        large = RoundedCornerShape(8.dp),
        extraLarge = RoundedCornerShape(12.dp),
        extraExtraLarge = RoundedCornerShape(8.dp),
    )

/** Spacing scale (4 dp grid). */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

@Composable
fun MargenTheme(
    page: Page,
    system: VisualSystem,
    accent: Accent,
    content: @Composable () -> Unit,
) =
    MaterialExpressiveTheme(
        remember(page, system, accent) { colorsOf(page, system, accent) },
        MotionScheme.expressive(),
        if (system == VisualSystem.Bento) Rounded else Technical,
        MargenTypography,
        content,
    )
