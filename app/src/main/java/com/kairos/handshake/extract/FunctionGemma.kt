package com.kairos.handshake.extract

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * The only tool the model is offered. With automatic tool calling off it is never executed:
 * the app reads the call's arguments and validates them itself.
 */
class DealTools : ToolSet {
    @Tool(description = "Record a promise the speaker makes to someone at the table.")
    fun createDeal(
        @ToolParam(description = "Who will do it: \"me\" for the speaker, or the person's name") owner: String,
        @ToolParam(description = "What is promised, a short noun phrase from the sentence") item: String,
        @ToolParam(description = "When, in the speaker's own words, like tomorrow or 5 pm. Empty if not said") duePhrase: String,
    ): String = "recorded"
}

/**
 * FunctionGemma 270M on LiteRT-LM (CPU). Loaded on first use, on its own thread; unloaded after
 * [IDLE_UNLOAD_MS] without use. Greedy sampling, one tool.
 */
class FunctionGemma(
    private val model: File,
    private val cacheDir: File,
    private val scope: CoroutineScope,
) : LlmExtractor {
    private val thread = Executors.newSingleThreadExecutor { r ->
        Thread(r, "model-llm").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private var engine: Engine? = null
    private var unload: Job? = null

    private val _failure = MutableStateFlow<String?>(null)

    /** Why the model could not run on this phone, or null. Extraction then uses the rules only. */
    val failure: StateFlow<String?> = _failure.asStateFlow()

    /** A native library that does not load on this Android version will not load later either. */
    private var runtimeBroken = false

    val available: Boolean get() = model.isFile && !runtimeBroken

    override suspend fun createDeal(sentence: String, rosterNames: List<String>): DealCall? = withContext(thread) {
        if (!available) return@withContext null
        unload?.cancel()
        try {
            val loaded = engine ?: load()
            val config = ConversationConfig(
                systemInstruction = Contents.of(instruction(rosterNames)),
                tools = listOf(tool(DealTools())),
                samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 0),
                automaticToolCalling = false,
            )
            loaded.createConversation(config).use { conversation ->
                val call = conversation.sendMessage(sentence).toolCalls.firstOrNull { it.name == TOOL_NAME }
                    ?: return@use null
                val args = call.arguments
                DealCall(
                    owner = args["owner"]?.toString().orEmpty(),
                    item = args["item"]?.toString().orEmpty(),
                    duePhrase = (args["due_phrase"] ?: args["duePhrase"])?.toString().orEmpty(),
                )
            }
        } finally {
            unload = scope.launch {
                delay(IDLE_UNLOAD_MS)
                withContext(thread) { closeEngine() }
            }
        }
    }

    private fun load(): Engine = try {
        Engine(EngineConfig(modelPath = model.absolutePath, backend = Backend.CPU(), cacheDir = cacheDir.absolutePath))
            .also {
                it.initialize()
                engine = it
                _failure.value = null
            }
    } catch (e: LinkageError) {
        runtimeBroken = true
        _failure.value = "${e::class.simpleName}: ${e.message}"
        throw e
    } catch (e: Exception) {
        _failure.value = "${e::class.simpleName}: ${e.message}"
        throw e
    }

    override fun close() {
        unload?.cancel()
        scope.launch { withContext(thread) { closeEngine() } }
    }

    private fun closeEngine() {
        engine?.close()
        engine = null
    }

    private fun instruction(rosterNames: List<String>): String = buildString {
        append("You turn one spoken sentence into a deal. Call create_deal exactly once. ")
        append("owner is \"me\" when the speaker promises something")
        if (rosterNames.isNotEmpty()) append(", or one of: ${rosterNames.joinToString()}")
        append(". item is the thing promised, copied from the sentence, without time words. ")
        append("due_phrase is the time words from the sentence, or empty.")
    }

    private companion object {
        const val TOOL_NAME = "create_deal"
        const val IDLE_UNLOAD_MS = 60_000L
    }
}
