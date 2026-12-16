package com.hoangbinhan.violinsim.ui

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hoangbinhan.violinsim.core.Judge
import com.hoangbinhan.violinsim.core.Mistake
import com.hoangbinhan.violinsim.game.BowEngine
import com.hoangbinhan.violinsim.game.GameSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** One line per common mistake: what happened and what to do about it. */
fun mistakeTip(m: Mistake, count: Int, j: Judge): String = when (m) {
    Mistake.WRONG_DIRECTION -> "Sai chiều $count lần: nhìn màu và mũi tên ở đáy màn hình, cam là kéo, xanh là đẩy."
    Mistake.WRONG_STRING -> "Sai dây $count lần: nghiêng máy sang đúng làn của nốt trước khi vung; làn đang sáng là dây bạn đang chọn."
    Mistake.LATE -> "Vung trễ $count lần" + (j.meanErrorMs?.takeIf { it > 0 }?.let { " (TB ${it.roundToInt()} ms)" } ?: "") +
        ": bắt đầu vung ngay khi nốt chạm vạch trắng."
    Mistake.EARLY -> "Vung sớm $count lần: chờ nốt chạm vạch trắng rồi mới vung."
    Mistake.MISSED -> "Bỏ lỡ $count nốt: vung đều tay theo nhịp, kể cả khi lỡ một nốt."
    Mistake.WEAK_STRONG -> "Nốt MẠNH vung nhẹ $count lần: nốt có viền trắng thì vung nhanh và rộng hơn."
    Mistake.NOT_SOFT -> "Nốt nhẹ vung mạnh $count lần: nốt viền đứt thì chỉ cần vung chậm, ngắn."
    Mistake.TOO_HARD -> "Vung quá tay $count lần làm đàn kêu két: không cần dùng sức, xoay từ khuỷu tay là đủ."
    Mistake.STRAY -> "Vung thừa $count lần: chỉ vung khi có nốt tới vạch."
}

@Composable
fun ResultScreen(engine: BowEngine, session: GameSession, go: (Screen) -> Unit) {
    val j = session.judge
    val song = session.song
    val context = LocalContext.current
    // Saved once when the screen opens.
    val newBest = remember(session) {
        val best = engine.prefs.saveResult(song.id, j.score, j.stars)
        engine.prefs.addLog(summaryLine(session, engine))
        best
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenColumn {
            Text(song.title, fontSize = 20.sp, color = Palette.dim)
            Text("★".repeat(j.stars) + "☆".repeat(3 - j.stars), fontSize = 56.sp, color = if (j.failed) Palette.miss else Palette.good)
            Text("${j.score} điểm${if (newBest && j.score > 0) " · kỷ lục mới!" else ""}", fontSize = 34.sp,
                fontWeight = FontWeight.Black, color = Palette.text)
            Text(
                when {
                    j.failed -> "🚶 Khán giả bỏ về sau ${j.judgedCount}/${song.notes.size} nốt."
                    j.stars == 3 -> "🌹 Khán giả đứng dậy vỗ tay!"
                    j.stars == 2 -> "👏 Khán giả vỗ tay rào rào."
                    j.stars == 1 -> "🙂 Khán giả vỗ tay lịch sự."
                    else -> "😬 Khán giả nhìn nhau ái ngại…"
                },
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.text,
            )
            Body(
                "Chính xác ${(j.accuracy * 100).roundToInt()}% · Hoàn hảo ${j.perfect} · Tốt ${j.good} · Trượt ${j.miss}\n" +
                    "Chuỗi dài nhất ${j.maxCombo}",
                Palette.text,
            )
            val top = j.topMistakes()
            if (top.isNotEmpty()) {
                Text("Lỗi hay mắc", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.text)
                top.forEach { (m, n) -> Body("• " + mistakeTip(m, n, j)) }
            } else if (!j.failed && j.judgedCount > 0) {
                Body("Không có lỗi nào lặp lại. Tay nghề lên rồi đấy!")
            }
            session.learnedOffset?.let { (old, new) ->
                Body("Game thấy bạn hay vung ${if (new > old) "trễ" else "sớm"} đều tay, nên đã tự bù độ lệch " +
                    "từ ${old.roundToInt()} ms thành ${new.roundToInt()} ms cho bài sau.")
            } ?: j.meanErrorMs?.let { m ->
                if (abs(m) < 25) Body("Nhịp rất chuẩn (lệch trung bình ${m.roundToInt()} ms).")
            }
            BigButton("Chơi lại", color = Palette.push) { go(Screen.Game(song.id)) }
            QuietButton("Chọn bài khác") { go(Screen.Home) }
            QuietButton("Khoe điểm") {
                val stars = "★".repeat(j.stars) + "☆".repeat(3 - j.stars)
                val text = if (j.failed) {
                    "Tôi vừa kéo \"${song.title}\" bằng điện thoại và khán giả bỏ về hết 🚶💨 (${j.score} điểm). Chơi Vĩ Violin thử xem bạn có giữ chân được họ không!"
                } else {
                    "Tôi vừa kéo \"${song.title}\" bằng điện thoại: ${j.score} điểm $stars, chuỗi ${j.maxCombo} nốt. Vĩ Violin, thử phá kỷ lục của tôi đi!"
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Khoe điểm"))
            }
        }
    }
}

private fun summaryLine(session: GameSession, engine: BowEngine): String {
    val j = session.judge
    val time = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
    return "$time ${session.song.title}: ${j.score} điểm, ${j.stars} sao${if (j.failed) " (khán giả bỏ về)" else ""}, " +
        "hoàn hảo ${j.perfect} / tốt ${j.good} / trượt ${j.miss}, lệch TB ${j.meanErrorMs?.roundToInt() ?: "?"} ms, " +
        "độ lệch ${engine.profile.offsetMs.roundToInt()} ms, vung→tiếng ≈ ${fmtMs(engine.readout().motionToSoundMs)}"
}
