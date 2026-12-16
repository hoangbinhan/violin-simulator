package com.hoangbinhan.violinsim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.core.AxisCalibrator
import com.hoangbinhan.violinsim.core.BowDir
import com.hoangbinhan.violinsim.core.OffsetCalibrator
import com.hoangbinhan.violinsim.data.Prefs
import com.hoangbinhan.violinsim.game.OffsetSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.runtime.withFrameNanos
import kotlin.math.floor
import kotlin.math.roundToInt

fun dirColor(d: BowDir): Color = if (d == BowDir.PULL) Palette.pull else Palette.push

/** Huge prompt: colored arrow plus the word. Readable while the phone moves. */
@Composable
fun DirectionPrompt(dir: BowDir, modifier: Modifier = Modifier, sub: String? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(160.dp)) { drawBigArrow(dir, dirColor(dir), size.width * 0.8f, size.height * 0.8f, center) }
        Text(arrowLabel(dir), fontSize = 56.sp, fontWeight = FontWeight.Black, color = dirColor(dir))
        if (sub != null) Text(sub, fontSize = 20.sp, color = Palette.dim)
    }
}

@Composable
fun AxisCalScreen(engine: com.hoangbinhan.violinsim.game.BowEngine, go: (Screen) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val cal = remember(attempt) { AxisCalibrator(engine.motion.source) }
    var count by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<AxisCalibrator.Result?>(null) }
    var failed by remember { mutableStateOf(false) }

    DisposableEffect(cal) {
        engine.beginAxisCalibration(cal) { }
        onDispose { engine.endAxisCalibration() }
    }
    LaunchedEffect(cal) {
        count = 0; result = null; failed = false
        while (isActive) {
            count = cal.strokeCount
            if (cal.isComplete) {
                engine.endAxisCalibration()
                val r = cal.result()
                if (r != null && r.ok) {
                    engine.setProfile(r.profile.copy(offsetMs = engine.profile.offsetMs))
                    result = r
                } else {
                    result = r
                    failed = true
                }
                break
            }
            delay(30)
        }
    }

    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            Text("Cân chỉnh 1/2: hướng và lực tay", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.text)
            val r = result
            if (failed) {
                Text("Chưa ổn", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Palette.miss)
                Body(
                    when {
                        r == null -> "Không đọc được chuyển động. Vung rộng hơn một chút."
                        r.consistency < 0.75f -> "Chiều vung chưa khớp chữ trên màn hình. Nhớ: KÉO sang phải, ĐẨY sang trái."
                        else -> "Vung lệch nhiều hướng. Giữ máy dọc và vung ngang thẳng một đường."
                    },
                    Palette.text,
                )
                BigButton("Thử lại") { attempt++ }
            } else if (r == null) {
                Body("Vung theo chữ trên màn hình, nhịp tự do, lực bình thường như lúc chơi. Xoay từ khuỷu tay.")
                val next = cal.nextExpected ?: BowDir.PULL
                DirectionPrompt(next, Modifier.fillMaxWidth(), sub = "${minOf(count + 1, cal.expected.size)} / ${cal.expected.size}")
            } else {
                Text("Xong!", fontSize = 48.sp, fontWeight = FontWeight.Black, color = Palette.perfect)
                Body("Vung đều ${(r.consistency * 100).roundToInt()}%, thẳng hướng ${(r.axisShare * 100).roundToInt()}%. " +
                    "Lực vung quen tay: ${"%.1f".format(r.profile.typicalPeak)}.", Palette.text)
                BigButton("Tiếp: chỉnh độ lệch tiếng") { go(Screen.OffsetCal) }
                QuietButton("Làm lại") { attempt++ }
            }
            BowMeter(engine)
            LatencyHud(engine)
            QuietButton("Về menu") { go(Screen.Home) }
        }
    }
}

