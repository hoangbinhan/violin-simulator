package com.hoangbinhan.violinsim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.core.BowDir
import com.hoangbinhan.violinsim.game.BowEngine
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Which hand holds the phone. Left-handed players see everything mirrored: pull goes left. */
object Hand {
    @Volatile var left = false
}

/** True when [dir] is drawn pointing right on screen. */
fun pointsRight(dir: BowDir): Boolean = (dir == BowDir.PULL) != Hand.left

fun arrowLabel(dir: BowDir): String = if (pointsRight(dir)) "${dir.label} →" else "← ${dir.label}"

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, color: Color = Palette.pull, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = if (color == Palette.panel) Palette.text else Color(0xFF1A1420),
        ),
    ) { Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
        Text(text, fontSize = 17.sp, color = Palette.text)
    }
}

@Composable
fun Title(text: String) = Text(text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Palette.text)

@Composable
fun Body(text: String, color: Color = Palette.dim) = Text(text, fontSize = 17.sp, color = color, lineHeight = 24.sp)

fun fmtMs(v: Double): String = if (v < 0) "?" else "${v.roundToInt()} ms"

/** Small latency readout shown on every screen where the bow makes sound. */
@Composable
fun LatencyHud(engine: BowEngine, modifier: Modifier = Modifier) {
    var r by remember { mutableStateOf(engine.readout()) }
    LaunchedEffect(Unit) {
        while (true) { r = engine.readout(); delay(300) }
    }
    val off = r.offsetMs.roundToInt()
    Text(
        "Trễ ra loa ${fmtMs(r.outputLatencyMs)} · Vung→tiếng ≈ ${fmtMs(r.motionToSoundMs)} · " +
            "Cảm biến ${r.sensorRateHz.roundToInt()} Hz · Lệch chỉnh ${if (off >= 0) "+" else ""}$off ms",
        fontSize = 12.sp, color = Palette.dim, modifier = modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/** Live bar: how fast and in which direction the phone is moving right now. */
@Composable
fun BowMeter(engine: BowEngine, modifier: Modifier = Modifier) {
    var speed by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) { speed = engine.liveSpeed; delay(16) }
    }
    val frac = (abs(speed) / (engine.profile.typicalPeak * 1.4f)).coerceIn(0f, 1f)
    Row(modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp)).background(Palette.panel)) {
        // Positive speed is a pull; it fills toward the side pull points to.
        val rightward = (speed > 0) != Hand.left
        val c = if (speed > 0) Palette.pull else Palette.push
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
            if (speed != 0f && !rightward) Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(c))
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            if (speed != 0f && rightward) Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(c))
        }
    }
}

@Composable
fun ScreenColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) { content() }
}
