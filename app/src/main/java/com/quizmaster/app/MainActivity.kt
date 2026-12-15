package com.quizmaster.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class Services(context: Context) {
    val bank = QuestionBank(context)
    val progress = Progress(context)
    val sounds = Sounds()
    val reader = Reader(context)

    fun release() = reader.shutdown()
}

sealed interface Screen {
    data object Home : Screen
    data object QuizLevels : Screen
    data class Quiz(val level: Int) : Screen
    data object ColoringLevels : Screen
    data class Coloring(val level: Int) : Screen
    data object Pictures : Screen
    data object Multi : Screen
}

class MainActivity : ComponentActivity() {
    private lateinit var services: Services

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        services = Services(applicationContext)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF5E35B1))) {
                    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF3E5F5)) {
                        AppRoot(services)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        services.release()
    }
}

@Composable
fun AppRoot(s: Services) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }

    BackHandler(enabled = screen != Screen.Home) {
        screen = when (screen) {
            is Screen.Quiz -> Screen.QuizLevels
            is Screen.Coloring -> Screen.ColoringLevels
            else -> Screen.Home
        }
    }

    when (val current = screen) {
        Screen.Home -> HomeScreen { screen = it }
        Screen.QuizLevels -> QuizLevelsScreen(
            s,
            onBack = { screen = Screen.Home },
            onPlay = { screen = Screen.Quiz(it) },
        )
        is Screen.Quiz -> QuizScreen(
            s,
            current.level,
            onExit = { screen = Screen.QuizLevels },
            onNext = { screen = Screen.Quiz(it) },
        )
        Screen.ColoringLevels -> ColoringLevelsScreen(
            s,
            onBack = { screen = Screen.Home },
            onPlay = { screen = Screen.Coloring(it) },
        )
        is Screen.Coloring -> ColoringScreen(s, current.level) { screen = Screen.ColoringLevels }
        Screen.Pictures -> PicturesScreen(s) { screen = Screen.Home }
        Screen.Multi -> MultiScreen(s) { screen = Screen.Home }
    }
}

@Composable
private fun HomeScreen(go: (Screen) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🏆 تحدي المعرفة", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A148C))
        Spacer(Modifier.height(32.dp))
        MenuButton("🧠  أسئلة عامة", Color(0xFF5E35B1)) { go(Screen.QuizLevels) }
        Spacer(Modifier.height(14.dp))
        MenuButton("🎨  لوّن الرسم", Color(0xFF00897B)) { go(Screen.ColoringLevels) }
        Spacer(Modifier.height(14.dp))
        MenuButton("🖼️  خمّن الصورة", Color(0xFFF57C00)) { go(Screen.Pictures) }
        Spacer(Modifier.height(14.dp))
        MenuButton("📶  تحدي البلوتوث", Color(0xFF1E88E5)) { go(Screen.Multi) }
    }
}
