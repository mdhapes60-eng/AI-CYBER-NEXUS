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
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class OnDeviceAiManager(private val context: Context) {
    companion object {
        const val MODEL_FILE = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val ASSET_PATH = "models/$MODEL_FILE"
        private const val MIN_MODEL_BYTES = 300L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 400L * 1024L * 1024L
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

    fun loadModel(
        onProgress: (Long, Long) -> Unit,
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        engineExecutor.execute {
            try {
                val modelFile = copyBundledModel(onProgress)
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memory = ActivityManager.MemoryInfo()
                manager.getMemoryInfo(memory)
                if (memory.availMem < 1400L * 1024L * 1024L) {
                    throw IllegalStateException("এখন ফোনের খালি RAM কম। অন্য অ্যাপ বন্ধ করে আবার চেষ্টা করো।")
                }
                closeEngine()
                val candidate = Engine(EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    cacheDir = context.cacheDir.absolutePath
                ))
                candidate.initialize()
                engine = candidate
                conversation = candidate.createConversation(ConversationConfig(
                    systemInstruction = Contents.of(
                        "You are CYBER NEXUS OS, a helpful, safe assistant. Reply naturally in Bengali when the user writes Bengali, otherwise use the user's language. Be accurate and concise."
                    ),
                    initialMessages = listOf(
                        Message.user("হ্যালো"),
                        Message.model("হ্যালো! আমি প্রস্তুত।")
                    )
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
                runBlocking {
                    active.sendMessageAsync(clean).collect { message -> onChunk(message.toString()) }
                }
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
