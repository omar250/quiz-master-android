package com.quizmaster.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val APP_UUID: UUID = UUID.fromString("5f2f9d0e-6b1a-4c6c-9a41-1c2d3e4f5a60")
const val SERVICE_NAME = "QuizMasterDuel"
private const val MAX_PEERS = 3
private const val NAME_FORBIDDEN = "|,:"

enum class MpPhase { Idle, Connecting, Lobby, Question, Reveal, Finished, Error }

class MpState {
    var phase by mutableStateOf(MpPhase.Idle)
    var players by mutableStateOf(emptyList<String>())
    var myName by mutableStateOf("")
    var qIndex by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    var question by mutableStateOf<Question?>(null)
    var picked by mutableStateOf<Int?>(null)
    var correct by mutableStateOf<Int?>(null)
    var scores by mutableStateOf(emptyList<Pair<String, Int>>())
    var msLeft by mutableIntStateOf(ANSWER_MS)
    var message by mutableStateOf("")
}

interface DuelSession {
    val state: MpState

    fun answer(choice: Int)

    fun close()
}

private val mainHandler = Handler(Looper.getMainLooper())

private fun ui(block: () -> Unit) {
    mainHandler.post(block)
}

fun cleanName(raw: String): String =
    raw.filter { it !in NAME_FORBIDDEN && !it.isISOControl() }.trim().take(14).ifEmpty { "لاعب" }

fun encodeScores(totals: Map<String, Int>): String =
    totals.entries.joinToString(",") { "${it.key}:${it.value}" }

fun decodeScores(line: String): List<Pair<String, Int>> =
    if (line.isEmpty()) {
        emptyList()
    } else {
        line.split(",").mapNotNull {
            val colon = it.lastIndexOf(':')
            if (colon < 0) null else it.substring(0, colon) to (it.substring(colon + 1).toIntOrNull() ?: 0)
        }
    }

class Link(private val socket: BluetoothSocket, private val io: ExecutorService) {
    @Volatile
    var open = true
        private set

    fun send(line: String) {
        try {
            io.execute {
                try {
                    socket.outputStream.write((line + "\n").toByteArray(Charsets.UTF_8))
                    socket.outputStream.flush()
                } catch (_: IOException) {
                    close()
                }
            }
        } catch (_: RejectedExecutionException) {
            close()
        }
    }

    fun listen(onLine: (String) -> Unit, onClosed: () -> Unit) {
        thread(isDaemon = true) {
            runCatching {
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    ui { onLine(line) }
                }
            }
            close()
            ui { onClosed() }
        }
    }

    fun close() {
        open = false
        runCatching { socket.close() }
    }
}

