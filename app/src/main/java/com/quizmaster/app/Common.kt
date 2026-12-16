package com.quizmaster.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MenuButton(label: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
    ) {
        Text(label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ScreenTitle(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack) { Text("رجوع", fontSize = 16.sp) }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A148C))
    }
}

@Composable
fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
    }
}

@Composable
fun QuestionView(
    header: String,
    status: String,
    bigEmoji: String?,
    text: String,
    options: List<String>,
    picked: Int?,
    correct: Int?,
    timeLeftMs: Int?,
    enabled: Boolean,
    onPick: (Int) -> Unit,
    image: ImageBitmap? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(header, fontSize = 15.sp, color = Color.DarkGray)
        if (status.isNotEmpty()) {
            Text(status, fontSize = 14.sp, color = Color(0xFF6A1B9A))
        }
        if (timeLeftMs != null) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (timeLeftMs / ANSWER_MS.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                color = if (timeLeftMs <= 3000) Color(0xFFE53935) else Color(0xFF43A047),
                trackColor = Color(0xFFD1C4E9),
            )
            Text("${(timeLeftMs + 999) / 1000}", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .height(200.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                } else if (bigEmoji != null) {
                    Text(bigEmoji, fontSize = 110.sp)
                }
                Text(text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
        options.forEachIndexed { index, label ->
            val background = when {
                correct != null && index == correct -> Color(0xFF43A047)
                correct != null && index == picked -> Color(0xFFE53935)
                else -> Color(0xFF7E57C2)
            }
            Button(
                onClick = { onPick(index) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = background,
                    disabledContainerColor = background,
                    disabledContentColor = Color.White,
                ),
            ) {
                Text(label, fontSize = 20.sp)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
