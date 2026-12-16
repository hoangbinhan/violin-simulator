package com.hoangbinhan.violinsim.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.hoangbinhan.violinsim.game.BowEngine
import com.hoangbinhan.violinsim.game.GameSession

sealed class Screen {
    object Strap : Screen()
    object Home : Screen()
    object AxisCal : Screen()
    object OffsetCal : Screen()
    data class Game(val songId: String) : Screen()
    data class Result(val session: GameSession) : Screen()
    object Free : Screen()
    object Info : Screen()
    object Settings : Screen()
    object StringCal : Screen()
}

class MainActivity : ComponentActivity() {
    private lateinit var engine: BowEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = BowEngine(applicationContext)
        Hand.left = engine.prefs.leftHanded
        setContent {
            ViolinTheme {
                var screen by remember {
                    mutableStateOf<Screen>(if (engine.prefs.strapWarningSeen) Screen.Home else Screen.Strap)
                }
                val go: (Screen) -> Unit = { screen = it }
                BackHandler(enabled = screen != Screen.Home && screen != Screen.Strap) { screen = Screen.Home }
                Box(Modifier.fillMaxSize().background(Palette.bg).systemBarsPadding()) {
                    when (val s = screen) {
                        Screen.Strap -> StrapScreen { engine.prefs.strapWarningSeen = true; go(Screen.Home) }
                        Screen.Home -> HomeScreen(engine, go)
                        Screen.AxisCal -> AxisCalScreen(engine, go)
                        Screen.OffsetCal -> OffsetCalScreen(engine, go)
                        is Screen.Game -> GameScreen(engine, s.songId, go)
                        is Screen.Result -> ResultScreen(engine, s.session, go)
                        Screen.Free -> FreeScreen(engine, go)
                        Screen.Info -> InfoScreen(engine, go)
                        Screen.Settings -> SettingsScreen(engine, go)
                        Screen.StringCal -> StringCalScreen(engine, go)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        engine.resume()
    }

    override fun onPause() {
        engine.pause()
        super.onPause()
    }
}
