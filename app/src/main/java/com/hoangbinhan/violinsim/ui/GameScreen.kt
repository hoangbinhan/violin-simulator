package com.hoangbinhan.violinsim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.core.BowDir
import com.hoangbinhan.violinsim.core.Grade
import com.hoangbinhan.violinsim.core.MissReason
import com.hoangbinhan.violinsim.core.Songs
import com.hoangbinhan.violinsim.core.ViolinString
import com.hoangbinhan.violinsim.game.BowEngine
import com.hoangbinhan.violinsim.game.GameSession
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.ceil

/** Draws a fat arrow pointing the way [dir] goes on screen (mirrored for left-handed players). */
fun DrawScope.drawBigArrow(dir: BowDir, color: Color, w: Float, h: Float, c: Offset) {
    val s = if (pointsRight(dir)) 1f else -1f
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
private const val WALKOUT_SHOW_SEC = 2.0

/** Audience mood as a face, readable at a glance from arm's length. */
fun audienceFace(level: Float): String = when {
    level >= 85 -> "😍"
    level >= 65 -> "😄"
    level >= 45 -> "🙂"
    level >= 30 -> "😐"
    level >= 15 -> "😠"
    else -> "🤬"
}

@Composable
fun GameScreen(engine: BowEngine, songId: String, go: (Screen) -> Unit) {
    val song = remember(songId) { Songs.byId(songId) }
    var attempt by remember { mutableIntStateOf(0) }
    val session = remember(song, attempt) { GameSession(engine, song) }
    var frameNs by remember { mutableLongStateOf(0L) }
    // Most labels repeat every frame; a bigger cache keeps them from being laid out again.
    val measurer = rememberTextMeasurer(cacheSize = 48)

    DisposableEffect(session) { onDispose { session.stop() } }
    LaunchedEffect(session) {
        var gen = engine.generation
        var restarts = NativeAudio.nativeRestartCount()
        session.start()
        while (isActive) {
            frameNs = withFrameNanos { it }
            if (engine.generation != gen || NativeAudio.nativeRestartCount() != restarts) {
                // Audio was interrupted (app left, headphones changed...): pause, let the player resume.
                gen = engine.generation
                restarts = NativeAudio.nativeRestartCount()
                session.pause()
            }
            when (session.frame()) {
                GameSession.State.FINISHED -> { go(Screen.Result(session)); break }
                GameSession.State.FAILED ->
                    if ((System.nanoTime() - session.failedAtNs) / 1e9 > WALKOUT_SHOW_SEC) { go(Screen.Result(session)); break }
                else -> Unit
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (frameNs < 0L) return@Canvas // reading frameNs redraws every frame
            drawGame(session, engine, measurer)
        }
        Column(Modifier.fillMaxWidth()) {
            @Suppress("UNUSED_VARIABLE") val tick = frameNs // recompose the score every frame
            val j = session.judge
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${j.score}", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Palette.text, modifier = Modifier.weight(1f))
                Text(if (j.combo >= 2) "Chuỗi ${j.combo} ×${j.multiplier}" else "", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = Palette.good, modifier = Modifier.weight(1f))
                TextButton(onClick = { session.pause() }, enabled = session.state == GameSession.State.PLAYING) {
                    Text("Dừng", color = Palette.dim, fontSize = 16.sp)
                }
            }
            AudienceBar(j.audience, j.canFail)
        }
        when (session.state) {
            GameSession.State.PAUSED -> PauseOverlay(
                onResume = { session.resume() },
                onRestart = { session.stop(); attempt++ },
                onQuit = { session.stop(); go(Screen.Home) },
            )
            GameSession.State.FAILED -> WalkoutOverlay()
            else -> Unit
        }
    }
}

@Composable
private fun AudienceBar(level: Float, canFail: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(audienceFace(level), fontSize = 30.sp)
        Box(Modifier.padding(start = 8.dp).weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Palette.panel)) {
            Box(Modifier.fillMaxWidth((level / 100f).coerceIn(0f, 1f)).height(14.dp)
                .background(if (level > 30) Palette.perfect else Palette.miss))
        }
        if (!canFail) Text(" bài tập", fontSize = 13.sp, color = Palette.dim)
    }
}

