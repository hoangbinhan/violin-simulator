package com.hoangbinhan.violinsim.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.game.BowEngine
import com.hoangbinhan.violinsim.game.GameSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceRow(question: String, options: List<String>, picked: String?, onPick: (String) -> Unit) {
    Text(question, color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = picked == o, onClick = { onPick(o) }, label = { Text(o) }) }
    }
}

@Composable
fun ResultScreen(engine: BowEngine, session: GameSession, go: (Screen) -> Unit) {
    val j = session.judge
    val context = LocalContext.current
    var readable by remember { mutableStateOf<String?>(null) }
    var sync by remember { mutableStateOf<String?>(null) }
    var newBest by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (j.score > engine.prefs.bestScore) { engine.prefs.bestScore = j.score; newBest = true }
    }

    fun summary(): String {
        val mean = j.meanErrorMs
        val time = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
        return "$time ${session.song.title}: ${j.score} điểm, ${j.stars} sao, hoàn hảo ${j.perfect} / tốt ${j.good} / trượt ${j.miss} " +
            "(sai chiều ${j.wrongDirection}), lệch TB ${mean?.roundToInt() ?: "?"} ms, " +
            "đọc màn hình: ${readable ?: "?"}, tiếng khớp tay: ${sync ?: "?"}, " +
            "vung→tiếng ≈ ${fmtMs(engine.readout().motionToSoundMs)}"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Text("★".repeat(j.stars) + "☆".repeat(3 - j.stars), fontSize = 56.sp, color = Palette.good)
            Text("${j.score} điểm${if (newBest) " · kỷ lục mới!" else ""}", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Palette.text)
            Body(
                "Hoàn hảo ${j.perfect} · Tốt ${j.good} · Trượt ${j.miss}\n" +
                    "Sai chiều ${j.wrongDirection} · Chuỗi dài nhất ${j.maxCombo} · Vung thừa ${j.strays}",
                Palette.text,
            )
            j.meanErrorMs?.let { m ->
                Body(
                    when {
                        abs(m) < 25 -> "Nhịp rất chuẩn (lệch trung bình ${m.roundToInt()} ms)."
                        m > 0 -> "Bạn hay vung trễ khoảng ${m.roundToInt()} ms."
                        else -> "Bạn hay vung sớm khoảng ${(-m).roundToInt()} ms."
                    },
                )
            }
            Body(
                when {
                    j.audienceLeft -> "Khán giả từng bỏ về giữa bài (bản thử chưa xử thua, vẫn cho chơi hết)."
                    j.stars == 3 -> "Khán giả đứng dậy vỗ tay!"
                    j.stars >= 1 -> "Khán giả vỗ tay lịch sự."
                    else -> "Khán giả nhìn nhau ái ngại…"
                },
            )
            ChoiceRow("Lúc vung, bạn đọc kịp ký hiệu không?", listOf("Kịp", "Khó", "Không đọc được"), readable) { readable = it }
            ChoiceRow("Tiếng đàn có khớp tay không?", listOf("Khớp", "Hơi trễ", "Trễ rõ"), sync) { sync = it }
            BigButton("Chơi lại", color = Palette.push) { engine.prefs.addLog(summary()); go(Screen.Game) }
            QuietButton("Gửi kết quả & số đo") {
                engine.prefs.addLog(summary())
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, summary() + "\n\n" + measurementText(engine))
                context.startActivity(Intent.createChooser(send, "Gửi kết quả"))
            }
            QuietButton("Về menu") { engine.prefs.addLog(summary()); go(Screen.Home) }
        }
    }
}
