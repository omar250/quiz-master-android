package com.quizmaster.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class PicItem(val emoji: String, val name: String)

private const val PICTURE_LIST = """
🐶 كلب
🐱 قطة
🐭 فأر
🐰 أرنب
🦊 ثعلب
🐻 دب
🐼 باندا
🐯 نمر
🦁 أسد
🐮 بقرة
🐷 خنزير
🐸 ضفدع
🐵 قرد
🐔 دجاجة
🐧 بطريق
🐦 عصفور
🦆 بطة
🦉 بومة
🦇 خفاش
🐺 ذئب
🐴 حصان
🐝 نحلة
🦋 فراشة
🐌 حلزون
🐢 سلحفاة
🐍 أفعى
🐙 أخطبوط
🐠 سمكة
🐬 دولفين
🐳 حوت
🦈 قرش
🐘 فيل
🦒 زرافة
🦓 حمار وحشي
🐪 جمل
🐑 خروف
🦀 سلطعون
🦅 نسر
🦜 ببغاء
🦂 عقرب
🚗 سيارة
✈️ طائرة
🚲 دراجة
🚌 حافلة
🚂 قطار
⛵ مركب
🚀 صاروخ
🏠 بيت
📱 هاتف
💻 حاسوب
📷 كاميرا
⏰ منبه
🔑 مفتاح
📚 كتب
⚽ كرة قدم
🎸 غيتار
🎹 بيانو
🍎 تفاح
🍌 موز
🍇 عنب
🍉 بطيخ
🍕 بيتزا
🌳 شجرة
🌹 وردة
☂️ مظلة
👓 نظارة
🎩 قبعة
👟 حذاء
💡 مصباح
🔔 جرس
"""

val PICTURES: List<PicItem> = PICTURE_LIST.lines()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .map { PicItem(it.substringBefore(' '), it.substringAfter(' ')) }
    .distinctBy { it.name }

private class PictureQuestion(val item: PicItem, val options: List<String>, val answer: Int)

private fun newRound(): List<PictureQuestion> =
    PICTURES.shuffled().take(DUEL_QUESTIONS).map { item ->
        val wrong = PICTURES.filter { it.name != item.name }.shuffled().take(2).map { it.name }
        val options = (wrong + item.name).shuffled()
        PictureQuestion(item, options, options.indexOf(item.name))
    }

@Composable
fun PicturesScreen(s: Services, onExit: () -> Unit) {
    var round by remember { mutableStateOf(newRound()) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(picked) {
        if (picked != null) {
            delay(1300)
            if (index + 1 < round.size) {
                picked = null
                index++
            } else {
                s.progress.savePictures(score)
                done = true
            }
        }
    }

    if (done) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🖼️ انتهت الجولة", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("نتيجتك: $score / ${round.size}", fontSize = 26.sp)
            Text("أفضل نتيجة: ${s.progress.picturesBest()}", fontSize = 18.sp, color = Color.DarkGray)
            MenuButton("جولة جديدة", Color(0xFF43A047)) {
                round = newRound()
                index = 0
                score = 0
                picked = null
                done = false
            }
            MenuButton("القائمة الرئيسية", Color(0xFF8E24AA), onExit)
        }
    } else {
        val question = round[index]
        QuestionView(
            header = "السؤال ${index + 1}/${round.size}  •  ✅ $score",
            status = "",
            bigEmoji = question.item.emoji,
            text = "ما اسم هذه الصورة؟",
            options = question.options,
            picked = picked,
            correct = if (picked != null) question.answer else null,
            timeLeftMs = null,
            enabled = picked == null,
            onPick = { choice ->
                picked = choice
                if (choice == question.answer) {
                    score++
                    s.sounds.bravo()
                } else {
                    s.sounds.ooh()
                }
            },
        )
    }
}
