package com.quizmaster.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun QuizLevelsScreen(s: Services, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("الأسئلة العامة", onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(QUIZ_LEVELS) { i ->
                val level = i + 1
                val ready = s.bank.isReady(level)
                val unlocked = s.progress.isQuizUnlocked(level)
                val best = s.progress.quizBest(level)
                val color = when {
                    !ready -> Color(0xFFBDBDBD)
                    !unlocked -> Color(0xFF9E9E9E)
                    best >= PASS_SCORE -> Color(0xFF43A047)
                    else -> Color(0xFF5E35B1)
                }
                val note = when {
                    !ready -> "قريباً"
                    !unlocked -> "🔒"
                    best >= 0 -> "$best/$QUESTIONS_PER_LEVEL"
                    else -> ""
                }
                Column(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(color)
                        .clickable(enabled = ready && unlocked) { onPlay(level) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("$level", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (note.isNotEmpty()) {
                        Text(note, color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun QuizScreen(s: Services, level: Int, onExit: () -> Unit, onNext: (Int) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    key(level, attempt) {
        QuizRound(s, level, onRetry = { attempt++ }, onExit = onExit, onNext = onNext)
    }
}

private enum class Phase { Reading, Answering, Reveal, Done }

@Composable
private fun QuizRound(
    s: Services,
    level: Int,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    onNext: (Int) -> Unit,
) {
    val questions = remember(level) { s.bank.level(level).take(QUESTIONS_PER_LEVEL) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(Phase.Reading) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var msLeft by remember { mutableIntStateOf(ANSWER_MS) }

    DisposableEffect(Unit) {
        onDispose { s.reader.cancel() }
    }

    fun answer(choice: Int?) {
        if (phase != Phase.Answering) return
        s.reader.cancel()
        picked = choice
        if (choice == questions[index].answer) {
            score++
            s.sounds.bravo()
        } else {
            s.sounds.ooh()
        }
        phase = Phase.Reveal
    }

    LaunchedEffect(index, phase) {
        when (phase) {
            Phase.Reading -> s.reader.speak(questions[index].text) {
                if (phase == Phase.Reading) phase = Phase.Answering
            }
            Phase.Answering -> {
                while (msLeft > 0) {
                    delay(100)
                    msLeft -= 100
                }
                answer(null)
            }
            Phase.Reveal -> {
                delay(1600)
                if (index + 1 < questions.size) {
                    picked = null
                    msLeft = ANSWER_MS
                    index++
                    phase = Phase.Reading
                } else {
                    s.progress.saveQuiz(level, score)
                    phase = Phase.Done
                }
            }
            Phase.Done -> Unit
        }
    }

    if (phase == Phase.Done) {
        ResultView(
            score = score,
            total = questions.size,
            hasNext = level < QUIZ_LEVELS && s.bank.isReady(level + 1),
            onRetry = onRetry,
            onNext = { onNext(level + 1) },
            onExit = onExit,
        )
    } else {
        val question = questions[index]
        val status = when {
            !s.reader.available -> "الصوت العربي غير متوفر على جهازك، ثبّت Google Text-to-Speech"
            phase == Phase.Reading -> "🔊 استمع إلى السؤال..."
            else -> ""
        }
        QuestionView(
            header = "المرحلة $level  •  السؤال ${index + 1}/${questions.size}  •  ✅ $score",
            status = status,
            bigEmoji = null,
            text = question.text,
            options = question.options,
            picked = picked,
            correct = if (phase == Phase.Reveal) question.answer else null,
            timeLeftMs = msLeft,
            enabled = phase == Phase.Answering,
            onPick = { answer(it) },
        )
    }
}

@Composable
private fun ResultView(
    score: Int,
    total: Int,
    hasNext: Boolean,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onExit: () -> Unit,
) {
    val passed = score >= PASS_SCORE
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (passed) "🎉 أحسنت!" else "😅 حاول مرة أخرى",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
        )
        Text("نتيجتك: $score / $total", fontSize = 26.sp)
        if (!passed) {
            Text(
                "تحتاج $PASS_SCORE إجابات صحيحة لفتح المرحلة التالية",
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (passed && hasNext) {
            MenuButton("المرحلة التالية", Color(0xFF43A047), onNext)
        }
        MenuButton("إعادة المرحلة", Color(0xFF5E35B1), onRetry)
        MenuButton("قائمة المراحل", Color(0xFF8E24AA), onExit)
    }
}
