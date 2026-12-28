package io.github.garemat.fsuo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.garemat.fsuo.data.Mission

// Board measurements in inches, from the mission pack.
private const val BOARD = 36f
private const val ZONE = 8f
private const val HALF = 18f

private data class Zone(val x: Float, val y: Float, val width: Float, val height: Float)

/** Objective positions in inches from the top-left corner. */
fun objectivePositions(layout: String): Map<String, Pair<Float, Float>> = when (layout) {
    "vertical" -> mapOf("A" to (18f to 9f), "B" to (18f to 18f), "C" to (18f to 27f))
    "diagonal-nw-se" -> mapOf("A" to (9f to 9f), "B" to (18f to 18f), "C" to (27f to 27f))
    "diagonal-sw-ne" -> mapOf("A" to (9f to 27f), "B" to (18f to 18f), "C" to (27f to 9f))
    else -> mapOf("A" to (9f to 18f), "B" to (18f to 18f), "C" to (27f to 18f))
}

private fun blueZones(layout: String) = when (layout) {
    "horizontal" -> listOf(Zone(0f, 0f, BOARD, ZONE))
    "vertical" -> listOf(Zone(0f, 0f, ZONE, BOARD))
    else -> listOf(Zone(0f, 0f, HALF, ZONE), Zone(0f, ZONE, ZONE, HALF - ZONE))
}

/** The board seen from above, drawn from the mission's layout. The priority objective is filled in gold. */
@Composable
fun MissionMap(mission: Mission, priority: String? = null) {
    val measurer = rememberTextMeasurer()
    val sectorStyle = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.75f))
    val markerStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val zones = when (mission.layout) {
        "horizontal" -> "Blue deploys along the top edge, rust along the bottom."
        "vertical" -> "Blue deploys along the left edge, rust along the right."
        else -> "Blue deploys in the top-left corner, rust in the bottom-right."
    }
    Canvas(
        Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "Map of ${mission.name}. $zones" },
    ) {
        val inch = size.width / BOARD
        drawRect(Palette.MapGround)
        for (zone in blueZones(mission.layout)) {
            val area = Size(zone.width * inch, zone.height * inch)
            drawRect(Palette.MapBlue, Offset(zone.x * inch, zone.y * inch), area)
            // Rust is always blue turned half way round.
            drawRect(Palette.MapRust, Offset((BOARD - zone.x - zone.width) * inch, (BOARD - zone.y - zone.height) * inch), area)
        }
        val dashes = PathEffect.dashPathEffect(floatArrayOf(inch * 0.7f, inch * 0.5f))
        val middle = HALF * inch
        drawLine(Color.White.copy(alpha = 0.35f), Offset(middle, 0f), Offset(middle, size.height), 1.dp.toPx(), pathEffect = dashes)
        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, middle), Offset(size.width, middle), 1.dp.toPx(), pathEffect = dashes)

        listOf("Q1" to (13f to 13f), "Q2" to (23f to 13f), "Q3" to (13f to 23f), "Q4" to (23f to 23f)).forEach { (name, spot) ->
            val style = if (name in mission.prioritySectors) sectorStyle.copy(color = Palette.Gold, fontWeight = FontWeight.Bold) else sectorStyle
            val text = measurer.measure(name, style)
            drawText(text, topLeft = Offset(spot.first * inch - text.size.width / 2, spot.second * inch - text.size.height / 2))
        }
        for ((letter, spot) in objectivePositions(mission.layout)) {
            val centre = Offset(spot.first * inch, spot.second * inch)
            val filled = priority == null || priority == letter
            drawCircle(Palette.Background, 2.1f * inch, centre)
            drawCircle(if (filled) Palette.Gold else Palette.Text, 1.8f * inch, centre)
            val text = measurer.measure(letter, markerStyle.copy(color = Palette.Background))
            drawText(text, topLeft = Offset(centre.x - text.size.width / 2, centre.y - text.size.height / 2))
        }
    }
}
