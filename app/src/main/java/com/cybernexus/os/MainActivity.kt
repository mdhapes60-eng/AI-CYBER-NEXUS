package com.cybernexus.os

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.net.InetAddress
import java.util.concurrent.Executors
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var aiManager: OnDeviceAiManager
    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        aiManager = OnDeviceAiManager(this)
        window.statusBarColor = android.graphics.Color.rgb(3, 9, 24)
        window.navigationBarColor = android.graphics.Color.rgb(3, 9, 24)
        window.decorView.systemUiVisibility = 0
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val result = engine.setLanguage(Locale("bn", "BD"))
                if (result < TextToSpeech.LANG_AVAILABLE) engine.setLanguage(Locale("bn", "IN"))
                val bengaliVoices = engine.voices?.filter { it.locale.language == "bn" } ?: emptyList()
                val preferredVoice = bengaliVoices.firstOrNull { voice ->
                    Regex("female|woman|fem", RegexOption.IGNORE_CASE).containsMatchIn(voice.name)
                } ?: bengaliVoices.firstOrNull()
                if (preferredVoice != null) engine.voice = preferredVoice
                engine.setSpeechRate(0.96f)
                engine.setPitch(1.08f)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        web.post { web.evaluateJavascript("window.nexusTtsStarted()", null) }
                    }
                    override fun onDone(utteranceId: String?) {
                        web.post { web.evaluateJavascript("window.nexusTtsComplete()", null) }
                    }
                    override fun onError(utteranceId: String?) {
                        web.post { web.evaluateJavascript("window.nexusTtsComplete()", null) }
                    }
                })
            }
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                    if (url == null || url.startsWith("file:///android_asset/")) return false
                    try {
                        val uri = Uri.parse(url)
                        val action = if (uri.scheme == "mailto") Intent.ACTION_SENDTO else Intent.ACTION_VIEW
                        startActivity(Intent(action, uri))
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "লিংক খোলা যায়নি", Toast.LENGTH_SHORT).show()
                    }
                    return true
                }
            }
            addJavascriptInterface(Bridge(), "NexusAndroid")
            loadUrl("file:///android_asset/index.html")
        }
        setContentView(web)
    }

    inner class Bridge {
        @JavascriptInterface fun isAccessibilityEnabled(): Boolean {
            val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val expected = ComponentName(this@MainActivity, NexusAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { ComponentName.unflattenFromString(it)?.flattenToString() == expected }
        }

        @JavascriptInterface fun openAccessibilitySettings() {
            runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Accessibility privacy notice")
                    .setMessage("Accessibility চালু করলে JARVIS কেবল তোমার স্পষ্ট নির্দেশে বর্তমানে দৃশ্যমান screen text পড়তে পারবে। কোনো screen history গোপনে জমা হবে না। Click ও text entry প্রতিবার তোমার confirmation ছাড়া হবে না। চালু করা ঐচ্ছিক।")
                    .setNegativeButton("বাতিল", null)
                    .setPositiveButton("Settings খুলুন") { _, _ ->
                        try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        catch (_: Exception) { Toast.makeText(this@MainActivity, "Accessibility Settings খোলা যায়নি", Toast.LENGTH_SHORT).show() }
                    }
                    .show()
            }
        }

        @JavascriptInterface fun readCurrentScreen() {
            val service = NexusAccessibilityService.instance
            if (service == null) {
                web.post { web.evaluateJavascript("window.nexusScreenRead('[]','Accessibility Service চালু নেই')", null) }
                return
            }
            val payload = service.readVisibleText().toString()
            web.post { web.evaluateJavascript("window.nexusScreenRead(" + JSONObject.quote(payload) + ",'')", null) }
        }

        @JavascriptInterface fun clickScreenItem(label: String) {
            val clean = label.trim().take(100)
            if (clean.isBlank()) return
            runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Confirm screen action")
                    .setMessage("বর্তমান অ্যাপে “$clean” লেখা/বোতামে Tap করবে?")
                    .setNegativeButton("না", null)
                    .setPositiveButton("হ্যাঁ, Tap করো") { _, _ ->
                        val ok = NexusAccessibilityService.instance?.clickByLabel(clean) == true
                        web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote(if (ok) "Tap সম্পন্ন হয়েছে" else "দৃশ্যমান Tap target পাওয়া যায়নি") + ")", null)
                    }
                    .show()
            }
        }

        @JavascriptInterface fun typeInFocusedField(value: String) {
            val clean = value.take(2000)
            runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Confirm text entry")
                    .setMessage("বর্তমান অ্যাপের নির্বাচিত input field-এ এই লেখা বসাবে?\\n\\n" + clean.take(350))
                    .setNegativeButton("বাতিল", null)
                    .setPositiveButton("লিখে দাও") { _, _ ->
                        val service = NexusAccessibilityService.instance
                        val accepted = service?.setFocusedText(clean) == true
                        web.postDelayed({
                            val verified = accepted && (NexusAccessibilityService.instance?.verifyVisibleText(clean) == true)
                            val message = when {
                                verified -> "লেখা বসানো ও দৃশ্যমান input-এ যাচাই হয়েছে; Send করা হয়নি"
                                accepted -> "লেখা বসানোর নির্দেশ গৃহীত, কিন্তু স্ক্রিনে যাচাই করা যায়নি; Send করা হয়নি"
                                else -> "নির্বাচিত input field পাওয়া যায়নি; কোনো লেখা বসানো হয়নি"
                            }
                            web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote(message) + ")", null)
                        }, 350L)
                    }
                    .show()
            }
        }

        @JavascriptInterface fun scrollScreen(forward: Boolean) {
            val ok = NexusAccessibilityService.instance?.scroll(forward) == true
            web.post { web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote(if (ok) "স্ক্রল করা হয়েছে" else "স্ক্রলযোগ্য অংশ পাওয়া যায়নি") + ")", null) }
        }

        @JavascriptInterface fun performGlobalAction(action: String) {
            val ok = NexusAccessibilityService.instance?.global(action) == true
            web.post { web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote(if (ok) "ফোনের নির্দেশ সম্পন্ন" else "Accessibility Service চালু নেই বা কাজটি সম্ভব হয়নি") + ")", null) }
        }

        @JavascriptInterface fun openInstalledApp(appName: String) {
            val query = appName.trim().lowercase(Locale.ROOT).take(80)
            if (query.isBlank()) return
            runOnUiThread {
                try {
                    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val matches = packageManager.queryIntentActivities(launcher, 0)
                    val target = matches.firstOrNull { info ->
                        val label = info.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
                        info.activityInfo.packageName != packageName && label.contains(query)
                    }
                    if (target == null) {
                        web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote("ইনস্টল করা অ্যাপ পাওয়া যায়নি: " + query) + ")", null)
                    } else {
                        val launch = packageManager.getLaunchIntentForPackage(target.activityInfo.packageName)
                        if (launch != null) {
                            startActivity(launch)
                            web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote(target.loadLabel(packageManager).toString() + " খুলছি") + ")", null)
                        }
                    }
                } catch (e: Exception) {
                    web.evaluateJavascript("window.nexusActionResult(" + JSONObject.quote("অ্যাপ খোলা যায়নি: " + (e.message ?: "unknown error")) + ")", null)
                }
            }
        }

        @JavascriptInterface fun getAiDeviceProfile(): String {
            val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            return JSONObject()
                .put("sdk", Build.VERSION.SDK_INT)
                .put("android", Build.VERSION.RELEASE ?: "Unknown")
                .put("totalRamMb", memory.totalMem / (1024 * 1024))
                .put("availableRamMb", memory.availMem / (1024 * 1024))
                .put("lowMemory", memory.lowMemory)
                .put("abis", org.json.JSONArray(Build.SUPPORTED_ABIS.toList()))
                .toString()
        }

        @JavascriptInterface fun startVoice() { runOnUiThread { beginSpeech() } }

        @JavascriptInterface fun stopVoice() {
            runOnUiThread {
                speech?.cancel()
                tts?.stop()
                web.evaluateJavascript("window.nexusConversationStopped()", null)
            }
        }

        @JavascriptInterface fun speak(text: String) {
            runOnUiThread {
                if (text.isNotBlank()) {
                    val mode = getSharedPreferences("jarvis_personality", MODE_PRIVATE).getString("mode", "friendly") ?: "friendly"
                    val voice = when (mode) {
                        "romantic" -> 1.02f to 0.92f
                        "angry" -> 1.18f to 1.02f
                        "funny" -> 1.14f to 1.04f
                        "story" -> 0.98f to 0.90f
                        "calm" -> 1.00f to 0.92f
                        "developer" -> 1.00f to 0.98f
                        else -> 1.08f to 0.96f
                    }
                    tts?.setPitch(voice.first)
                    tts?.setSpeechRate(voice.second)
                    tts?.speak(text.take(3000), TextToSpeech.QUEUE_FLUSH, null, "nexus-tts")
                }
            }
        }

        @JavascriptInterface fun setPersonalityMode(mode: String) {
            val allowed = setOf("friendly", "romantic", "angry", "funny", "story", "calm", "developer")
            if (mode in allowed) getSharedPreferences("jarvis_personality", MODE_PRIVATE).edit().putString("mode", mode).apply()
        }

        @JavascriptInterface fun getPersonalityMode(): String =
            getSharedPreferences("jarvis_personality", MODE_PRIVATE).getString("mode", "friendly") ?: "friendly"

        @JavascriptInterface fun saveMemory(fact: String) {
            val clean = fact.trim().take(500)
            if (clean.length < 3) {
                web.post { web.evaluateJavascript("window.nexusMemorySaved(false,'খুব ছোট তথ্য সংরক্ষণ করা হয়নি')", null) }
                return
            }
            val sensitive = Regex("(?i)(password|passcode|one.?time.?password|\\botp\\b|api.?key|secret|access.?token|\\bpin\\b|পাসওয়ার্ড|ওটিপি|গোপন কোড)")
            if (sensitive.containsMatchIn(clean)) {
                web.post { web.evaluateJavascript("window.nexusMemorySaved(false,'পাসওয়ার্ড, OTP বা গোপন কোড Memory-তে রাখা যাবে না')", null) }
                return
            }
            val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
            val old = try { org.json.JSONArray(prefs.getString("facts", "[]")) } catch (_: Exception) { org.json.JSONArray() }
            val item = JSONObject().put("id", System.currentTimeMillis().toString())
                .put("fact", clean).put("createdAt", System.currentTimeMillis())
            val updated = org.json.JSONArray()
            updated.put(item)
            for (i in 0 until old.length()) {
                val existing = old.optJSONObject(i) ?: continue
                if (!existing.optString("fact").equals(clean, true) && updated.length() < 200) updated.put(existing)
            }
            prefs.edit().putString("facts", updated.toString()).apply()
            web.post { web.evaluateJavascript("window.nexusMemorySaved(true,'তথ্যটি এই ফোনে JARVIS Memory-তে সংরক্ষিত হয়েছে')", null) }
        }

        @JavascriptInterface fun getMemories(): String {
            val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
            return prefs.getString("facts", "[]") ?: "[]"
        }

        @JavascriptInterface fun clearConversationHistory() {
            runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Clear local AI conversation history?")
                    .setMessage("এই ফোনে সংরক্ষিত সাম্প্রতিক AI কথোপকথন মুছে যাবে। Long-Term Memory ও Vault Notes মুছবে না।")
                    .setNegativeButton("বাতিল", null)
                    .setPositiveButton("মুছে ফেলো") { _, _ ->
                        aiManager.clearConversationHistory()
                        web.evaluateJavascript("window.nexusChatHistoryCleared()", null)
                    }
                    .show()
            }
        }

        @JavascriptInterface fun deleteMemory(id: String) {
            val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
            val old = try { org.json.JSONArray(prefs.getString("facts", "[]")) } catch (_: Exception) { org.json.JSONArray() }
            val updated = org.json.JSONArray()
            for (i in 0 until old.length()) {
                val item = old.optJSONObject(i) ?: continue
                if (item.optString("id") != id) updated.put(item)
            }
            prefs.edit().putString("facts", updated.toString()).apply()
            web.post { web.evaluateJavascript("window.nexusMemoryDeleted()", null) }
        }

        @JavascriptInterface fun scheduleReminder(title: String, triggerAtMillis: Long): Boolean {
            if (title.isBlank() || triggerAtMillis <= System.currentTimeMillis() + 5000L) return false
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42) }
                return false
            }
            val id = "jarvis-" + System.currentTimeMillis().toString()
            JarvisReminderScheduler.schedule(this@MainActivity, id, title, triggerAtMillis)
            return true
        }

        @JavascriptInterface fun getReminders(): String = JarvisReminderScheduler.all(this@MainActivity)

        @JavascriptInterface fun cancelReminder(id: String) {
            JarvisReminderScheduler.cancel(this@MainActivity, id)
            web.post { web.evaluateJavascript("window.nexusRemindersChanged()", null) }
        }

        @JavascriptInterface fun getDeviceInfo(): String {
            val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val network = when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
            return JSONObject().put("model", Build.MANUFACTURER + " " + Build.MODEL)
                .put("android", Build.VERSION.RELEASE ?: "Unknown")
                .put("sdk", Build.VERSION.SDK_INT)
                .put("battery", percent)
                .put("charging", charging)
                .put("network", network)
                .toString()
        }

        @JavascriptInterface fun openSystem(which: String) {
            runOnUiThread {
                try {
                    val intent = when (which) {
                        "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
                        "app" -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        else -> Intent(Settings.ACTION_SETTINGS)
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "এই Settings screen খোলা যায়নি", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface fun openPhoneAction(kind: String, value: String) {
            runOnUiThread {
                val isDial = kind == "dial"
                if (!isDial && kind != "sms") {
                    Toast.makeText(this@MainActivity, "অনুমোদিত phone action নয়", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val title = if (isDial) "Dialer খুলবে?" else "SMS draft খুলবে?"
                val message = if (isDial)
                    "$value নম্বরটি Dialer-এ দেখানো হবে। কল নিজে থেকে করা হবে না।"
                else "$value নম্বরে Messaging app-এ খসড়া খুলবে। বার্তা নিজে থেকে পাঠানো হবে না।"
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(title)
                    .setMessage(message)
                    .setNegativeButton("বাতিল", null)
                    .setPositiveButton("চালিয়ে যাও") { _, _ ->
                        try {
                            val intent = if (isDial)
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(value)))
                            else Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(value)))
                            startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(this@MainActivity, "এই কাজটি খোলা যায়নি", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .show()
            }
        }

        @JavascriptInterface fun lookupDomain(host: String) {
            val clean = host.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/")
            if (!clean.matches(Regex("^[a-z0-9.-]{1,253}$")) || clean.contains("..")) {
                web.post { web.evaluateJavascript("window.nexusDomainResult('অবৈধ ডোমেইন নাম')", null) }
                return
            }
            io.execute {
                val result = try {
                    InetAddress.getAllByName(clean).take(8).joinToString(", ") { it.hostAddress ?: "" }
                } catch (_: Exception) { "DNS lookup ব্যর্থ; ডোমেইন পাওয়া যায়নি বা নেটওয়ার্ক নেই।" }
                val quoted = JSONObject.quote(result)
                web.post { web.evaluateJavascript("window.nexusDomainResult($quoted)", null) }
            }
        }

        @JavascriptInterface fun inspectHttpsHeaders(input: String) {
            val raw = input.trim()
            io.execute {
                val payload = JSONObject()
                var connection: HttpURLConnection? = null
                try {
                    val target = if (raw.startsWith("https://", true)) raw else "https://$raw"
                    val parsed = URL(target)
                    require(parsed.protocol.equals("https", true) && parsed.userInfo == null &&
                        (parsed.port == -1 || parsed.port == 443) && parsed.host.contains(".")) {
                        "শুধু public HTTPS domain-এর standard port 443 ব্যবহার করো।"
                    }
                    val addresses = InetAddress.getAllByName(parsed.host)
                    require(addresses.isNotEmpty() && addresses.none {
                        it.isAnyLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress ||
                        it.isSiteLocalAddress || it.isMulticastAddress
                    }) { "Private বা local network target অনুমোদিত নয়।" }
                    val conn = (parsed.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000
                        readTimeout = 7000
                        requestMethod = "HEAD"
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", "CyberNexusOS/0.5")
                    }
                    connection = conn
                    val code = conn.responseCode
                    val names = listOf("strict-transport-security", "content-security-policy",
                        "x-content-type-options", "x-frame-options", "referrer-policy",
                        "permissions-policy")
                    val headers = JSONObject()
                    names.forEach { name -> headers.put(name, conn.getHeaderField(name) ?: JSONObject.NULL) }
                    payload.put("ok", true).put("status", code).put("headers", headers)
                        .put("url", parsed.protocol + "://" + parsed.host)
                } catch (e: Exception) {
                    payload.put("ok", false).put("error", e.message ?: "HTTPS header check ব্যর্থ হয়েছে")
                } finally { connection?.disconnect() }
                val quoted = JSONObject.quote(payload.toString())
                web.post { web.evaluateJavascript("window.nexusHeaderAuditResult($quoted)", null) }
            }
        }

        @JavascriptInterface fun loadIntelFeed() {
            io.execute {
                val items = org.json.JSONArray()
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL("https://www.cisa.gov/cybersecurity-advisories/all.xml").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
                        setRequestProperty("User-Agent", "CyberNexusOS/0.6 (public CISA feed reader)")
                    }
                    val response = connection.responseCode
                    require(response in 200..299) { "CISA feed HTTP status: $response" }
                    require(connection.contentLength <= 0 || connection.contentLength <= 3 * 1024 * 1024) {
                        "CISA feed response exceeded the 3 MB safety limit."
                    }
                    connection.inputStream.use { stream ->
                        val parser = Xml.newPullParser()
                        parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false)
                        parser.setInput(stream, "UTF-8")
                        var event = parser.eventType
                        var inItem = false
                        var title = ""
                        var link = ""
                        var date = ""
                        while (event != XmlPullParser.END_DOCUMENT && items.length() < 15) {
                            when (event) {
                                XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                                    "item", "entry" -> { inItem = true; title = ""; link = ""; date = "" }
                                    "title" -> if (inItem) title = parser.nextText().trim()
                                    "link" -> if (inItem) {
                                        val href = parser.getAttributeValue(null, "href")
                                        link = (href ?: parser.nextText()).trim()
                                    }
                                    "pubdate", "published", "updated" -> if (inItem) date = parser.nextText().trim()
                                }
                                XmlPullParser.END_TAG -> if (parser.name.equals("item", true) || parser.name.equals("entry", true)) {
                                    if (title.isNotBlank()) items.put(JSONObject().put("title", title).put("link", link).put("date", date))
                                    inItem = false
                                }
                            }
                            event = parser.next()
                        }
                    }
                } catch (_: Exception) { }
                finally { connection?.disconnect() }
                val safeItems = org.json.JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val link = item.optString("link")
                    if (link.startsWith("https://www.cisa.gov/")) safeItems.put(item)
                }
                val payload = JSONObject().put("items", safeItems).put("source", "CISA")
                    .put("ok", safeItems.length() > 0)
                    .put("error", if (safeItems.length() > 0) JSONObject.NULL else "Feed unavailable, empty, or returned no verified CISA links.")
                web.post { web.evaluateJavascript("window.nexusIntelResult(" + JSONObject.quote(payload.toString()) + ")", null) }
            }
        }

        @JavascriptInterface fun isOnDeviceModelDownloaded(): Boolean = aiManager.isModelDownloaded()

        @JavascriptInterface fun loadOnDeviceModel() {
            web.post { web.evaluateJavascript("window.nexusModelStatus('APK থেকে মডেল প্রস্তুত করা হচ্ছে…')", null) }
            aiManager.loadModel(
                onProgress = { copied, _ ->
                    web.post { web.evaluateJavascript("window.nexusModelProgress($copied,-1)", null) }
                },
                onReady = { web.post { web.evaluateJavascript("window.nexusModelReady()", null) } },
                onError = { error ->
                    web.post { web.evaluateJavascript("window.nexusModelError(" + JSONObject.quote(error) + ")", null) }
                }
            )
        }

        @JavascriptInterface fun sendOnDevicePrompt(prompt: String) {
            val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
            val facts = try { org.json.JSONArray(prefs.getString("facts", "[]")) } catch (_: Exception) { org.json.JSONArray() }
            val memoryLines = mutableListOf<String>()
            for (i in 0 until minOf(facts.length(), 20)) {
                val fact = facts.optJSONObject(i)?.optString("fact").orEmpty()
                if (fact.isNotBlank()) memoryLines.add("- " + fact)
            }
            val mode = getSharedPreferences("jarvis_personality", MODE_PRIVATE).getString("mode", "friendly") ?: "friendly"
            val style = when (mode) {
                "romantic" -> "Use gentle, affectionate, respectful romantic-roleplay wording; do not claim to be human or to have real feelings."
                "angry" -> "Use a firm, energetic, dramatic tone without insults, threats, or abuse."
                "funny" -> "Use light, friendly humor where appropriate."
                "story" -> "Use immersive, expressive storytelling with natural pacing and rich detail."
                "calm" -> "Use calm, patient, reassuring wording."
                "developer" -> "Use precise technical explanations, steps, and code-oriented reasoning."
                else -> "Use a warm, friendly, natural conversational style."
            }
            val memoryContext = if (memoryLines.isEmpty()) "" else
                "User-approved memory facts (may be outdated; ask if uncertain):\\n" + memoryLines.joinToString("\\n") + "\\n"
            val enrichedPrompt = "Conversation style: " + style + "\\n" + memoryContext + "\\nCurrent user message: " + prompt
            aiManager.sendMessage(
                enrichedPrompt,
                onChunk = { chunk ->
                    web.post { web.evaluateJavascript("window.nexusModelChunk(" + JSONObject.quote(chunk) + ")", null) }
                },
                onComplete = { web.post { web.evaluateJavascript("window.nexusModelComplete()", null) } },
                onError = { error ->
                    web.post { web.evaluateJavascript("window.nexusModelError(" + JSONObject.quote(error) + ")", null) }
                }
            )
        }

        @JavascriptInterface fun showMessage(message: String) {
            runOnUiThread { Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show() }
        }
    }

    private fun beginSpeech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            web.evaluateJavascript("window.nexusVoiceResult('এই ডিভাইসে Speech Recognition পাওয়া যায়নি')", null)
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        tts?.stop()
        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this)
        speech?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { web.evaluateJavascript("window.nexusListening(true)", null) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { web.evaluateJavascript("window.nexusListening(false)", null) }
            override fun onError(error: Int) {
                web.evaluateJavascript("window.nexusListening(false);window.nexusVoiceError(" + error + ")", null)
            }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                val safe = JSONObject.quote(spoken)
                web.evaluateJavascript("window.nexusListening(false);window.nexusVoiceResult($safe)", null)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) web.evaluateJavascript("window.nexusVoicePartial(" + JSONObject.quote(partial) + ")", null)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speech?.startListening(intent)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) beginSpeech()
        if (requestCode == 42) web.evaluateJavascript("window.nexusNotificationPermission(" + (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) + ")", null)
    }

    override fun onDestroy() {
        speech?.destroy()
        aiManager.shutdown()
        tts?.stop()
        tts?.shutdown()
        io.shutdownNow()
        web.destroy()
        super.onDestroy()
    }
}