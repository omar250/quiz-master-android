package com.quizmaster.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

private val PALETTE = listOf(
    0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1,
    0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF6D4C41, 0xFF212121,
).map { Color(it) }

private fun drawingFor(level: Int): Drawing = DRAWINGS[(level - 1) % DRAWINGS.size]

@Composable
fun ColoringLevelsScreen(s: Services, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("لوّن الرسم", onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(COLORING_LEVELS) { i ->
                val level = i + 1
                val done = s.progress.coloringDone(level)
                Column(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (done) Color(0xFF43A047) else Color(0xFF00897B))
                        .clickable { onPlay(level) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        if (done) "✓ $level" else "$level",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        drawingFor(level).name,
                        color = Color.White,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun ColoringScreen(s: Services, level: Int, onExit: () -> Unit) {
    val drawing = drawingFor(level)
    val total = drawing.pieces.size
    val needed = (total * 9 + 9) / 10
    val fills = remember(level) { mutableStateMapOf<Int, Color>() }
    var selected by remember { mutableStateOf(PALETTE[0]) }
    var finished by remember(level) { mutableStateOf(s.progress.coloringDone(level)) }

    LaunchedEffect(fills.size) {
        if (!finished && fills.size >= needed) {
            finished = true
            s.progress.setColoringDone(level)
            s.sounds.bravo()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenTitle("${drawing.name}  •  لوحة $level", onExit)
        Text(
            if (fills.size >= needed) "🎉 أحسنت! اكتملت اللوحة" else "لوّن الأجزاء: ${fills.size} من $total",
            fontSize = 16.sp,
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .pointerInput(drawing) {
                    detectTapGestures { tap ->
                        val side = min(size.width, size.height).toFloat()
                        val unit = side / 100f
                        val left = (size.width - side) / 2f
                        val top = (size.height - side) / 2f
                        val x = (tap.x - left) / unit
                        val y = (tap.y - top) / unit
                        val hit = drawing.pieces.indexOfLast { it.covers(x, y) }
                        if (hit >= 0) fills[hit] = selected
                    }
                },
        ) {
            val side = min(size.width, size.height)
            val unit = side / 100f
            val left = (size.width - side) / 2f
            val top = (size.height - side) / 2f
            drawRect(Color.White, topLeft = Offset(left, top), size = Size(side, side))
            drawRect(Color.LightGray, topLeft = Offset(left, top), size = Size(side, side), style = Stroke(width = 2f))
            drawing.pieces.forEachIndexed { index, piece ->
                val path = piece.toPath(left, top, unit)
                drawPath(path, fills[index] ?: Color.White)
                drawPath(path, Color.Black, style = Stroke(width = 3f))
            }
        }
        PALETTE.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(if (color == selected) 4.dp else 1.dp, Color.Black, CircleShape)
                            .clickable { selected = color },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = { fills.clear() }, modifier = Modifier.padding(bottom = 12.dp)) {
            Text("مسح الألوان")
        }
    }
}
