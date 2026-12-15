package com.quizmaster.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class Sounds {
    private val bravoPcm = fanfare(listOf(523.25 to 0.16, 659.25 to 0.16, 783.99 to 0.16, 1046.5 to 0.45))
    private val oohPcm = glide(from = 420.0, to = 190.0, seconds = 0.9)

    fun bravo() = play(bravoPcm)

    fun ooh() = play(oohPcm)

    private fun fanfare(notes: List<Pair<Double, Double>>): ShortArray {
        val total = notes.sumOf { (it.second * RATE).toInt() }
        val pcm = ShortArray(total)
        var offset = 0
        for ((frequency, seconds) in notes) {
            val count = (seconds * RATE).toInt()
            for (i in 0 until count) {
                val t = i.toDouble() / RATE
                val envelope = minOf(1.0, i / 200.0) * exp(-3.0 * t / seconds)
                val wave = sin(2 * PI * frequency * t) +
                    0.4 * sin(4 * PI * frequency * t) +
                    0.2 * sin(6 * PI * frequency * t)
                pcm[offset + i] = (wave / 1.6 * envelope * 0.8 * Short.MAX_VALUE).toInt().toShort()
            }
            offset += count
        }
        return pcm
    }

    private fun glide(from: Double, to: Double, seconds: Double): ShortArray {
        val count = (seconds * RATE).toInt()
        val pcm = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val progress = i.toDouble() / count
            val vibrato = 1.0 + 0.03 * sin(2 * PI * 6.0 * i / RATE)
            val frequency = (from + (to - from) * progress) * vibrato
            phase += 2 * PI * frequency / RATE
            val envelope = minOf(1.0, i / 800.0) * (1.0 - progress * progress)
            val value = sin(phase) + 0.3 * sin(2 * phase)
            pcm[i] = (value / 1.3 * envelope * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
        return pcm
    }

    private fun play(pcm: ShortArray) {
        thread(isDaemon = true) {
            try {
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(pcm.size * 1000L / RATE + 200)
                track.release()
            } catch (_: Exception) {
                return@thread
            }
        }
    }

    private companion object {
        const val RATE = 22050
    }
}

class Reader(context: Context) {
    private enum class State { Loading, Ready, Failed }

    private val main = Handler(Looper.getMainLooper())
    private var state = State.Loading
    private var pendingText: String? = null
    private var activeId = ""
    private var finish: (() -> Unit)? = null
    private var counter = 0
    private var tts: TextToSpeech? = null

    var available by mutableStateOf(true)
        private set

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            utteranceId?.let { finishNow(it) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            utteranceId?.let { finishNow(it) }
        }
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status -> onReady(status) }
    }

    fun speak(text: String, onDone: () -> Unit) {
        cancel()
        counter++
        val id = "u$counter"
        activeId = id
        finish = onDone
        main.postDelayed({ if (activeId == id) finishNow(id) }, MAX_SPEECH_MS)
        when (state) {
            State.Ready -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            State.Failed -> finishNow(id)
            State.Loading -> pendingText = text
        }
    }

    fun cancel() {
        activeId = ""
        finish = null
        pendingText = null
        tts?.stop()
    }

    fun shutdown() {
        cancel()
        tts?.shutdown()
        tts = null
    }

    private fun onReady(status: Int) {
        val engine = tts
        val ok = status == TextToSpeech.SUCCESS && engine != null &&
            engine.setLanguage(Locale.forLanguageTag("ar")) >= TextToSpeech.LANG_AVAILABLE
        if (ok) {
            engine?.setOnUtteranceProgressListener(listener)
            state = State.Ready
        } else {
            state = State.Failed
            available = false
        }
        val text = pendingText
        pendingText = null
        if (text != null) {
            if (ok) engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, activeId) else finishNow(activeId)
        }
    }

    private fun finishNow(id: String) {
        main.post {
            if (id == activeId) {
                activeId = ""
                val callback = finish
                finish = null
                callback?.invoke()
            }
        }
    }

    private companion object {
        const val MAX_SPEECH_MS = 12000L
    }
}