@Composable
fun OffsetCalScreen(engine: com.hoangbinhan.violinsim.game.BowEngine, go: (Screen) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<OffsetCalibrator.Result?>(null) }
    val session = remember(attempt) { OffsetSession(engine) }
    var songTime by remember { mutableDoubleStateOf(Double.NaN) }

    DisposableEffect(session) { onDispose { session.stop() } }
    LaunchedEffect(session, running) {
        if (!running) return@LaunchedEffect
        val gen = engine.generation
        session.start()
        while (isActive) {
            withFrameNanos { }
            songTime = session.now()
            if (engine.generation != gen) { session.stop(); running = false; break }
            if (session.isOver) {
                session.stop()
                val r = session.result()
                result = r
                if (r.ok) engine.setOffset(r.offsetMs, Prefs.OffsetSource.MEASURED)
                running = false
                break
            }
        }
    }

    ScreenColumn {
        Text("Cân chỉnh 2/2: độ lệch tiếng", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.text)
        val r = result
        when {
            running -> {
                val spb = session.song.secPerBeat
                val beatF = if (songTime.isNaN()) -1.0 else songTime / spb
                val countIn = session.song.countInBeats
                val beatIdx = floor(beatF + 0.5).toInt()  // nearest beat
                val phase = beatF - floor(beatF)
                val pulse = (1.0 - phase).coerceIn(0.0, 1.0).toFloat()
                if (beatIdx < countIn) {
                    Text(if (beatIdx < 0) "…" else "${countIn - beatIdx}", fontSize = 96.sp, fontWeight = FontWeight.Black,
                        color = Palette.text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Body("Nghe tiếng đếm. Vung đúng lúc nghe tiếng tích.")
                } else {
                    val noteIdx = (beatIdx - countIn).coerceIn(0, session.song.notes.size - 1)
                    val dir = session.song.notes[noteIdx].dir
                    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                        drawCircle(dirColor(dir).copy(alpha = 0.25f + 0.6f * pulse), radius = size.minDimension * (0.3f + 0.15f * pulse), center = Offset(size.width / 2, size.height / 2))
                    }
                    DirectionPrompt(dir, Modifier.fillMaxWidth(), sub = "${noteIdx + 1} / ${session.song.notes.size}")
                    // Live proof that strokes are counted: a flash per stroke and the running total.
                    val sinceStroke = (System.nanoTime() - session.lastOnsetNs) / 1e9
                    Text(
                        "Đã nhận ${session.strokeCount} cú vung",
                        fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        color = if (session.lastOnsetNs != 0L && sinceStroke < 0.25) Palette.perfect else Palette.dim,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
            r == null -> {
                Body("Sẽ có 4 tiếng đếm rồi 16 tiếng tích. Mỗi tiếng tích vung một lần, kéo rồi đẩy xen kẽ. " +
                    "Cố vung đúng lúc nghe tiếng. Game sẽ đo bạn hay lệch bao nhiêu và tự bù.")
                BigButton("Bắt đầu") { result = null; running = true }
            }
            r.ok -> {
                Text("Lệch ${if (r.offsetMs >= 0) "+" else ""}${r.offsetMs.roundToInt()} ms", fontSize = 44.sp,
                    fontWeight = FontWeight.Black, color = Palette.perfect)
                Body(
                    (if (r.offsetMs >= 0) "Cú vung của bạn được nhận trễ hơn tiếng tích" else "Bạn vung sớm hơn tiếng tích") +
                        " khoảng ${kotlin.math.abs(r.offsetMs).roundToInt()} ms; game đã tự bù. " +
                        "Độ đều ±${r.spreadMs.roundToInt()} ms, khớp ${r.matched}/16 tiếng.",
                    Palette.text,
                )
                BigButton("Chọn bài để chơi", color = Palette.push) { go(Screen.Home) }
                QuietButton("Đo lại") { result = null; attempt++ }
            }
            else -> {
                Text("Chưa đủ dữ liệu", fontSize = 36.sp, fontWeight = FontWeight.Black, color = Palette.miss)
                Body("Chỉ khớp ${r.matched}/16 tiếng tích. Vung một lần mỗi tiếng tích nhé. " +
                    "Nếu bỏ qua, game sẽ tự học độ lệch sau mỗi bài.", Palette.text)
                BigButton("Đo lại") { result = null; attempt++ }
                QuietButton("Bỏ qua, để game tự học") { go(Screen.Home) }
            }
        }
        BowMeter(engine)
        LatencyHud(engine)
        QuietButton("Về menu") { go(Screen.Home) }
    }
}
