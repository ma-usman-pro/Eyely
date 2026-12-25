package com.eyely.app.reasoning

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class LlmState { NOT_INSTALLED, LOADING, READY, UNAVAILABLE, ERROR }

/**
 * Real on-device LLM provider via LiteRT-LM (CPU backend) running
 * Qwen3-0.6B dynamic INT4 (.litertlm). Single-thread executor owns the
 * engine; one inference at a time; bounded output; safe close.
 */
class LiteRtLlmProvider(context: Context) : LlmProvider, AutoCloseable {
    override val id: String = "litertlm-qwen3-0.6b"
    private val modelFile = LlmModelStore.modelFile(context)
    private val cacheDir = context.cacheDir.absolutePath
    private val executor = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    @Volatile var state: LlmState = if (modelFile.isFile) LlmState.UNAVAILABLE else LlmState.NOT_INSTALLED
        private set
    @Volatile private var engine: Engine? = null
    @Volatile var lastLoadMs: Long = -1; private set
    @Volatile var lastGenerateMs: Long = -1; private set

    override fun isAvailable(): Boolean = modelFile.isFile && state != LlmState.ERROR

    private fun ensureEngine(): Engine {
        engine?.let { return it }
        check(modelFile.isFile) { "LLM model not installed" }
        state = LlmState.LOADING
        val started = System.currentTimeMillis()
        val created = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), cacheDir = cacheDir))
        try {
            created.initialize()
        } catch (t: Throwable) {
            state = LlmState.ERROR
            throw t
        }
        lastLoadMs = System.currentTimeMillis() - started
        engine = created
        state = LlmState.READY
        return created
    }

    /** Blocking generation on caller's background thread; pipeline enforces timeout. */
    override fun generate(prompt: String): String {
        check(busy.compareAndSet(false, true)) { "LLM busy" }
        try {
            val started = System.currentTimeMillis()
            val bounded = prompt.take(MAX_PROMPT_CHARS)
            val raw = ensureEngine().createConversation().use { conversation ->
                conversation.sendMessage(bounded).toString()
            }
            lastGenerateMs = System.currentTimeMillis() - started
            val cleaned = raw.replace(Regex("(?s)<think>.*?</think>"), "").trim().take(MAX_OUTPUT_CHARS)
            check(cleaned.isNotBlank()) { "Empty LLM response" }
            return cleaned
        } catch (t: Throwable) {
            if (state == LlmState.LOADING) state = LlmState.ERROR
            throw t
        } finally {
            busy.set(false)
        }
    }

    override fun close() {
        executor.execute {
            try { engine?.close() } catch (t: Throwable) { }
            engine = null
            state = LlmState.UNAVAILABLE
        }
        executor.shutdown()
    }

    companion object {
        const val MAX_PROMPT_CHARS = 4_000
        const val MAX_OUTPUT_CHARS = 600
    }
}

object LlmModelStore {
    fun dir(context: Context): File = File(context.filesDir, "models/llm")
    fun modelFile(context: Context): File = File(dir(context), "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm")
    fun isInstalled(context: Context): Boolean =
        modelFile(context).length() == com.eyely.app.models.EyelyModelCatalog.llm.expectedSize
}

/** Conservative eligibility: capability-based, never device-name based. */
object LlmEligibility {
    fun isEligible(c: DeviceCapability): Boolean =
        !c.isLowRamDevice && c.is64BitArm && c.androidSdk >= 26 &&
            c.totalRamMb >= 4_096 && c.availableRamMb >= 1_400 &&
            c.cpuCores >= 4 && c.freeStorageMb >= 700
}
