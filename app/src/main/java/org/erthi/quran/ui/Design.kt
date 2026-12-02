package org.erthi.quran.ui

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import org.erthi.quran.R
import org.erthi.quran.data.Appearance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val Emerald = Color(0xFF06372D)
internal val Gold = Color(0xFFDDB87A)
internal val Ivory = Color(0xFFFFF3D9)
internal val Amiri = FontFamily(Font(R.font.amiri_regular), Font(R.font.amiri_bold, FontWeight.Bold))

private val Day = lightColorScheme(
    primary = Color(0xFF145746), onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EBDE), onPrimaryContainer = Color(0xFF12372B),
    secondary = Color(0xFF765423), secondaryContainer = Color(0xFFF5E5C7),
    onSecondaryContainer = Color(0xFF382512),
    background = Color(0xFFFAF4E9), onBackground = Color(0xFF192923),
    surface = Color(0xFFFFFAF0), onSurface = Color(0xFF192923),
    surfaceVariant = Color(0xFFF0E7D8), onSurfaceVariant = Color(0xFF50493D),
    outline = Color(0xFF867455), outlineVariant = Color(0xFFD9C7A8),
)
private val Night = darkColorScheme(
    primary = Color(0xFFACD6BD), onPrimary = Color(0xFF0B3527),
    primaryContainer = Color(0xFF194638), onPrimaryContainer = Color(0xFFDAEEE2),
    secondary = Gold, secondaryContainer = Color(0xFF4B3721), onSecondaryContainer = Ivory,
    background = Color(0xFF14221E), onBackground = Color(0xFFF2E9D9),
    surface = Color(0xFF1A2B25), onSurface = Color(0xFFF2E9D9),
    surfaceVariant = Color(0xFF2B3830), onSurfaceVariant = Color(0xFFE3DBC9),
    outline = Color(0xFFB2A287), outlineVariant = Color(0xFF665C4B),
)

@Composable
internal fun ErthiTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
            }
        }
    }
    val defaults = Typography()
    val typography = defaults.copy(
        displaySmall = defaults.displaySmall.copy(fontFamily = Amiri, fontWeight = FontWeight.Bold),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = Amiri, fontWeight = FontWeight.Bold),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = Amiri, fontWeight = FontWeight.Bold),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = Amiri, fontWeight = FontWeight.Bold),
    )
    MaterialTheme(if (dark) Night else Day, typography = typography, content = content)
}

internal fun arNumber(number: Int) = number.toString().map {
    if (it in '0'..'9') '٠' + (it - '0') else it
}.joinToString("")

internal fun parseNumber(input: String): Int? =
    input.trim().map { Character.digit(it, 10) }.takeIf { it.isNotEmpty() && it.all { digit -> digit >= 0 } }
        ?.joinToString("")?.toIntOrNull()

@Composable
internal fun Lattice(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val step = 46f * density
        for (row in 0..(size.height / step).toInt() + 1) {
            for (column in 0..(size.width / step).toInt() + 1) {
                val center = Offset(column * step, row * step)
                val star = Path()
                repeat(16) { point ->
                    val angle = point * PI / 8 - PI / 2
                    val radius = step * if (point % 2 == 0) .49f else .29f
                    val x = center.x + cos(angle).toFloat() * radius
                    val y = center.y + sin(angle).toFloat() * radius
                    if (point == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, color, style = Stroke(1.2f * density))
            }
        }
    }
}

@Composable
internal fun ArchEmblem(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun arch(inset: Float) = Path().apply {
            moveTo(w * inset, h * .90f)
            lineTo(w * inset, h * .52f)
            cubicTo(w * inset, h * .26f, w * .38f, h * .25f, w * .5f, h * (.02f + inset))
            cubicTo(w * .62f, h * .25f, w * (1 - inset), h * .26f, w * (1 - inset), h * .52f)
            lineTo(w * (1 - inset), h * .90f)
            close()
        }
        drawPath(arch(.08f), Color(0xFF184638))
        drawPath(arch(.08f), Gold, style = Stroke(2f * density))
        drawPath(arch(.145f), Gold.copy(alpha = .46f), style = Stroke(1.2f * density))
        val openBook = Path().apply {
            moveTo(w * .50f, h * .62f)
            quadraticTo(w * .37f, h * .49f, w * .245f, h * .53f)
            lineTo(w * .245f, h * .72f)
            quadraticTo(w * .36f, h * .69f, w * .50f, h * .81f)
            quadraticTo(w * .64f, h * .69f, w * .755f, h * .72f)
            lineTo(w * .755f, h * .53f)
            quadraticTo(w * .63f, h * .49f, w * .50f, h * .62f)
            close()
        }
        drawPath(openBook, Ivory)
        drawPath(openBook, Gold, style = Stroke(1.5f * density))
        drawLine(Gold, Offset(w * .50f, h * .62f), Offset(w * .50f, h * .81f), 1.5f * density)
        for (line in 0..2) {
            val y = h * (.574f + line * .041f)
            drawLine(Gold, Offset(w * .29f, y), Offset(w * .445f, y + h * .041f), density)
            drawLine(Gold, Offset(w * .555f, y + h * .041f), Offset(w * .71f, y), density)
        }
        val diamond = Path().apply {
            moveTo(w * .5f, h * .292f)
            lineTo(w * .535f, h * .339f)
            lineTo(w * .5f, h * .386f)
            lineTo(w * .465f, h * .339f)
            close()
        }
        drawPath(diamond, Gold)
    }
}