@SuppressLint("MissingPermission")
class HostSession(
    private val adapter: BluetoothAdapter,
    hostName: String,
    private val questions: List<Question>,
    private val sounds: Sounds,
) : DuelSession {
    private class Peer(val link: Link) {
        var name = ""
    }

    private class Reply(val choice: Int, val elapsed: Int)

    override val state = MpState()

    private val me = cleanName(hostName)
    private val io = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val peers = mutableListOf<Peer>()
    private val answers = HashMap<String, Reply>()
    private val totals = LinkedHashMap<String, Int>()
    private var ids: List<Int> = emptyList()
    private var currentQuestion = -1
    private var started = false

    @Volatile
    private var server: BluetoothServerSocket? = null

    @Volatile
    private var accepting = true

    @Volatile
    private var closed = false

    init {
        state.myName = me
        state.players = listOf(me)
        state.phase = MpPhase.Lobby
        listenForPlayers()
    }

    fun startGame() {
        if (started || state.phase != MpPhase.Lobby || peers.none { it.name.isNotEmpty() }) return
        started = true
        accepting = false
        runCatching { server?.close() }
        peers.filter { it.name.isEmpty() }.forEach { drop(it) }
        ids = questions.indices.shuffled().take(minOf(DUEL_QUESTIONS, questions.size))
        broadcast("START|" + ids.joinToString(","))
        scope.launch { runGame() }
    }

    fun rematch() {
        if (state.phase != MpPhase.Finished) return
        started = false
        state.picked = null
        state.correct = null
        state.question = null
        state.phase = MpPhase.Lobby
        refreshLobby()
    }

    override fun answer(choice: Int) {
        if (state.phase != MpPhase.Question || me in answers) return
        if (choice >= 0) state.picked = choice
        answers[me] = Reply(choice, ANSWER_MS - state.msLeft)
    }

    override fun close() {
        closed = true
        accepting = false
        scope.cancel()
        runCatching { server?.close() }
        peers.toList().forEach { it.link.close() }
        io.shutdown()
    }

    private fun listenForPlayers() {
        thread(isDaemon = true) {
            try {
                val serverSocket = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, APP_UUID)
                server = serverSocket
                while (true) {
                    val socket = serverSocket.accept()
                    ui { accept(socket) }
                }
            } catch (_: IOException) {
                if (accepting && !closed) ui { fail("تعذر فتح الغرفة، تأكد من تشغيل البلوتوث") }
            } catch (_: SecurityException) {
                ui { fail("لا توجد صلاحية البلوتوث") }
            }
        }
    }

    private fun accept(socket: BluetoothSocket) {
        if (closed || started || peers.size >= MAX_PEERS) {
            runCatching { socket.close() }
            return
        }
        val peer = Peer(Link(socket, io))
        peers.add(peer)
        peer.link.listen({ line -> onLine(peer, line) }, { drop(peer) })
    }

    private fun onLine(peer: Peer, line: String) {
        if (closed) return
        val parts = line.split("|")
        when (parts[0]) {
            "JOIN" -> if (peer.name.isEmpty() && !started) {
                peer.name = uniqueName(cleanName(parts.getOrElse(1) { "" }))
                peer.link.send("WELCOME|${peer.name}")
                refreshLobby()
            }
            "ANS" -> if (state.phase == MpPhase.Question && parts.size >= 4 && peer.name.isNotEmpty()) {
                val question = parts[1].toIntOrNull()
                val choice = parts[2].toIntOrNull()
                val elapsed = parts[3].toIntOrNull()
                if (question == currentQuestion && choice != null && elapsed != null && peer.name !in answers) {
                    answers[peer.name] = Reply(choice, elapsed)
                }
            }
        }
    }

    private fun uniqueName(base: String): String {
        val taken = listOf(me) + peers.map { it.name }
        if (base !in taken) return base
        var suffix = 2
        while ("$base$suffix" in taken) suffix++
        return "$base$suffix"
    }

    private fun refreshLobby() {
        val names = listOf(me) + peers.filter { it.name.isNotEmpty() }.map { it.name }
        state.players = names
        broadcast("PLAYERS|" + names.joinToString(","))
    }

    private fun broadcast(line: String) {
        peers.filter { it.name.isNotEmpty() }.forEach { it.link.send(line) }
    }

    private fun drop(peer: Peer) {
        peer.link.close()
        if (peers.remove(peer) && !started) refreshLobby()
    }

    private fun activePlayers(): Int = 1 + peers.count { it.name.isNotEmpty() && it.link.open }

    private suspend fun runGame() {
        totals.clear()
        totals[me] = 0
        peers.filter { it.name.isNotEmpty() }.forEach { totals[it.name] = 0 }
        state.total = ids.size
        for (k in ids.indices) {
            val question = questions[ids[k]]
            answers.clear()
            currentQuestion = k
            state.qIndex = k
            state.question = question
            state.picked = null
            state.correct = null
            state.msLeft = ANSWER_MS
            state.phase = MpPhase.Question
            broadcast("Q|$k")
            val deadline = SystemClock.elapsedRealtime() + ANSWER_MS + 1500
            while (SystemClock.elapsedRealtime() < deadline && answers.size < activePlayers()) delay(100)
            for ((name, reply) in answers) {
                if (reply.choice == question.answer) {
                    val bonus = maxOf(0, ANSWER_MS - reply.elapsed) / 100
                    totals[name] = (totals[name] ?: 0) + 100 + bonus
                }
            }
            val scoreLine = encodeScores(totals)
            broadcast("R|$k|${question.answer}|$scoreLine")
            state.correct = question.answer
            state.scores = decodeScores(scoreLine)
            state.phase = MpPhase.Reveal
            if (state.picked == question.answer) sounds.bravo() else sounds.ooh()
            delay(3000)
        }
        val finalLine = encodeScores(totals)
        broadcast("END|$finalLine")
        state.scores = decodeScores(finalLine)
        state.phase = MpPhase.Finished
    }

    private fun fail(message: String) {
        state.message = message
        state.phase = MpPhase.Error
    }
}

