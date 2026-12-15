package com.careloop.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.careloop.core.Lang
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

private const val RATE = 16000

/** Records into memory only. Audio is never written to storage and is dropped after transcription. */
class Recorder {
    @Volatile private var running = false

    fun stop() { running = false }

    /** Records until [stop] or [maxSeconds]. [level] is 0 to 1, for the on-screen meter. */
    @SuppressLint("MissingPermission")
    suspend fun record(maxSeconds: Int, level: (Float) -> Unit): FloatArray = withContext(Dispatchers.IO) {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "The microphone is not available" }
        val chunks = ArrayList<ShortArray>()
        var total = 0
        running = true
        try {
            rec.startRecording()
            val buffer = ShortArray(RATE / 10)
            while (running && total < maxSeconds * RATE) {
                val n = rec.read(buffer, 0, buffer.size)
                if (n <= 0) break
                chunks += buffer.copyOf(n)
                total += n
                level((sqrt(buffer.take(n).sumOf { it.toDouble() * it } / n) / 6000).toFloat().coerceIn(0f, 1f))
            }
        } finally {
            running = false
            runCatching { rec.stop() }
            rec.release()
        }
        val out = FloatArray(total)
        var i = 0
        for (c in chunks) for (s in c) out[i++] = s / 32768f
        out
    }
}

/** Speech-to-text on the phone, with one Whisper model per language. */
object Transcriber {
    private val lock = Mutex()
    private var loaded: Pair<ModelPack, OfflineRecognizer>? = null

    fun pack(lang: Lang) = when (lang) { Lang.TA -> ModelPack.TAMIL; Lang.HI -> ModelPack.HINDI; Lang.EN -> ModelPack.ENGLISH }
    fun ready(context: Context, lang: Lang) = pack(lang).ready(context)

    suspend fun transcribe(context: Context, audio: FloatArray, lang: Lang): String = withContext(Dispatchers.Default) {
        lock.withLock {
            val start = System.nanoTime()
            val cold = loaded?.first != pack(lang)
            val recognizer = load(context, pack(lang))
            val ready = System.nanoTime()
            pieces(audio).mapNotNull { (from, to) ->
                val piece = audio.copyOfRange(from, to)
                // Whisper invents words when given silence.
                if (piece.none { abs(it) > 0.01f }) return@mapNotNull null
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(piece, RATE)
                    recognizer.decode(stream)
                    recognizer.getResult(stream).text.trim().ifEmpty { null }
                } finally {
                    stream.release()
                }
            }.joinToString(" ").also {
                val seconds = audio.size / RATE.toDouble()
                Perf.add(Perf.Stage.SPEECH, start, "%.1f s of speech, %.2f s of work per second spoken".format(seconds, (System.nanoTime() - ready) / 1e9 / seconds) +
                    if (cold) ", %.1f s to load the model".format((ready - start) / 1e9) else "")
            }
        }
    }

    private fun load(context: Context, pack: ModelPack): OfflineRecognizer {
        loaded?.let { (p, r) -> if (p == pack) return r else r.release() }
        loaded = null
        fun path(name: String) = pack.file(context, name).path
        val model = OfflineModelConfig().apply {
            whisper = OfflineWhisperModelConfig().apply {
                encoder = path("encoder.int8.onnx")
                decoder = path("decoder.int8.onnx")
                language = pack.dir
                task = "transcribe"
            }
            tokens = path("tokens.txt")
            numThreads = 4
            modelType = "whisper"
        }
        return OfflineRecognizer(null, OfflineRecognizerConfig().apply { modelConfig = model }).also { loaded = pack to it }
    }

    /** Whisper takes at most 30 seconds, so longer audio is cut at its quietest moment between 20 and 28 seconds. */
    private fun pieces(a: FloatArray): List<Pair<Int, Int>> = buildList {
        var from = 0
        val frame = RATE / 10
        while (a.size - from > 28 * RATE) {
            val cut = (from + 20 * RATE until from + 28 * RATE step frame).minBy { s -> (s until s + frame).sumOf { abs(a[it]).toDouble() } }
            add(from to cut)
            from = cut
        }
        if (a.size - from > RATE / 4) add(from to a.size)
    }
}

/** Reads text aloud with the phone's own voices, preferring one that works without internet. */
class Speaker(context: Context) {
    // Asking the voice engine anything can take seconds, so it never happens on the screen's thread.
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val started = CountDownLatch(1)
    private val turn = AtomicInteger()
    private val voices = mutableMapOf<Lang, Voice?>()
    @Volatile private var ready = false
    private val tts = TextToSpeech(context.applicationContext) { ready = it == TextToSpeech.SUCCESS; started.countDown() }

    /** Calls [onMissing] if this phone has no voice for [lang]. */
    fun say(lines: List<String>, lang: Lang, onMissing: () -> Unit) {
        val mine = turn.incrementAndGet()
        worker.execute {
            started.await(10, TimeUnit.SECONDS)
            if (!ready || tts.setLanguage(Locale.forLanguageTag(lang.tag)) < TextToSpeech.LANG_AVAILABLE) { main.post(onMissing); return@execute }
            voices.getOrPut(lang) { offlineVoice(lang) }?.let { tts.voice = it }
            tts.setSpeechRate(0.85f)
            if (mine == turn.get()) lines.forEachIndexed { i, line -> tts.speak(line, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "l$i") }
        }
    }

    /** Null when the engine's own choice already works offline, or when nothing better is installed. */
    private fun offlineVoice(lang: Lang): Voice? {
        if (tts.voice?.isNetworkConnectionRequired != true) return null
        return tts.voices?.firstOrNull { it.locale.language == lang.tag.take(2) && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
    }

    /** A made-up sentence as 16 kHz samples in the phone's own voice, for the speed test. Null if there is no such voice. */
    suspend fun sample(context: Context, text: String, lang: Lang): FloatArray? = withContext(Dispatchers.IO) {
        val wav = File(context.cacheDir, "sample.wav")
        val done = CountDownLatch(1)
        val ok = AtomicBoolean()
        try {
            worker.submit {
                started.await(10, TimeUnit.SECONDS)
                if (!ready || tts.setLanguage(Locale.forLanguageTag(lang.tag)) < TextToSpeech.LANG_AVAILABLE) { done.countDown(); return@submit }
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { if (id == "sample") { ok.set(true); done.countDown() } }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (id == "sample") done.countDown() }
                })
                if (tts.synthesizeToFile(text, null, wav, "sample") != TextToSpeech.SUCCESS) done.countDown()
            }
            if (!done.await(40, TimeUnit.SECONDS) || !ok.get()) null else wave(wav.readBytes())
        } finally { wav.delete() }
    }

    /** Reads a 16-bit mono WAV and brings it to 16 kHz. */
    private fun wave(bytes: ByteArray): FloatArray? {
        if (bytes.size < 46) return null
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val step = b.getInt(24) / RATE.toDouble()
        val count = (bytes.size - 44) / 2
        // Averaging over each step keeps higher pitches from folding into the speech.
        return FloatArray((count / step).toInt()) { i ->
            val from = (i * step).toInt(); val to = maxOf(from + 1, ((i + 1) * step).toInt()).coerceAtMost(count)
            var sum = 0f
            for (k in from until to) sum += b.getShort(44 + 2 * k) / 32768f
            sum / (to - from)
        }
    }

    fun stop() { turn.incrementAndGet(); worker.execute { tts.stop() } }
    fun shutdown() { worker.execute { tts.shutdown() }; worker.shutdown() }
}
