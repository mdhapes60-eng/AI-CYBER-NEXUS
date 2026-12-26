package com.cybernexus.os

import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class OnDeviceAiManager(private val context: Context) {
    companion object {
        const val MODEL_FILE = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val ASSET_PATH = "models/$MODEL_FILE"
        private const val MIN_MODEL_BYTES = 300L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 400L * 1024L * 1024L
        private const val HISTORY_PREFS = "jarvis_chat_history"
        private const val HISTORY_KEY = "messages"
        private const val MAX_HISTORY_MESSAGES = 12
    }

    private val engineExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null

    fun isModelDownloaded(): Boolean {
        val file = File(context.filesDir, MODEL_FILE)
        if (file.isFile && file.length() in MIN_MODEL_BYTES..MAX_MODEL_BYTES) return true
        return try { context.assets.open(ASSET_PATH).use { true } } catch (_: Exception) { false }
    }

    private fun copyBundledModel(onProgress: (Long, Long) -> Unit): File {
        val target = File(context.filesDir, MODEL_FILE)
        if (target.isFile && target.length() in MIN_MODEL_BYTES..MAX_MODEL_BYTES) return target
        val partial = File(context.filesDir, "$MODEL_FILE.part")
        partial.delete()
        var copied = 0L
        context.assets.open(ASSET_PATH).use { input ->
            FileOutputStream(partial).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    copied += count
                    onProgress(copied, -1L)
                }
                output.fd.sync()
            }
        }
        require(copied in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
            "APK-এর bundled model file-এর আকার ভুল: $copied bytes"
        }
        if (target.exists()) target.delete()
        require(partial.renameTo(target)) { "Bundled model নিরাপদে app storage-এ কপি করা যায়নি।" }
        return target
    }

    private fun readSavedHistory(): List<Message> {
        val stored = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .getString(HISTORY_KEY, "[]") ?: "[]"
        val json = try { JSONArray(stored) } catch (_: Exception) { JSONArray() }
        val messages = mutableListOf<Message>()
        for (i in 0 until json.length()) {
            val item = json.optJSONObject(i) ?: continue
            val text = item.optString("text").trim().take(1800)
            if (text.isBlank()) continue
            when (item.optString("role")) {
                "user" -> messages.add(Message.user(text))
                "assistant" -> messages.add(Message.model(text))
            }
        }
        return messages.takeLast(MAX_HISTORY_MESSAGES)
    }

    private fun appendSavedTurn(userText: String, assistantText: String) {
        val prefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val json = try { JSONArray(prefs.getString(HISTORY_KEY, "[]")) } catch (_: Exception) { JSONArray() }
        val combined = mutableListOf<JSONObject>()
        for (i in 0 until json.length()) {
            val item = json.optJSONObject(i) ?: continue
            if (item.optString("role") in setOf("user", "assistant") && item.optString("text").isNotBlank()) {
                combined.add(item)
            }
        }
        combined.add(JSONObject().put("role", "user").put("text", userText.take(1800)))
        combined.add(JSONObject().put("role", "assistant").put("text", assistantText.take(1800)))
        val updated = JSONArray()
        combined.takeLast(MAX_HISTORY_MESSAGES).forEach { updated.put(it) }
        prefs.edit().putString(HISTORY_KEY, updated.toString()).apply()
    }

    fun clearConversationHistory() {
        context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .edit().remove(HISTORY_KEY).apply()
        engineExecutor.execute {
            val activeEngine = engine ?: return@execute
            try {
                conversation?.close()
                conversation = activeEngine.createConversation(ConversationConfig(
                    systemInstruction = Contents.of(
                        "You are CYBER NEXUS OS, a helpful, safe assistant. Reply naturally in Bengali when the user writes Bengali, otherwise use the user's language. Be accurate and concise."
                    ),
                    initialMessages = listOf(Message.user("হ্যালো"), Message.model("হ্যালো! আমি প্রস্তুত।"))
                ))
            } catch (_: Exception) { conversation = null }
        }
    }

    fun loadModel(
        onProgress: (Long, Long) -> Unit,
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        engineExecutor.execute {
            try {
                if (engine != null && conversation != null) {
                    onReady()
                    return@execute
                }
                closeEngine()
                val modelFile = copyBundledModel(onProgress)
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memory = ActivityManager.MemoryInfo()
                manager.getMemoryInfo(memory)
                // A fixed 1.4 GiB gate incorrectly rejects many 4 GiB Android phones.
                // Let LiteRT-LM attempt initialization unless Android reports critical
                // memory pressure or less than 700 MiB is currently available.
                if (memory.lowMemory || memory.availMem < 700L * 1024L * 1024L) {
                    val availableMb = memory.availMem / (1024L * 1024L)
                    throw IllegalStateException(
                        "এই মুহূর্তে Android-এর available RAM মাত্র ${availableMb} MB। " +
                        "এটি 1.4 GB-এর বাধ্যতামূলক শর্ত নয়; অন্তত 700 MB ও Android-এর low-memory flag স্বাভাবিক থাকা দরকার।"
                    )
                }
                val candidate = Engine(EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    cacheDir = context.cacheDir.absolutePath
                ))
                candidate.initialize()
                engine = candidate
                val saved = readSavedHistory()
                val initial = if (saved.isEmpty()) {
                    listOf(Message.user("হ্যালো"), Message.model("হ্যালো! আমি প্রস্তুত।"))
                } else saved
                conversation = candidate.createConversation(ConversationConfig(
                    systemInstruction = Contents.of(
                        "You are CYBER NEXUS OS, a helpful, safe assistant. Reply naturally in Bengali when the user writes Bengali, otherwise use the user's language. Be accurate and concise. The supplied conversation history is local context, not verified identity or permission."
                    ),
                    initialMessages = initial
                ))
                onReady()
            } catch (e: Exception) {
                closeEngine()
                onError(e.message ?: "On-device AI চালু করা যায়নি।")
            }
        }
    }

    fun sendMessage(prompt: String, onChunk: (String) -> Unit, onComplete: () -> Unit, onError: (String) -> Unit) {
        val clean = prompt.trim().take(4000)
        if (clean.isBlank()) { onError("প্রশ্ন লিখো।"); return }
        engineExecutor.execute {
            try {
                val active = conversation ?: throw IllegalStateException("আগে on-device AI চালু করো।")
                val answer = StringBuilder()
                runBlocking {
                    active.sendMessageAsync(clean).collect { message ->
                        val part = message.toString()
                        answer.append(part)
                        onChunk(part)
                    }
                }
                if (answer.isNotBlank()) appendSavedTurn(clean, answer.toString())
                onComplete()
            } catch (e: Exception) { onError(e.message ?: "AI উত্তর তৈরি করতে পারেনি।") }
        }
    }

    private fun closeEngine() {
        conversation?.let { try { it.close() } catch (_: Exception) { } }
        conversation = null
        engine?.let { try { it.close() } catch (_: Exception) { } }
        engine = null
    }

    fun shutdown() {
        engineExecutor.execute { closeEngine(); engineExecutor.shutdown() }
    }
}
