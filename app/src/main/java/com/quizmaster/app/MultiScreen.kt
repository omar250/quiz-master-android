package com.quizmaster.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private fun hasBluetoothPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun deviceLabel(device: BluetoothDevice): String =
    try {
        device.name ?: device.address
    } catch (_: SecurityException) {
        device.address
    }

@SuppressLint("MissingPermission")
@Composable
fun MultiScreen(s: Services, onExit: () -> Unit) {
    val context = LocalContext.current
    val adapter = remember { context.getSystemService(BluetoothManager::class.java)?.adapter }
    var permitted by remember { mutableStateOf(hasBluetoothPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
    }
    var name by remember { mutableStateOf(s.progress.playerName) }
    var session by remember { mutableStateOf<DuelSession?>(null) }
    var joining by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { session?.close() }
    }

    BackHandler {
        when {
            session != null -> {
                session?.close()
                session = null
            }
            joining -> joining = false
            else -> onExit()
        }
    }

    val active = session
    if (active != null) {
        DuelScreen(active, s.progress.playerName) {
            active.close()
            session = null
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("تحدي البلوتوث", onExit)
        when {
            adapter == null -> Text("هذا الجهاز لا يدعم البلوتوث", fontSize = 18.sp)
            !permitted -> {
                Text("يلزم إذن البلوتوث للعب مع الأصدقاء", fontSize = 18.sp, textAlign = TextAlign.Center)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }) {
                    Text("السماح بالبلوتوث")
                }
            }
            else -> {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(14) },
                    label = { Text("اسمك") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "الخطوات:\n" +
                        "١) فعّل البلوتوث في كل الهواتف.\n" +
                        "٢) اقرن الهواتف ببعضها من إعدادات البلوتوث (مرة واحدة فقط).\n" +
                        "٣) واحد يضغط «إنشاء غرفة» والبقية يضغطون «الانضمام» ويختارون اسم هاتفه.\n" +
                        "٤) المضيف يضغط «بدء اللعبة» (من ٢ إلى ٤ لاعبين).",
                    fontSize = 15.sp,
                )
                OutlinedButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("فتح إعدادات البلوتوث للاقتران")
                }
                if (notice.isNotEmpty()) {
                    Text(notice, color = Color(0xFFE53935), fontSize = 15.sp)
                }
                MenuButton("إنشاء غرفة", Color(0xFF5E35B1)) {
                    if (!adapter.isEnabled) {
                        notice = "فعّل البلوتوث أولاً"
                    } else {
                        notice = ""
                        s.progress.playerName = name
                        session = HostSession(adapter, name, s.bank.all(), s.sounds)
                    }
                }
                MenuButton("الانضمام إلى غرفة", Color(0xFF00897B)) {
                    notice = ""
                    joining = true
                }
                if (joining) {
                    val paired = try {
                        adapter.bondedDevices.toList()
                    } catch (_: SecurityException) {
                        emptyList()
                    }
                    Text("اختر هاتف المضيف من الأجهزة المقترنة:", fontSize = 16.sp)
                    if (paired.isEmpty()) {
                        Text("لا توجد أجهزة مقترنة بعد، اقرن الهواتف أولاً من إعدادات البلوتوث", fontSize = 15.sp, color = Color.Gray)
                    }
                    paired.forEach { device ->
                        OutlinedButton(
                            onClick = {
                                if (!adapter.isEnabled) {
                                    notice = "فعّل البلوتوث أولاً"
                                } else {
                                    s.progress.playerName = name
                                    session = ClientSession(device, name, s.bank.all(), s.sounds)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(deviceLabel(device))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DuelScreen(session: DuelSession, savedName: String, onLeave: () -> Unit) {
    val state = session.state
    when (state.phase) {
        MpPhase.Idle -> Unit
        MpPhase.Connecting -> CenterNote("⏳ جارٍ الاتصال بالمضيف...")
        MpPhase.Lobby -> DuelLobby(session, onLeave)
        MpPhase.Question, MpPhase.Reveal -> DuelQuestion(session)
        MpPhase.Finished -> DuelFinished(session, savedName, onLeave)
        MpPhase.Error -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.message, fontSize = 20.sp, textAlign = TextAlign.Center)
            MenuButton("رجوع", Color(0xFF8E24AA), onLeave)
        }
    }
}

@Composable
private fun DuelLobby(session: DuelSession, onLeave: () -> Unit) {
    val state = session.state
    val host = session as? HostSession
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎮 غرفة اللعب", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (host == null) {
            Text("✅ متصل بالمضيف", fontSize = 16.sp, color = Color(0xFF43A047))
        }
        Text("اللاعبون (${state.players.size}/4)", fontSize = 18.sp)
        state.players.forEach { player ->
            Text(
                if (player == state.myName) "👤 $player (أنت)" else "👤 $player",
                fontSize = 22.sp,
                fontWeight = if (player == state.myName) FontWeight.Bold else FontWeight.Normal,
            )
        }
        Spacer(Modifier.height(16.dp))
        if (host != null) {
            Text(
                "اطلب من أصدقائك الانضمام، وعند اكتمالهم اضغط بدء. لا يمكن الانضمام بعد بدء اللعبة.",
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            if (state.players.size >= 2) {
                MenuButton("بدء اللعبة", Color(0xFF43A047)) { host.startGame() }
            } else {
                Text("⏳ بانتظار لاعب واحد على الأقل...", fontSize = 15.sp, color = Color.Gray)
            }
        } else {
            Text("⏳ بانتظار المضيف ليبدأ اللعبة...", fontSize = 16.sp)
        }
        MenuButton("خروج", Color(0xFF8E24AA), onLeave)
    }
}

@Composable
private fun DuelQuestion(session: DuelSession) {
    val state = session.state
    val question = state.question ?: return

    LaunchedEffect(state.phase, state.qIndex) {
        if (state.phase == MpPhase.Question) {
            while (state.msLeft > 0 && state.picked == null) {
                delay(100)
                state.msLeft -= 100
            }
            if (state.picked == null && state.phase == MpPhase.Question) session.answer(-1)
        }
    }

    val status = when {
        state.phase == MpPhase.Reveal && state.picked == null -> "⏱️ انتهى الوقت"
        state.phase == MpPhase.Reveal && state.picked == state.correct -> "✅ إجابة صحيحة"
        state.phase == MpPhase.Reveal -> "❌ إجابة خاطئة"
        state.picked != null -> "✅ تم إرسال إجابتك، بانتظار الآخرين..."
        else -> ""
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f)) {
            QuestionView(
                header = "السؤال ${state.qIndex + 1}/${state.total}",
                status = status,
                bigEmoji = null,
                text = question.text,
                options = question.options,
                picked = state.picked,
                correct = if (state.phase == MpPhase.Reveal) state.correct else null,
                timeLeftMs = if (state.phase == MpPhase.Question) state.msLeft else null,
                enabled = state.phase == MpPhase.Question && state.picked == null,
                onPick = { session.answer(it) },
            )
        }
        if (state.phase == MpPhase.Reveal) {
            Scoreboard(state.scores, state.myName)
        }
    }
}

@Composable
private fun Scoreboard(scores: List<Pair<String, Int>>, myName: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        scores.sortedByDescending { it.second }.forEach { (player, points) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    player,
                    fontSize = 18.sp,
                    fontWeight = if (player == myName) FontWeight.Bold else FontWeight.Normal,
                )
                Text("$points", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DuelFinished(session: DuelSession, savedName: String, onLeave: () -> Unit) {
    val state = session.state
    val host = session as? HostSession
    val ranking = state.scores.sortedByDescending { it.second }
    val medals = listOf("🥇", "🥈", "🥉", "4️⃣")
    val topScore = ranking.firstOrNull()?.second
    val winners = ranking.filter { it.second == topScore }.map { it.first }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🏆 النتيجة النهائية", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        if (winners.isNotEmpty()) {
            Text("الفائز: ${winners.joinToString(" و ")}", fontSize = 22.sp, textAlign = TextAlign.Center)
        }
        ranking.forEachIndexed { index, (player, points) ->
            val mine = player == state.myName || player == savedName
            Text(
                "${medals[index.coerceAtMost(medals.lastIndex)]}  $player  —  $points",
                fontSize = 22.sp,
                fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
            )
        }
        if (host != null) {
            MenuButton("لعب مرة أخرى", Color(0xFF43A047)) { host.rematch() }
        } else {
            Text("⏳ انتظر المضيف لبدء جولة جديدة، أو اخرج", fontSize = 15.sp, color = Color.Gray)
        }
        MenuButton("خروج", Color(0xFF8E24AA), onLeave)
    }
}
