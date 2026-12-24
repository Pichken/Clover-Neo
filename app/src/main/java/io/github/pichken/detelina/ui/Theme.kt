package io.github.pichken.detelina.ui

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.cos
import kotlin.math.sin

enum class Look(val label: String, val description: String) {
    MATERIAL("Material You", "Boje sa tvog telefona"),
    AMOLED("Crna rupa", "Čista crna, štedi bateriju"),
    VAPORWAVE("Vaporwave", "Zalazak sunca iz 1986."),
    TERMINAL("Terminal", "Zeleni fosfor i skenlinije"),
    ACID("Acid", "Boje koje se tope"),
    KAFANA("Kafana", "Karirani stolnjak i ćutanje"),
    TOXIC("Toksično", "Upozorenje: radioaktivno"),
    JOGURT("Jogurt", "Svetla, za hrabre"),
}

/** Colors that Material doesn't have. */
data class ExtraColors(val greentext: Color, val quote: Color, val highlight: Color)

val LocalExtraColors = staticCompositionLocalOf { ExtraColors(Color.Green, Color.Cyan, Color.Yellow) }

private fun dark(background: Color, primary: Color, secondary: Color, text: Color): ColorScheme {
    fun surface(amount: Float) = lerp(background, primary, amount)
    return darkColorScheme(
        primary = primary,
        onPrimary = if (primary.luminance() > 0.4f) Color.Black else Color.White,
        primaryContainer = surface(0.28f),
        onPrimaryContainer = text,
        secondary = secondary,
        onSecondary = if (secondary.luminance() > 0.4f) Color.Black else Color.White,
        secondaryContainer = lerp(background, secondary, 0.28f),
        onSecondaryContainer = text,
        tertiary = secondary,
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = surface(0.14f),
        onSurfaceVariant = lerp(text, background, 0.3f),
        surfaceTint = primary,
        surfaceDim = background,
        surfaceBright = surface(0.2f),
        surfaceContainerLowest = background,
        surfaceContainerLow = surface(0.06f),
        surfaceContainer = surface(0.09f),
        surfaceContainerHigh = surface(0.13f),
        surfaceContainerHighest = surface(0.17f),
        outline = lerp(background, text, 0.45f),
        outlineVariant = lerp(background, text, 0.18f),
    )
}

private val amoled = dark(Color.Black, Color(0xFFE8E8E8), Color(0xFF9EC1A9), Color(0xFFE6E6E6))
private val vaporwave = dark(Color(0xFF17082E), Color(0xFFFF71CE), Color(0xFF01CDFE), Color(0xFFF6E9FF))
private val terminal = dark(Color(0xFF020A04), Color(0xFF39FF6A), Color(0xFFB6FF3B), Color(0xFFA6F5B8))
private val acid = dark(Color(0xFF0B0614), Color(0xFFFFE600), Color(0xFFFF3DF2), Color(0xFFFFFFFF))
private val kafana = dark(Color(0xFF1C0A08), Color(0xFFFF6B5A), Color(0xFFE9C46A), Color(0xFFF7E8DC))
private val toxic = dark(Color(0xFF0D0F05), Color(0xFFD4FF00), Color(0xFFFF9F1C), Color(0xFFEFF5D0))
private val jogurt = lightColorScheme(
    primary = Color(0xFFC2185B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E4),
    onPrimaryContainer = Color(0xFF3F001A),
    secondary = Color(0xFF2E7D6B),
    secondaryContainer = Color(0xFFCDEEE4),
    onSecondaryContainer = Color(0xFF00201A),
    background = Color(0xFFFFF8F9),
    surface = Color(0xFFFFF8F9),
    surfaceVariant = Color(0xFFF7E4E9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF0F3),
    surfaceContainer = Color(0xFFFCEAEE),
    surfaceContainerHigh = Color(0xFFF8E3E8),
    surfaceContainerHighest = Color(0xFFF3DCE2),
)

@Composable
fun colorsOf(look: Look): ColorScheme {
    val context = LocalContext.current
    return when (look) {
        Look.MATERIAL -> {
            val night = isSystemInDarkTheme()
            when {
                Build.VERSION.SDK_INT >= 31 && night -> dynamicDarkColorScheme(context)
                Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
                night -> dark(Color(0xFF101512), Color(0xFF7EDB9F), Color(0xFFB4CCBB), Color(0xFFE0E4DF))
                else -> lightColorScheme(primary = Color(0xFF1C6B3F), secondary = Color(0xFF4F6354))
            }
        }
        Look.AMOLED -> amoled
        Look.VAPORWAVE -> vaporwave
        Look.TERMINAL -> terminal
        Look.ACID -> acid
        Look.KAFANA -> kafana
        Look.TOXIC -> toxic
        Look.JOGURT -> jogurt
    }
}

private fun Typography.withFont(font: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = font)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

