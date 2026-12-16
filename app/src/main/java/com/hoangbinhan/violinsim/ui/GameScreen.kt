package com.hoangbinhan.violinsim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.core.BowDir
import com.hoangbinhan.violinsim.core.Grade
import com.hoangbinhan.violinsim.core.MissReason
import com.hoangbinhan.violinsim.core.Songs
import com.hoangbinhan.violinsim.game.BowEngine
import com.hoangbinhan.violinsim.game.GameSession
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

/** Draws a fat arrow pointing right (pull) or left (push), centered at [c]. */
fun DrawScope.drawBigArrow(dir: BowDir, color: Color, w: Float, h: Float, c: Offset) {
    val s = if (dir == BowDir.PULL) 1f else -1f
    val shaft = h * 0.34f
    val headW = w * 0.38f
    val p = Path().apply {
        moveTo(c.x - s * w / 2, c.y - shaft / 2)
        lineTo(c.x + s * (w / 2 - headW), c.y - shaft / 2)
        lineTo(c.x + s * (w / 2 - headW), c.y - h / 2)
        lineTo(c.x + s * w / 2, c.y)
        lineTo(c.x + s * (w / 2 - headW), c.y + h / 2)
        lineTo(c.x + s * (w / 2 - headW), c.y + shaft / 2)
        lineTo(c.x - s * w / 2, c.y + shaft / 2)
        close()
    }
    drawPath(p, color)
}

private const val APPROACH_SEC = 1.6

@Composable
fun GameScreen(engine: BowEngine, go: (Screen) -> Unit) {
    val session = remember { GameSession(engine, Songs.odeToJoy) }
    var frameNs by remember { mutableLongStateOf(0L) }
    val measurer = rememberTextMeasurer()

    DisposableEffect(session) { onDispose { session.stop() } }
    LaunchedEffect(session) {
        val gen = engine.generation
        val restarts = NativeAudio.nativeRestartCount()
        session.start()
        while (isActive) {
            frameNs = withFrameNanos { it }
            if (engine.generation != gen || NativeAudio.nativeRestartCount() != restarts) {
                // Audio was interrupted (app left, headphones changed...): the song clock is gone.
                session.stop(); go(Screen.Home); break
            }
            if (session.frame()) {
                session.stop(); go(Screen.Result(session)); break
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (frameNs < 0L) return@Canvas // reading frameNs redraws every frame
            drawGame(session, engine, measurer)
        }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val j = session.judge
                @Suppress("UNUSED_VARIABLE") val tick = frameNs // recompose the score every frame
                Text("${j.score}", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Palette.text, modifier = Modifier.weight(1f))
                Text(if (j.combo >= 2) "Chuỗi ${j.combo} ×${j.multiplier}" else "", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = Palette.good, modifier = Modifier.weight(1f))
                TextButton(onClick = { session.stop(); go(Screen.Home) }) { Text("Thoát", color = Palette.dim, fontSize = 16.sp) }
            }
            LatencyHud(engine)
        }
    }
}

