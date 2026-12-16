package com.hoangbinhan.violinsim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.core.StringTilt
import com.hoangbinhan.violinsim.core.Vec3
import com.hoangbinhan.violinsim.core.ViolinString
import com.hoangbinhan.violinsim.game.BowEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.acos
import kotlin.math.roundToInt

/** Color of each string, low to high, used for lanes and labels. */
fun stringColor(s: ViolinString): Color = when (s) {
    ViolinString.G -> Color(0xFFB98BFF)
    ViolinString.D -> Color(0xFF5BE3C4)
    ViolinString.A -> Color(0xFFFFD447)
    ViolinString.E -> Color(0xFFFF8AB8)
}

/** Screen x (0..1) of a lane centre: G on the left, E on the right. */
fun laneCenter(index: Int): Float = 0.125f + 0.25f * index

/**
 * Live view of the 4 strings: the one the tilt picks is lit, a white marker shows the exact angle.
 * Readable at arm's length.
 */
@Composable
fun StringLanes(engine: BowEngine, modifier: Modifier = Modifier) {
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (isActive) frame = withFrameNanos { it } }
    val measurer = rememberTextMeasurer(cacheSize = 16)
    Canvas(modifier.fillMaxWidth().height(170.dp)) {
        if (frame < 0L) return@Canvas
        val w = size.width
        val h = size.height
        val cur = engine.currentString
        ViolinString.entries.forEachIndexed { i, s ->
            val cx = laneCenter(i) * w
            val lit = s == cur
            val c = stringColor(s)
            drawRoundRect(c.copy(alpha = if (lit) 0.85f else 0.14f), Offset(cx - w * 0.115f, 0f), Size(w * 0.23f, h * 0.78f), CornerRadius(24f))
            val name = measurer.measure(s.viName, TextStyle(fontSize = if (lit) 30.sp else 22.sp, fontWeight = FontWeight.Black,
                color = if (lit) Color(0xFF1A1420) else c))
            drawText(name, topLeft = Offset(cx - name.size.width / 2, h * 0.39f - name.size.height / 2))
        }
        val pos = engine.tiltPosition
        if (!pos.isNaN()) {
            val x = (0.125f + 0.75f * pos.coerceIn(-0.15f, 1.15f)) * w
            drawLine(Palette.text, Offset(x, h * 0.82f), Offset(x, h), strokeWidth = 10f)
            drawCircle(Palette.text, radius = 12f, center = Offset(x, h * 0.82f))
        }
    }
}

private fun angleDeg(a: Vec3, b: Vec3): Float = Math.toDegrees(acos((a dot b).coerceIn(-1f, 1f)).toDouble()).toFloat()