@SuppressLint("MissingPermission")
class ClientSession(
    device: BluetoothDevice,
    name: String,
    private val questions: List<Question>,
    private val sounds: Sounds,
) : DuelSession {
    override val state = MpState()

    private val io = Executors.newSingleThreadExecutor()
    private var link: Link? = null
    private var ids: List<Int> = emptyList()
    private var currentQuestion = -1
    private var answeredQuestion = -1

    @Volatile
    private var closed = false

    init {
        state.phase = MpPhase.Connecting
        state.myName = cleanName(name)
        thread(isDaemon = true) {
            try {
                val socket = device.createRfcommSocketToServiceRecord(APP_UUID)
                socket.connect()
                val connection = Link(socket, io)
                ui {
                    if (closed) {
                        connection.close()
                    } else {
                        link = connection
                        connection.listen({ line -> onLine(line) }, { onClosed() })
                        connection.send("JOIN|${state.myName}")
                    }
                }
            } catch (_: IOException) {
                ui { fail("تعذر الاتصال بالمضيف. تأكد أنه أنشأ غرفة وأن الهواتف مقترنة") }
            } catch (_: SecurityException) {
                ui { fail("لا توجد صلاحية البلوتوث") }
            }
        }
    }

    override fun answer(choice: Int) {
        if (state.phase != MpPhase.Question || answeredQuestion == currentQuestion) return
        answeredQuestion = currentQuestion
        if (choice >= 0) state.picked = choice
        link?.send("ANS|$currentQuestion|$choice|${ANSWER_MS - state.msLeft}")
    }

    override fun close() {
        closed = true
        link?.close()
        io.shutdown()
    }

    private fun onLine(line: String) {
        val parts = line.split("|")
        when (parts[0]) {
            "WELCOME" -> {
                state.myName = parts.getOrElse(1) { state.myName }
                state.phase = MpPhase.Lobby
            }
            "PLAYERS" -> {
                state.players = parts.getOrElse(1) { "" }.split(",").filter { it.isNotEmpty() }
                if (state.phase == MpPhase.Finished) state.phase = MpPhase.Lobby
            }
            "START" -> {
                ids = parts.getOrElse(1) { "" }.split(",").mapNotNull { it.toIntOrNull() }
                    .filter { it in questions.indices }
                state.total = ids.size
                currentQuestion = -1
                answeredQuestion = -1
                state.picked = null
                state.correct = null
            }
            "Q" -> {
                val k = parts.getOrNull(1)?.toIntOrNull() ?: return
                if (k !in ids.indices) return
                currentQuestion = k
                state.qIndex = k
                state.question = questions[ids[k]]
                state.picked = null
                state.correct = null
                state.msLeft = ANSWER_MS
                state.phase = MpPhase.Question
            }
            "R" -> {
                val correct = parts.getOrNull(2)?.toIntOrNull() ?: return
                state.correct = correct
                state.scores = decodeScores(parts.getOrElse(3) { "" })
                state.phase = MpPhase.Reveal
                if (state.picked == correct) sounds.bravo() else sounds.ooh()
            }
            "END" -> {
                state.scores = decodeScores(parts.getOrElse(1) { "" })
                state.phase = MpPhase.Finished
            }
        }
    }

    private fun onClosed() {
        if (!closed && state.phase != MpPhase.Finished) fail("انقطع الاتصال مع المضيف")
    }

    private fun fail(message: String) {
        state.message = message
        state.phase = MpPhase.Error
    }
}
