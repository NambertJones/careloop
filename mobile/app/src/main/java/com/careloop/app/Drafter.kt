package com.careloop.app

import android.content.Context
import android.util.Log
import com.careloop.core.DictationParser
import com.careloop.core.Grounding
import com.careloop.core.Lang
import com.careloop.core.Spoken
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Turns the doctor's words into a draft: rules first, then the on-device model for what the rules missed. */
@OptIn(ExperimentalApi::class)
object Drafter {
    private val lock = Mutex()
    private var engine: Engine? = null
    private var chip = ""

    data class Draft(val merged: Grounding.Merged, val usedModel: Boolean)

    suspend fun draft(context: Context, notes: String, lang: Lang): Draft {
        val words = Spoken.clean(notes)
        val start = System.nanoTime()
        val rules = DictationParser.parse(words, lang)
        Perf.add(Perf.Stage.RULES, start)
        if (!ModelPack.LLM.ready(context)) return Draft(Grounding.Merged(rules), false)
        val proposal = try {
            lock.withLock { withContext(Dispatchers.Default) { Grounding.parse(ask(context, Grounding.PROMPT + words)) } }
        } catch (e: Exception) {
            // The rules still give a usable draft, so a model failure must not block the doctor.
            Log.w("CareLoop", "Language model failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        } ?: return Draft(Grounding.Merged(rules), false)
        return Draft(Grounding.merge(rules, proposal, words), true)
    }

    /** Loads the model ahead of the first draft. A failure here is ignored: drafting tries again and falls back to the rules. */
    suspend fun warm(context: Context) {
        if (!ModelPack.LLM.ready(context)) return
        runCatching { lock.withLock { withContext(Dispatchers.Default) { if (engine == null) engine = start(context) } } }
    }

    private fun ask(context: Context, prompt: String): String {
        val begin = System.nanoTime()
        val e = engine ?: start(context).also { engine = it }
        return e.createConversation(ConversationConfig(samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0))).use { chat ->
            chat.sendMessage(prompt).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }.also {
                val b = runCatching { chat.getBenchmarkInfo() }.getOrNull()
                Perf.add(Perf.Stage.LLM, begin, chip + (b?.let { ", first word in %.2f s, %.0f tokens per second, %d tokens written".format(it.timeToFirstTokenInSecond, it.lastDecodeTokensPerSecond, it.lastDecodeTokenCount) } ?: ""))
            }
        }
    }

    private fun start(context: Context): Engine {
        val path = ModelPack.LLM.file(context, ModelPack.LLM.files.single().name).path
        fun open(backend: Backend): Engine {
            val e = Engine(EngineConfig(modelPath = path, backend = backend, maxNumTokens = 2048, cacheDir = context.cacheDir.path))
            try { e.initialize() } catch (t: Throwable) { runCatching { e.close() }; throw t }
            return e
        }
        ExperimentalFlags.enableBenchmark = true
        return try { open(Backend.GPU()).also { chip = "GPU" } } catch (t: Throwable) {
            Log.i("CareLoop", "GPU not available, using CPU: ${t.message}")
            open(Backend.CPU()).also { chip = "CPU" }
        }
    }
}