@Composable
fun StringCalScreen(engine: BowEngine, go: (Screen) -> Unit) {
    // 0 = measure G, 1 = measure E, 2 = done.
    var step by remember { mutableIntStateOf(if (engine.stringTilt != null) 2 else 0) }
    var atG by remember { mutableStateOf<Vec3?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var measuring by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var trigger by remember { mutableIntStateOf(0) }

    // While here, the bow plays the open string the tilt picks, so the player can hear it.
    DisposableEffect(Unit) {
        engine.freeOpenStrings = true
        onDispose { engine.freeOpenStrings = false }
    }

    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        error = null
        // Countdown first, so tapping the button does not end up in the measurement.
        for (c in 3 downTo 1) { countdown = c; delay(700) }
        countdown = 0
        measuring = true
        var sum = Vec3.ZERO
        val samples = ArrayList<Vec3>()
        val start = System.nanoTime()
        while (System.nanoTime() - start < 700_000_000L) {
            engine.liveGravity?.let { sum += it; samples += it }
            delay(10)
        }
        measuring = false
        if (samples.size < 5) {
            error = "Không đọc được góc nghiêng của máy. Thử thoát ra rồi mở lại app."
            return@LaunchedEffect
        }
        val g = sum.normalized()
        val wobble = samples.maxOf { angleDeg(it, g) }
        if (wobble > 8f) {
            error = "Máy bị động khi đo (lắc ${wobble.roundToInt()}°). Giữ yên tay đến khi đo xong nhé."
            return@LaunchedEffect
        }
        if (step == 0) {
            atG = g
            step = 1
        } else {
            val gG = atG ?: return@LaunchedEffect
            when (val r = StringTilt.create(gG, g, engine.profile.axis)) {
                is StringTilt.Result.Ok -> { engine.setStringCalibration(gG, g); step = 2 }
                is StringTilt.Result.TooSmall -> error =
                    "Hai góc chỉ cách nhau ${r.spanDeg.roundToInt()}°. Nghiêng xa hơn (ít nhất ${StringTilt.MIN_SPAN_DEG.toInt()}°, " +
                        "vừa tay nhất khoảng 40–60°) rồi đo lại dây Mi."
                StringTilt.Result.AlongBowAxis -> error =
                    "Bạn đang nghiêng theo đúng hướng vung vĩ, nên lúc vung máy sẽ tự nhảy dây. " +
                        "Hãy đổi kiểu nghiêng: nâng hoặc hạ khuỷu tay (như vĩ thật đổi dây), rồi đo lại từ dây Sol."
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Chỉnh góc 4 dây")
            if (!engine.motion.tiltAvailable) {
                Body("Máy này không có cảm biến đo góc nghiêng nên không đổi dây được.", Palette.miss)
                QuietButton("Về menu") { go(Screen.Home) }
                return@ScreenColumn
            }
            if (!engine.calibrated) {
                Body("Cần cân chỉnh hướng vung trước, vì góc dây được đo so với hướng vung của bạn.", Palette.text)
                BigButton("Cân chỉnh hướng vung") { go(Screen.AxisCal) }
                QuietButton("Về menu") { go(Screen.Home) }
                return@ScreenColumn
            }
            when {
                countdown > 0 -> {
                    Body(if (step == 0) "Giữ yên ở góc dây Sol…" else "Giữ yên ở góc dây Mi…", Palette.text)
                    Text("$countdown", fontSize = 110.sp, fontWeight = FontWeight.Black, color = Palette.text,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
                measuring -> Text("Đang đo, giữ yên…", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Palette.good,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                step == 0 -> {
                    Body("Vĩ thật đổi dây bằng cách đổi góc. Ở đây bạn nghiêng điện thoại: mỗi góc là một dây.", Palette.text)
                    Body("Bước 1/2 · Dây Sol (trầm nhất): cầm máy như lúc kéo vĩ, rồi nâng khuỷu tay lên cao, " +
                        "nghiêng máy về một phía. Bấm Đo, đếm 3-2-1 rồi giữ yên chừng 1 giây.")
                    BigButton("Đo góc dây Sol", color = stringColor(ViolinString.G)) { trigger++ }
                }
                step == 1 -> {
                    Body("Bước 2/2 · Dây Mi (cao nhất): hạ khuỷu tay xuống thấp, nghiêng máy về phía ngược lại. " +
                        "Cách góc dây Sol khoảng 40–60° là vừa. Hai dây Rê, La nằm đều ở giữa.")
                    BigButton("Đo góc dây Mi", color = stringColor(ViolinString.E)) { trigger++ }
                    QuietButton("Đo lại dây Sol") { step = 0; atG = null; error = null }
                }
                else -> {
                    val t = engine.stringTilt
                    Text("Xong!", fontSize = 44.sp, fontWeight = FontWeight.Black, color = Palette.perfect)
                    if (t != null) Body("Từ dây Sol đến dây Mi: ${t.spanDeg.roundToInt()}°, mỗi dây khoảng ${(t.spanDeg / 3).roundToInt()}°.", Palette.text)
                    Body("Nghiêng thử: làn sáng là dây đang chọn. Vung để nghe dây buông của dây đó.")
                }
            }
            error?.let { Body("⚠ $it", Palette.miss) }
            if (step == 2 || engine.stringTilt != null) {
                StringLanes(engine)
                val pos = engine.tiltPosition
                engine.stringTilt?.let { t ->
                    if (!pos.isNaN()) Body("Góc: ${(pos * t.spanDeg).roundToInt()}° / ${t.spanDeg.roundToInt()}°")
                }
            }
            BowMeter(engine)
            if (step == 2) {
                BigButton("Kéo tự do trên 4 dây", color = Palette.push) { go(Screen.Free) }
                QuietButton("Đo lại từ đầu") { step = 0; atG = null; error = null }
            }
            QuietButton("Về menu") { go(Screen.Home) }
        }
    }
}