private fun DrawScope.drawGame(session: GameSession, engine: BowEngine, measurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val song = session.song
    val judge = session.judge
    val offset = engine.profile.offsetMs / 1000.0
    val now = session.now()
    val t = if (now.isNaN()) -1.0 else now - offset  // judged time, so notes reach the line when the player should hit
    val lineY = h * 0.74f
    val topY = h * 0.12f

    // Audience meter along the left edge.
    val meterH = h * 0.5f
    val aud = judge.audience / 100f
    drawRoundRect(Palette.panel, Offset(8f, topY), Size(18f, meterH), CornerRadius(9f))
    drawRoundRect(
        if (aud > 0.3f) Palette.perfect else Palette.miss,
        Offset(8f, topY + meterH * (1 - aud)), Size(18f, meterH * aud), CornerRadius(9f),
    )

    // Next note: tint the bottom of the screen with its direction color (readable from the corner of the eye).
    val next = song.notes.firstOrNull { judge.mark(it.index) == null && song.timeOf(it) > t - judge.goodWindowSec }
    if (next != null) {
        val dt = song.timeOf(next) - t
        val a = (0.35f * (1f - (dt / APPROACH_SEC).toFloat().coerceIn(0f, 1f))) + 0.08f
        drawRect(dirColor(next.dir).copy(alpha = a), Offset(0f, lineY), Size(w, h - lineY))
        val label = measurer.measure(
            if (next.dir == BowDir.PULL) "KÉO →" else "← ĐẨY",
            TextStyle(fontSize = 54.sp, fontWeight = FontWeight.Black, color = dirColor(next.dir)),
        )
        drawText(label, topLeft = Offset((w - label.size.width) / 2, lineY + (h - lineY - label.size.height) / 2))
    }

    // Hit line.
    drawLine(Palette.text, Offset(w * 0.04f, lineY), Offset(w * 0.96f, lineY), strokeWidth = 10f)

    // Notes falling to the line.
    val noteW = w * 0.80f
    val noteH = h * 0.12f
    for (n in song.notes) {
        val dt = song.timeOf(n) - t
        if (dt > APPROACH_SEC) break
        if (dt < -0.25) continue
        if (judge.mark(n.index) != null) continue
        val y = lineY - (dt / APPROACH_SEC).toFloat() * (lineY - topY)
        val color = dirColor(n.dir)
        val left = (w - noteW) / 2
        drawRoundRect(color, Offset(left, y - noteH / 2), Size(noteW, noteH), CornerRadius(28f))
        if (n.strong) drawRoundRect(Palette.text, Offset(left, y - noteH / 2), Size(noteW, noteH), CornerRadius(28f), style = Stroke(10f))
        drawBigArrow(n.dir, Color(0xFF1A1420), noteW * 0.5f, noteH * 0.62f, Offset(w / 2, y))
        if (n.strong) {
            val tl = measurer.measure("MẠNH", TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFF1A1420)))
            drawText(tl, topLeft = Offset(left + 20f, y - tl.size.height / 2))
        }
    }

    // Count-in numbers.
    if (!now.isNaN()) {
        val beat = now / song.secPerBeat
        if (beat >= -0.2 && beat < song.countInBeats) {
            val num = measurer.measure("${song.countInBeats - beat.toInt().coerceAtLeast(0)}",
                TextStyle(fontSize = 120.sp, fontWeight = FontWeight.Black, color = Palette.text))
            drawText(num, topLeft = Offset((w - num.size.width) / 2, h * 0.30f))
        }
    }

    // Judgement flash + word.
    val fb = session.feedback
    if (fb != null) {
        val age = (System.nanoTime() - fb.atNs) / 1e9f
        if (age < 0.6f) {
            val c = when (fb.grade) { Grade.PERFECT -> Palette.perfect; Grade.GOOD -> Palette.good; Grade.MISS -> Palette.miss }
            drawRect(c.copy(alpha = (0.35f * (1f - age / 0.3f)).coerceAtLeast(0f)))
            val word = when {
                fb.reason == MissReason.WRONG_DIRECTION -> "SAI CHIỀU!"
                fb.grade == Grade.PERFECT -> "HOÀN HẢO"
                fb.grade == Grade.GOOD -> if (fb.errorMs > 0) "TỐT (trễ)" else "TỐT (sớm)"
                else -> "TRƯỢT"
            }
            val tl = measurer.measure(word, TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Black, color = c))
            drawText(tl, topLeft = Offset((w - tl.size.width) / 2, lineY - noteH * 1.9f))
            val ms = measurer.measure("${if (fb.errorMs >= 0) "+" else ""}${fb.errorMs.roundToInt()} ms",
                TextStyle(fontSize = 18.sp, color = Palette.dim))
            drawText(ms, topLeft = Offset((w - ms.size.width) / 2, lineY - noteH * 1.9f + tl.size.height))
        }
    }

    // Live bow bar at the very bottom.
    val spd = engine.liveSpeed
    val frac = (abs(spd) / (engine.profile.typicalPeak * 1.4f)).coerceIn(0f, 1f)
    val barY = h - 14f
    drawLine(Palette.panel, Offset(0f, barY), Offset(w, barY), strokeWidth = 14f)
    drawLine(if (spd >= 0) Palette.pull else Palette.push, Offset(w / 2, barY), Offset(w / 2 + (if (spd >= 0) 1 else -1) * frac * w / 2, barY), strokeWidth = 14f)
}
