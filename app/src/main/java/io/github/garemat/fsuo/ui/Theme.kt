package io.github.garemat.fsuo.ui

import android.graphics.Typeface
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.garemat.fsuo.game.UnitState

/** Every colour in the app. Change them here and the whole app follows. */
object Palette {
    val Background = Color(0xFF10100F)
    val Panel = Color(0xFF1B1B19)
    val PanelRaised = Color(0xFF272623)
    val Line = Color(0xFF39372F)
    val Gold = Color(0xFFD4B36E)
    val Text = Color(0xFFF5EFE2)
    val Muted = Color(0xFFB8B4A8)
    val Green = Color(0xFF8DB391)
    val Amber = Color(0xFFE0A64F)
    val Red = Color(0xFFE08A7B)
    val MapGround = Color(0xFF263640)
    val MapBlue = Color(0xFF4F7C9B)
    val MapRust = Color(0xFFA8735C)
}

fun stateColor(state: UnitState): Color = when (state) {
    UnitState.STEADY -> Palette.Green
    UnitState.SHAKEN -> Palette.Amber
    UnitState.PINNED -> Color(0xFFE58B4A)
    UnitState.BROKEN -> Palette.Red
    UnitState.REMOVED -> Palette.Muted
}

private val colors = darkColorScheme(
    primary = Palette.Gold,
    onPrimary = Palette.Background,
    primaryContainer = Color(0xFF4A3E22),
    onPrimaryContainer = Palette.Text,
    secondary = Palette.Gold,
    onSecondary = Palette.Background,
    secondaryContainer = Color(0xFF3B3422),
    onSecondaryContainer = Palette.Text,
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Background,
    onSurface = Palette.Text,
    surfaceVariant = Palette.PanelRaised,
    onSurfaceVariant = Palette.Muted,
    surfaceContainerLowest = Palette.Background,
    surfaceContainerLow = Palette.Panel,
    surfaceContainer = Palette.Panel,
    surfaceContainerHigh = Palette.PanelRaised,
    surfaceContainerHighest = Palette.PanelRaised,
    outline = Color(0xFF7A7565),
    outlineVariant = Palette.Line,
    error = Palette.Red,
    onError = Palette.Background,
)

private val Condensed = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

private fun heading(size: Int, line: Int) =
    TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp)

private val type = Typography(
    headlineMedium = heading(30, 34),
    headlineSmall = heading(25, 29),
    titleLarge = heading(22, 26),
    titleMedium = heading(18, 22),
    titleSmall = heading(15, 19),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = CutCornerShape(topEnd = 10.dp),
    large = CutCornerShape(topEnd = 14.dp),
    extraLarge = CutCornerShape(topEnd = 18.dp),
)

@Composable
fun FsuoTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colors, typography = type, shapes = shapes, content = content)