@Composable
private fun PauseOverlay(onResume: () -> Unit, onRestart: () -> Unit, onQuit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Palette.bg.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Title("Tạm dừng")
            Body("Bấm tiếp tục, nghe 3 tiếng đếm rồi vung tiếp từ chỗ vừa dừng.")
            BigButton("Tiếp tục", color = Palette.push, onClick = onResume)
            QuietButton("Chơi lại từ đầu", onClick = onRestart)
            QuietButton("Thoát ra menu", onClick = onQuit)
        }
    }
}

@Composable
private fun WalkoutOverlay() {
    Box(Modifier.fillMaxSize().background(Palette.bg.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Khán giả đã bỏ về", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.text, textAlign = TextAlign.Center)
            Body("Bài dừng ở đây.")
        }
    }
}

private fun DrawScope.drawGame(session: GameSession, engine: BowEngine, measurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val song = session.song
    val judge = session.judge
    val offset = engine.profile.offsetMs / 1000.0
    val now = if (session.state == GameSession.State.PAUSED) Double.NaN else session.now()
    val t = if (now.isNaN()) -1.0 else now - offset  // judged time, so notes reach the line when the player should hit
    val lineY = h * 0.74f
    val topY = h * 0.16f
    val ink = Color(0xFF1A1420)
    val lanes = session.strings

    // String mode: 4 lanes G D A E, the one the tilt picks is lit (spec 007).
    if (lanes) {
        val cur = engine.currentString
        ViolinString.entries.forEachIndexed { i, st ->
            val cx = laneCenter(i) * w
            val lit = st == cur
            drawRect(stringColor(st).copy(alpha = if (lit) 0.22f else 0.06f), Offset(cx - w * 0.12f, 0f), Size(w * 0.24f, lineY))
            if (lit) drawLine(stringColor(st), Offset(cx - w * 0.12f, lineY), Offset(cx + w * 0.12f, lineY), strokeWidth = 22f)
            val nm = measurer.measure(st.viName, TextStyle(fontSize = if (lit) 22.sp else 17.sp, fontWeight = FontWeight.Black,
                color = if (lit) stringColor(st) else Palette.dim))
            drawText(nm, topLeft = Offset(cx - nm.size.width / 2, lineY + 14f))
        }
    }

    // Next note: tint the bottom of the screen with its direction color (readable from the corner of the eye).
    val next = if (now.isNaN()) null else song.notes.firstOrNull { judge.mark(it.index) == null && song.timeOf(it) > t - judge.goodWindowSec }
    if (next != null && session.state == GameSession.State.PLAYING) {
        val dt = song.timeOf(next) - t
        val a = (0.35f * (1f - (dt / APPROACH_SEC).toFloat().coerceIn(0f, 1f))) + 0.08f
        drawRect(dirColor(next.dir).copy(alpha = a), Offset(0f, lineY), Size(w, h - lineY))
        val word = arrowLabel(next.dir) + when {
            next.strong -> " MẠNH"
            next.soft -> " nhẹ"
            else -> ""
        } + if (lanes) " · ${next.string.viName}" else ""
        val label = measurer.measure(word, TextStyle(fontSize = if (lanes) 40.sp else 50.sp, fontWeight = FontWeight.Black, color = dirColor(next.dir)))
        drawText(label, topLeft = Offset((w - label.size.width) / 2, lineY + (h - lineY - label.size.height) / 2 + if (lanes) 18f else 0f))
    }

    // Hit line.
    drawLine(Palette.text, Offset(w * 0.04f, lineY), Offset(w * 0.96f, lineY), strokeWidth = 10f)

    // Notes falling to the line. Strong notes are wide with a white rim; soft ones narrow and see-through.
    val noteH = h * 0.12f
    if (!now.isNaN()) for (n in song.notes) {
        val dt = song.timeOf(n) - t
        if (dt > APPROACH_SEC) break
        if (dt < -0.25) continue
        if (judge.mark(n.index) != null) continue
        val y = lineY - (dt / APPROACH_SEC).toFloat() * (lineY - topY)
        val color = dirColor(n.dir)
        val noteW = w * if (lanes) {
            when { n.strong -> 0.235f; n.soft -> 0.17f; else -> 0.21f }
        } else {
            when { n.strong -> 0.9f; n.soft -> 0.6f; else -> 0.8f }
        }
        val cx = if (lanes) laneCenter(n.string.ordinal) * w else w / 2
        val left = cx - noteW / 2
        val tl = Offset(left, y - noteH / 2)
        val sz = Size(noteW, noteH)
        if (n.soft) {
            drawRoundRect(color.copy(alpha = 0.45f), tl, sz, CornerRadius(28f))
            drawRoundRect(color, tl, sz, CornerRadius(28f), style = Stroke(6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))))
        } else {
            drawRoundRect(color, tl, sz, CornerRadius(28f))
        }
        if (n.strong) drawRoundRect(Palette.text, tl, sz, CornerRadius(28f), style = Stroke(10f))
        drawBigArrow(n.dir, ink, noteW * if (lanes) 0.72f else 0.5f, noteH * 0.62f, Offset(cx, y))
        val tag = if (lanes) null else when { n.strong -> "MẠNH"; n.soft -> "nhẹ"; else -> null }
        if (tag != null) {
            val tg = measurer.measure(tag, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (n.soft) Palette.text else ink))
            drawText(tg, topLeft = Offset(left + 20f, y - tg.size.height / 2))
        }
    }

    // Count-in numbers, at the start and after a resume.
    if (!now.isNaN()) {
        val beat = now / song.secPerBeat
        val resumeLeft = (session.resumeFromSec - now) / song.secPerBeat
        val number = when {
            beat >= -0.2 && beat < song.countInBeats -> song.countInBeats - beat.toInt().coerceAtLeast(0)
            session.resumeFromSec > 0 && resumeLeft > 0 && resumeLeft <= 3.2 -> ceil(resumeLeft).toInt()
            else -> 0
        }
        if (number > 0) {
            val num = measurer.measure("$number", TextStyle(fontSize = 120.sp, fontWeight = FontWeight.Black, color = Palette.text))
            drawText(num, topLeft = Offset((w - num.size.width) / 2, h * 0.30f))
        }
    }

    // Judgement word: small, still text above the line. No screen flash, no sound (spec 006).
    val fb = session.feedback
    if (fb != null && (System.nanoTime() - fb.atNs) / 1e9f < 0.5f) {
        val c = when (fb.grade) { Grade.PERFECT -> Palette.perfect; Grade.GOOD -> Palette.good; Grade.MISS -> Palette.miss }
        val word = when {
            fb.reason == MissReason.WRONG_DIRECTION -> "sai chiều"
            fb.reason == MissReason.WRONG_STRING -> "sai dây"
            fb.grade == Grade.PERFECT -> "hoàn hảo"
            fb.grade == Grade.GOOD -> if (fb.errorMs > 0) "tốt (trễ)" else "tốt (sớm)"
            else -> "trượt"
        }
        val tl = measurer.measure(word, TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c))
        drawText(tl, topLeft = Offset((w - tl.size.width) / 2, lineY - noteH * 1.4f))
    }

    // Live bow bar at the very bottom.
    val spd = engine.liveSpeed
    val frac = (abs(spd) / (engine.profile.typicalPeak * 1.4f)).coerceIn(0f, 1f)
    val barY = h - 14f
    val rightward = (spd >= 0) != Hand.left
    drawLine(Palette.panel, Offset(0f, barY), Offset(w, barY), strokeWidth = 14f)
    drawLine(if (spd >= 0) Palette.pull else Palette.push, Offset(w / 2, barY),
        Offset(w / 2 + (if (rightward) 1 else -1) * frac * w / 2, barY), strokeWidth = 14f)
}
