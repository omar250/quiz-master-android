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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

private val PALETTE = listOf(
    0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1,
    0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A, 0xFF6D4C41, 0xFF212121,
).map { Color(it) }

private fun ringsFor(level: Int) = 2 + (level - 1) / 10

private fun sectorsFor(level: Int) = 4 + 2 * ((level - 1) % 10)

private fun regionAt(dx: Float, dy: Float, radius: Float, rings: Int, sectors: Int): Int? {
    val distance = hypot(dx, dy)
    if (distance > radius) return null
    val ring = min(rings - 1, (distance / radius * rings).toInt())
    val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
    val normalized = ((degrees % 360f) + 360f) % 360f
    val sector = min(sectors - 1, (normalized / (360f / sectors)).toInt())
    return ring * sectors + sector
}

@Composable
fun ColoringLevelsScreen(s: Services, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("لوّن الرسم", onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(COLORING_LEVELS) { i ->
                val level = i + 1
                val done = s.progress.coloringDone(level)
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (done) Color(0xFF43A047) else Color(0xFF00897B))
                        .clickable { onPlay(level) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (done) "✓ $level" else "$level",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun ColoringScreen(s: Services, level: Int, onExit: () -> Unit) {
    val rings = ringsFor(level)
    val sectors = sectorsFor(level)
    val total = rings * sectors
    val fills = remember(level) { mutableStateMapOf<Int, Color>() }
    var selected by remember { mutableStateOf(PALETTE[0]) }

    LaunchedEffect(fills.size) {
        if (fills.size == total) {
            s.progress.setColoringDone(level)
            s.sounds.bravo()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenTitle("لوحة $level", onExit)
        Text(
            if (fills.size == total) "🎉 أحسنت! اكتملت اللوحة" else "تم تلوين ${fills.size} من $total",
            fontSize = 16.sp,
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .pointerInput(rings, sectors) {
                    detectTapGestures { tap ->
                        val radius = min(size.width, size.height) / 2f
                        val id = regionAt(
                            tap.x - size.width / 2f,
                            tap.y - size.height / 2f,
                            radius,
                            rings,
                            sectors,
                        )
                        if (id != null) fills[id] = selected
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = min(size.width, size.height) / 2f
            val step = 360f / sectors
            for (ring in 0 until rings) {
                val outer = radius * (ring + 1) / rings
                val inner = radius * ring / rings
                for (sector in 0 until sectors) {
                    val start = -90f + sector * step
                    val path = Path().apply {
                        if (ring == 0) {
                            moveTo(center.x, center.y)
                            arcTo(Rect(center, outer), start, step, false)
                        } else {
                            arcTo(Rect(center, outer), start, step, true)
                            arcTo(Rect(center, inner), start + step, -step, false)
                        }
                        close()
                    }
                    drawPath(path, fills[ring * sectors + sector] ?: Color.White)
                    drawPath(path, Color.Black, style = Stroke(width = 3f))
                }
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
