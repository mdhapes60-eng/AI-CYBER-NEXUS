package com.cybernexus.os

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class OnDeviceAiManager(private val context: Context) {
    companion object {
        const val MODEL_FILE = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val MODEL_URL = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val MIN_MODEL_BYTES = 300L * 1024L * 1024L
        private const val MAX_MODEL_BYTES = 400L * 1024L * 1024L
    }

    private val downloadExecutor = Executors.newSingleThreadExecutor()
    private val engineExecutor = Executors.newSingleThreadExecutor()
    private val cancelDownload = AtomicBoolean(false)
    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null

    fun isModelDownloaded(): Boolean {
        val file = File(context.filesDir, MODEL_FILE)
        return file.isFile && file.length() in MIN_MODEL_BYTES..MAX_MODEL_BYTES
    }

    fun downloadModel(onProgress: (Long, Long) -> Unit, onComplete: () -> Unit, onError: (String) -> Unit) {
        if (isModelDownloaded()) { onComplete(); return }
        cancelDownload.set(false)
        downloadExecutor.execute {
            var connection: HttpURLConnection? = null
            val target = File(context.filesDir, MODEL_FILE)
            val partial = File(context.filesDir, "$MODEL_FILE.part")
            try {
                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 30000
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "CyberNexusOS/0.6 on-device model downloader")
                }
                val response = connection.responseCode
                require(response in 200..299) { "মডেল সার্ভার HTTP $response দিয়েছে।" }
                val expected = connection.contentLengthLong
                require(expected in MIN_MODEL_BYTES..MAX_MODEL_BYTES) {
                    "সার্ভার থেকে মডেলের সঠিক আকার পাওয়া যায়নি বা ফাইলের আকার প্রত্যাশিত সীমার বাইরে।"
                }
                val freeBytes = StatFs(context.filesDir.path).availableBytes
                require(freeBytes > expected + 96L * 1024L * 1024L) {
                    "ফোনে পর্যাপ্ত খালি জায়গা নেই। অন্তত ${(expected + 96L * 1024L * 1024L) / (1024L * 1024L)} MB খালি জায়গা প্রয়োজন।"
                }
                partial.delete()
                var received = 0L
                var lastReport = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(partial).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            if (cancelDownload.get()) throw InterruptedException("ডাউনলোড বাতিল করা হয়েছে।")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            if (received - lastReport >= 1024L * 1024L || received == expected) {
                                lastReport = received
                                onProgress(received, expected)
                            }
                        }
                        output.fd.sync()
                    }
                }
                require(received == expected && partial.length() == expected) {
                    "ডাউনলোড অসম্পূর্ণ: $received / $expected bytes। আবার চেষ্টা করো।"
                }
                require(received in MIN_MODEL_BYTES..MAX_MODEL_BYTES) { "মডেল ফাইলের আকার যাচাই করা যায়নি।" }
                if (target.exists()) target.delete()
                require(partial.renameTo(target)) { "মডেল ফাইল নিরাপদে সংরক্ষণ করা যায়নি।" }
                onComplete()
            } catch (e: Exception) {
                partial.delete()
                onError(e.message ?: "মডেল ডাউনলোড ব্যর্থ হয়েছে।")
            } finally { connection?.disconnect() }
        }
    }

    fun cancelModelDownload() { cancelDownload.set(true) }

    fun loadModel(onReady: () -> Unit, onError: (String) -> Unit) {
        engineExecutor.execute {
            try {
                if (!isModelDownloaded()) throw IllegalStateException("আগে মডেলটি ডাউনলোড করো।")
                val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memory = ActivityManager.MemoryInfo()
                manager.getMemoryInfo(memory)
                if (memory.availMem < 1400L * 1024L * 1024L) {
                    throw IllegalStateException("এখন ফোনের খালি RAM কম। অন্য অ্যাপ বন্ধ করে আবার চেষ্টা করো।")
                }
                closeEngine()
                val candidate = Engine(EngineConfig(
                    modelPath = File(context.filesDir, MODEL_FILE).absolutePath,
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
        cancelDownload.set(true)
        downloadExecutor.shutdownNow()
        engineExecutor.execute { closeEngine(); engineExecutor.shutdown() }
    }
}