@Composable
fun DetelinaTheme(look: Look, effects: Boolean, content: @Composable () -> Unit) {
    val colors = colorsOf(look)
    val light = colors.background.luminance() > 0.5f
    val extra = if (light) {
        ExtraColors(Color(0xFF4F7A1C), Color(0xFF1B5FA8), Color(0xFFB26A00))
    } else when (look) {
        Look.TERMINAL -> ExtraColors(Color(0xFFD9FF7A), Color(0xFF6BFFE0), Color(0xFFFFE66B))
        Look.VAPORWAVE -> ExtraColors(Color(0xFF05FFA1), Color(0xFF01CDFE), Color(0xFFFFFB96))
        else -> ExtraColors(Color(0xFF9CCC65), Color(0xFF8AB8FF), Color(0xFFFFD54F))
    }

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
    }

    val typography = if (look == Look.TERMINAL) Typography().withFont(FontFamily.Monospace) else Typography()
    MaterialTheme(colorScheme = colors, typography = typography) {
        CompositionLocalProvider(LocalExtraColors provides extra, LocalContentColor provides colors.onBackground) {
            Box(Modifier.fillMaxSize().background(colors.background)) {
                if (effects) Backdrop(look, Modifier.fillMaxSize())
                content()
            }
        }
    }
}

/**
 * The background of the crazy themes. The animation is only read while drawing, so the screens on
 * top of it are not recomposed for every frame.
 */
@Composable
fun Backdrop(look: Look, modifier: Modifier) {
    when (look) {
        Look.VAPORWAVE, Look.ACID -> {
            val transition = rememberInfiniteTransition(label = "backdrop")
            val time by transition.animateFloat(
                0f, 1f, infiniteRepeatable(tween(if (look == Look.ACID) 24000 else 4000, easing = LinearEasing), RepeatMode.Restart),
                label = "time"
            )
            Canvas(modifier) { if (look == Look.ACID) acidBlobs(time) else sunset(time) }
        }
        Look.TERMINAL -> Canvas(modifier) {
            val step = 3.dp.toPx()
            var y = 0f
            while (y < size.height) {
                drawRect(Color(0x1639FF6A), Offset(0f, y), Size(size.width, 1.dp.toPx()))
                y += step
            }
            drawRect(Brush.radialGradient(listOf(Color(0x2239FF6A), Color.Transparent), center, size.height * 0.6f))
        }
        Look.KAFANA -> Canvas(modifier) {
            val cell = 36.dp.toPx()
            val color = Color(0x17FF4B3A)
            var x = 0f
            while (x < size.width) {
                drawRect(color, Offset(x, 0f), Size(cell / 2, size.height))
                x += cell
            }
            var y = 0f
            while (y < size.height) {
                drawRect(color, Offset(0f, y), Size(size.width, cell / 2))
                y += cell
            }
        }
        Look.TOXIC -> Canvas(modifier) {
            // Warning tape
            val stripe = 26.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(Color(0x0FD4FF00), Offset(x, size.height), Offset(x + size.height, 0f), stripe / 2)
                x += stripe * 1.5f
            }
        }
        else -> Unit
    }
}

private fun DrawScope.sunset(time: Float) {
    val horizon = size.height * 0.62f
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF17082E), Color(0xFF3B1361), Color(0xFF7A1F6E)), 0f, horizon),
        size = Size(size.width, horizon), alpha = 0.75f
    )
    val radius = size.width * 0.3f
    val sun = Offset(size.width / 2, horizon - radius * 0.55f)
    drawCircle(
        Brush.verticalGradient(listOf(Color(0xFFFFD319), Color(0xFFFF2975)), sun.y - radius, sun.y + radius),
        radius, sun, alpha = 0.30f
    )
    drawRect(Color(0xFF12051F), Offset(0f, horizon), Size(size.width, size.height - horizon))
    val line = Color(0x5501CDFE)
    val width = 1.dp.toPx()
    val height = size.height - horizon
    for (i in 0 until 9) {
        val depth = (i + time) / 9f
        val y = horizon + height * depth * depth
        drawLine(line, Offset(0f, y), Offset(size.width, y), width)
    }
    for (i in -10..10) {
        drawLine(line, Offset(size.width / 2 + i * size.width * 0.05f, horizon), Offset(size.width / 2 + i * size.width * 0.35f, size.height), width)
    }
}

private fun DrawScope.acidBlobs(time: Float) {
    val angle = time * 2 * Math.PI.toFloat()
    for (i in 0 until 5) {
        val phase = i * 1.257f
        // Whole numbers of turns, so that the loop has no jump
        val center = Offset(
            size.width * (0.5f + 0.45f * sin(angle * (1 + i % 2) + phase)),
            size.height * (0.5f + 0.45f * cos(angle * (1 + (i + 1) % 2) + phase * 2)),
        )
        val color = Color.hsv((time * 360f + i * 72f) % 360f, 0.95f, 1f)
        val radius = size.width * 0.65f
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.34f), Color.Transparent), center, radius), radius, center)
    }
}
