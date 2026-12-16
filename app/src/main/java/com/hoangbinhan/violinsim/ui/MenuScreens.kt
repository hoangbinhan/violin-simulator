package com.hoangbinhan.violinsim.ui

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
import androidx.compose.runtime.DisposableEffect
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
import com.hoangbinhan.violinsim.core.MotionSource
import com.hoangbinhan.violinsim.core.BowDir
import com.hoangbinhan.violinsim.core.Difficulty
import com.hoangbinhan.violinsim.core.Song
import com.hoangbinhan.violinsim.core.Songs
import com.hoangbinhan.violinsim.data.Prefs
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
    val warnings = remember { engine.warnings() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Vĩ Violin")
            if (!engine.motion.available) {
                Body("Máy này không có cảm biến chuyển động nên không chơi được.", Palette.miss)
            } else if (engine.motion.source == MotionSource.ACCEL) {
                Body("Máy không có con quay hồi chuyển (gyro), game dùng cảm biến gia tốc nên nhận vung kém hơn.", Palette.good)
            }
            if (!engine.audioOk) Body("Không mở được âm thanh. Thử tắt app rồi mở lại.", Palette.miss)
            warnings.take(2).forEach { Body("⚠ $it", Palette.good) }
            if (!engine.calibrated) {
                Body("Cân chỉnh trước (khoảng 1 phút) để game quen tay bạn.")
                BigButton("Cân chỉnh") { go(Screen.AxisCal) }
            } else if (engine.prefs.offsetSource == Prefs.OffsetSource.NONE) {
                Body("Chưa đo độ lệch tiếng. Cứ chơi, game sẽ tự học sau mỗi bài; hoặc đo luôn cho chuẩn (30 giây).")
            }
            if (engine.calibrated && engine.motion.tiltAvailable && engine.stringModeSetting && engine.stringTilt == null) {
                Body(if (engine.stringCalNeedsRedo) "Bạn vừa cân chỉnh lại hướng vung nên cần chỉnh lại góc 4 dây."
                    else "Mới: nghiêng máy để đổi giữa 4 dây Sol, Rê, La, Mi. Chỉnh góc trước (khoảng 20 giây).", Palette.text)
                BigButton("Chỉnh góc 4 dây", color = Palette.push) { go(Screen.StringCal) }
            }
            Songs.all.forEach { song -> SongCard(engine, song, enabled = engine.calibrated) { go(Screen.Game(song.id)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Cân chỉnh lại", Modifier.weight(1f)) { go(Screen.AxisCal) }
                QuietButton("Đo độ lệch", Modifier.weight(1f)) { go(Screen.OffsetCal) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Kéo tự do", Modifier.weight(1f)) { go(Screen.Free) }
                QuietButton("Cài đặt", Modifier.weight(1f)) { go(Screen.Settings) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Chỉnh góc 4 dây", Modifier.weight(1f)) { go(Screen.StringCal) }
                QuietButton("Thông số", Modifier.weight(1f)) { go(Screen.Info) }
            }
        }
    }
}

/** One song in the list: title, difficulty, what it asks of the bow, best result. */
@Composable
fun SongCard(engine: BowEngine, song: Song, enabled: Boolean, onPlay: () -> Unit) {
    val best = engine.prefs.bestScore(song.id)
    val stars = engine.prefs.bestStars(song.id)
    val color = when (song.difficulty) {
        Difficulty.PRACTICE -> Palette.perfect
        Difficulty.EASY -> Palette.push
        Difficulty.MEDIUM -> Palette.good
        Difficulty.HARD -> Palette.miss
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.panel)
            .clickable(enabled = enabled, onClick = onPlay).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(song.title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = if (enabled) Palette.text else Palette.dim,
                modifier = Modifier.weight(1f))
            Text(song.difficulty.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        }
        val moves = buildList {
            add("kéo/đẩy")
            if (song.hasStrong) add("mạnh")
            if (song.hasSoft) add("nhẹ")
            if (song.fastestStrokeSec < 0.4) add("nhanh")
        }.joinToString(" · ")
        Text("${song.composer} · ${song.bpm.toInt()} nhịp/phút · $moves", fontSize = 14.sp, color = Palette.dim)
        if (engine.stringsActive) {
            Text("Dây: " + song.strings.joinToString(", ") { it.viName }, fontSize = 14.sp,
                color = if (song.strings.size > 2) Palette.good else Palette.dim)
        }
        if (song.blurb.isNotEmpty()) Text(song.blurb, fontSize = 14.sp, color = Palette.dim)
        if (best > 0 || stars > 0) {
            Text("Kỷ lục: $best điểm " + "★".repeat(stars) + "☆".repeat(3 - stars), fontSize = 15.sp, color = Palette.good)
        }
    }
}

@Composable
fun SettingsScreen(engine: BowEngine, go: (Screen) -> Unit) {
    var cue by remember { mutableStateOf(engine.prefs.cueTicks) }
    var canLeave by remember { mutableStateOf(engine.prefs.audienceCanLeave) }
    var left by remember { mutableStateOf(engine.prefs.leftHanded) }
    var strings by remember { mutableStateOf(engine.stringModeSetting) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Cài đặt")
            SettingRow("Khán giả có thể bỏ về giữa bài", "Tắt thì bài luôn chạy đến hết, dù chơi trượt nhiều.", canLeave) {
                canLeave = it; engine.prefs.audienceCanLeave = it
            }
            SettingRow("Tiếng tích gợi ý nhịp", "Mỗi nốt có một tiếng tích nhỏ: cao là kéo, trầm là đẩy.", cue) {
                cue = it; engine.prefs.cueTicks = it
            }
            SettingRow("Cầm máy tay trái", "Đảo mũi tên: KÉO sang trái, ĐẨY sang phải. Nên cân chỉnh lại sau khi đổi.", left) {
                left = it; engine.prefs.leftHanded = it; Hand.left = it
            }
            SettingRow("Đổi dây bằng nghiêng máy", "Nghiêng máy để chọn 1 trong 4 dây; nốt ở dây khác phải nghiêng đúng dây. " +
                "Tắt thì chơi như bản cũ, không cần nghiêng.", strings) {
                strings = it; engine.stringModeSetting = it
            }
            if (strings) QuietButton("Chỉnh góc 4 dây") { go(Screen.StringCal) }
            BigButton("Cân chỉnh lại") { go(Screen.AxisCal) }
            QuietButton("Về menu") { go(Screen.Home) }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Palette.dim, fontSize = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun FreeScreen(engine: BowEngine, go: (Screen) -> Unit) {
    var midi by remember { mutableStateOf(62) }
    val tilt = engine.stringsActive
    DisposableEffect(tilt) {
        engine.freeOpenStrings = tilt
        onDispose { engine.freeOpenStrings = false }
    }
    LaunchedEffect(midi, tilt) { if (!tilt) engine.playNote(midi, null) }
    ScreenColumn {
        Title("Kéo tự do")
        if (tilt) {
            Body("Nghiêng máy để chọn dây (làn sáng), vung để kéo. Thử giữ một dây rồi vung mạnh xem có bị nhảy dây không.")
            StringLanes(engine)
        } else {
            Body("Vung thử và để ý: tiếng phải bật lên gần như cùng lúc tay bắt đầu vung. " +
                "Nếu thấy tiếng ra sau tay rõ rệt, ghi lại số \"Vung→tiếng\" bên dưới.")
            val strings = listOf("Sol" to 55, "Rê" to 62, "La" to 69, "Mi" to 76)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                strings.forEach { (name, m) ->
                    BigButton(name, Modifier.weight(1f), color = if (m == midi) Palette.pull else Palette.panel) { midi = m }
                }
            }
        }
        BowMeter(engine)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val (l, r) = if (Hand.left) BowDir.PULL to BowDir.PUSH else BowDir.PUSH to BowDir.PULL
            Text(arrowLabel(l), color = dirColor(l), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(arrowLabel(r), color = dirColor(r), fontSize = 18.sp, fontWeight = FontWeight.Bold)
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
        append("Cảm biến nghiêng: ${engine.motion.tiltName}")
        engine.stringTilt?.let { append(", 4 dây trải ${it.spanDeg.roundToInt()}°") }
        append("\n")
        append("Ước tính vung→tiếng: ${fmtMs(r.motionToSoundMs)}\n")
        append("Lệch đã chỉnh: ${r.offsetMs.roundToInt()} ms (${engine.prefs.offsetSource.label})\n")
        append("Đồng hồ bài: ${if (r.usesTimestamps) "timestamp của loa" else "ước tính (máy không báo timestamp)"}\n")
        append("Phát ra: ${r.output.label}")
        if (s != null) append(", vấp tiếng ${s.xRuns} lần")
        append("\n")
    }
}

@Composable
fun InfoScreen(engine: BowEngine, go: (Screen) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(measurementText(engine)) }
    var warnings by remember { mutableStateOf(engine.warnings()) }
    LaunchedEffect(Unit) { while (true) { delay(500); text = measurementText(engine); warnings = engine.warnings() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Title("Thông số")
            Body(text, Palette.text)
            if (warnings.isEmpty()) Body("Máy này chạy âm thanh ổn, không có gì cần lưu ý.", Palette.perfect)
            warnings.forEach { Body("⚠ $it", Palette.good) }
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
