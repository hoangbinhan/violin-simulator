package com.hoangbinhan.violinsim.ui

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.core.MotionSource
import com.hoangbinhan.violinsim.core.Songs
import com.hoangbinhan.violinsim.core.midiToHz
import com.hoangbinhan.violinsim.game.BowEngine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun StrapScreen(onOk: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Spacer(Modifier.height(24.dp))
            Title("Giữ chắc điện thoại!")
            Body("Game này bắt bạn vung điện thoại như kéo vĩ đàn violin.", Palette.text)
            Body("• Đeo dây cổ tay (ốp có dây) hoặc nắm thật chắc máy.\n" +
                "• Đứng chỗ trống, cách xa người, thú cưng, đồ dễ vỡ.\n" +
                "• Không cần vung mạnh: xoay nhẹ từ khuỷu tay là đủ.")
            Body("Cách cầm: cầm máy dọc như cầm cây vĩ, màn hình quay về phía mặt bạn. " +
                "Vung ngang trước ngực: KÉO là sang phải, ĐẨY là sang trái.")
            Spacer(Modifier.height(8.dp))
            BigButton("Tôi đã giữ chắc máy", onClick = onOk)
        }
    }
}

@Composable
fun HomeScreen(engine: BowEngine, go: (Screen) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Vĩ Violin · bản thử")
            if (!engine.motion.available) {
                Body("Máy này không có cảm biến chuyển động nên không chơi được.", Palette.miss)
            } else if (engine.motion.source == MotionSource.ACCEL) {
                Body("Máy không có con quay hồi chuyển (gyro), game dùng cảm biến gia tốc nên nhận vung kém hơn.", Palette.good)
            }
            if (!engine.audioOk) Body("Không mở được âm thanh. Thử tắt app rồi mở lại.", Palette.miss)
            Body(
                if (engine.calibrated) "Đã cân chỉnh. Có thể chơi ngay hoặc cân chỉnh lại."
                else "Cân chỉnh trước (khoảng 1 phút) để game quen tay bạn.",
            )
            BigButton(if (engine.calibrated) "Cân chỉnh lại" else "1. Cân chỉnh",
                color = if (engine.calibrated) Palette.panel else Palette.pull) { go(Screen.AxisCal) }
            val song = Songs.odeToJoy
            BigButton("${if (engine.calibrated) "" else "2. "}Chơi: ${song.title} (${song.composer})",
                color = Palette.push, enabled = engine.calibrated) { go(Screen.Game) }
            val best = engine.prefs.bestScore
            if (best > 0) Body("Điểm cao nhất: $best")
            QuietButton("Kéo tự do (thử độ trễ)") { go(Screen.Free) }
            QuietButton("Thông số âm thanh & gửi kết quả") { go(Screen.Info) }
            LatencyHud(engine)
        }
    }
}

@Composable
fun FreeScreen(engine: BowEngine, go: (Screen) -> Unit) {
    var midi by remember { mutableStateOf(62) }
    LaunchedEffect(midi) { NativeAudio.nativeSetPitch(midiToHz(midi)) }
    ScreenColumn {
        Title("Kéo tự do")
        Body("Vung thử và để ý: tiếng phải bật lên gần như cùng lúc tay bắt đầu vung. " +
            "Nếu thấy tiếng ra sau tay rõ rệt, ghi lại số \"Vung→tiếng\" bên dưới.")
        val strings = listOf("Sol" to 55, "Rê" to 62, "La" to 69, "Mi" to 76)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            strings.forEach { (name, m) ->
                BigButton(name, Modifier.weight(1f), color = if (m == midi) Palette.pull else Palette.panel) { midi = m }
            }
        }
        BowMeter(engine)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("← ĐẨY", color = Palette.push, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("KÉO →", color = Palette.pull, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        LatencyHud(engine)
        QuietButton("Về menu") { go(Screen.Home) }
    }
}

fun measurementText(engine: BowEngine): String {
    val r = engine.readout()
    val s = r.stream
    return buildString {
        append("Máy: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n")
        if (s != null) {
            append("Âm thanh: ${s.api}, ${s.sharing}, ${s.performance}, ${s.sampleRate} Hz, ")
            append("burst ${s.burstFrames} (${"%.1f".format(s.burstMs)} ms), buffer ${s.bufferFrames} (${"%.1f".format(s.bufferMs)} ms)\n")
        }
        append("Trễ ra loa (Oboe): ${fmtMs(r.outputLatencyMs)}\n")
        append("Cảm biến: ${engine.motion.sensorName} (${engine.motion.source}), ${r.sensorRateHz.roundToInt()} Hz, giao ${"%.1f".format(r.sensorDelayMs)} ms\n")
        append("Ước tính vung→tiếng: ${fmtMs(r.motionToSoundMs)}\n")
        append("Lệch đã chỉnh: ${r.offsetMs.roundToInt()} ms\n")
        append("Đồng hồ bài: ${if (r.usesTimestamps) "timestamp của loa" else "ước tính"}\n")
    }
}

@Composable
fun InfoScreen(engine: BowEngine, go: (Screen) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(measurementText(engine)) }
    var cue by remember { mutableStateOf(engine.prefs.cueTicks) }
    LaunchedEffect(Unit) { while (true) { delay(500); text = measurementText(engine) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Thông số")
            Body(text, Palette.text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tiếng tích gợi ý nhịp (cao = kéo, trầm = đẩy)", color = Palette.text, modifier = Modifier.weight(1f))
                Switch(checked = cue, onCheckedChange = { cue = it; engine.prefs.cueTicks = it })
            }
            val log = engine.prefs.log
            if (log.isNotBlank()) {
                Text("Các lần chơi gần đây", color = Palette.text, fontWeight = FontWeight.Bold)
                Body(log)
            }
            BigButton("Gửi số đo", color = Palette.push) {
                val body = text + (if (log.isNotBlank()) "\n$log" else "")
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body)
                context.startActivity(Intent.createChooser(send, "Gửi số đo"))
            }
            QuietButton("Về menu") { go(Screen.Home) }
        }
    }
}
