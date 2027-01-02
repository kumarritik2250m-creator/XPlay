package com.xplay.media.config

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

@Keep
data class RemoteQuickBrowseSite(
    val id: String,
    val label: String,
    val url: String,
)

@Keep
data class RemoteBrowserConfig(
    val enableYoutubeAdSkip: Boolean = true,
    val enableWebPip: Boolean = true,
    val userAgentStripWv: Boolean = true,
    val metaStripWvAndVersion: Boolean = true,
    val youtubeAdBlockHosts: List<String> = DEFAULT_YOUTUBE_AD_BLOCK_HOSTS,
    val youtubeCustomCss: String = "",
    val youtubePipCss: String = "",
    val youtubeAdSkipJs: String = "",
    val downloadableUrlPatterns: List<String> = DEFAULT_DOWNLOADABLE_URL_PATTERNS,
    val hybridEnabled: Boolean = true,
    val hybridClientHints: String = "",
    val sponsorBlockEnabled: Boolean = true,
) {
    companion object {
        val DEFAULT_YOUTUBE_AD_BLOCK_HOSTS = listOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
        )

        val DEFAULT_DOWNLOADABLE_URL_PATTERNS = listOf(
            """^https?://youtu\.be/.+""",
            """^https?://([a-z0-9-]+\.)?youtube\.com/(watch|shorts/|live/)""",
            """^https?://fb\.watch/.+""",
            """^https?://([a-z0-9-]+\.)?facebook\.com/(reel/|reels/|watch|videos/|.*/videos/|share/r/|share/v/)""",
            """^https?://([a-z0-9-]+\.)?instagram\.com/(reel/|reels/|p/|tv/)""",
        )
    }
}

@Keep
data class RemoteUiConfig(
    val announcementBannerText: String = "",
    val accentColorHex: String = "#E50914",
    val quickBrowseSites: List<RemoteQuickBrowseSite> = DEFAULT_QUICK_BROWSE_SITES,
) {
    companion object {
        val DEFAULT_QUICK_BROWSE_SITES = listOf(
            RemoteQuickBrowseSite(id = "youtube", label = "YouTube", url = "https://m.youtube.com"),
            RemoteQuickBrowseSite(id = "facebook", label = "Facebook", url = "https://m.facebook.com"),
            RemoteQuickBrowseSite(id = "instagram", label = "Instagram", url = "https://www.instagram.com"),
        )
    }
}

@Keep
data class RemoteAppConfig(
    val configVersion: Int = 1,
    val browser: RemoteBrowserConfig = RemoteBrowserConfig(),
    val ui: RemoteUiConfig = RemoteUiConfig(),
)

/**
 * Offline-first Remote Config manager for XPlay.
 * Serves cached SharedPreferences JSON (or safe hardcoded defaults) immediately on startup,
 * and fetches the latest remote config asynchronously on Dispatchers.IO with 4s timeouts.
 */
class RemoteConfigManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshStarted = AtomicBoolean(false)

    private val _config = MutableStateFlow(loadCachedOrDefault())
    val config: StateFlow<RemoteAppConfig> = _config.asStateFlow()

    init {
        activeConfig = _config.value
    }

    /**
     * Fetches remote config once per app process off the main thread.
     * Failures are silently swallowed so offline usage always keeps cached/default config.
     */
    fun refreshOnceAsync() {
        if (!refreshStarted.compareAndSet(false, true)) return
        scope.launch {
            fetchAndPersist()
        }
    }

    private fun loadCachedOrDefault(): RemoteAppConfig {
        val cached = prefs.getString(KEY_CACHED_JSON, null) ?: return RemoteAppConfig()
        return runCatching { parseConfig(cached) }.getOrElse {
            Log.w(TAG, "Cached remote config invalid, using defaults", it)
            RemoteAppConfig()
        }
    }

    private fun fetchAndPersist() {
        var conn: HttpURLConnection? = null
        runCatching {
            val url = URL(CONFIG_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            val code = conn!!.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "Remote config fetch returned HTTP $code")
                return@runCatching
            }
            val body = conn!!.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank() || body.length > MAX_PAYLOAD_BYTES) return@runCatching
            val parsed = parseConfig(body)
            prefs.edit().putString(KEY_CACHED_JSON, body).apply()
            _config.value = parsed
            activeConfig = parsed
        }.onFailure { err ->
            Log.w(TAG, "Remote config fetch skipped: ${err.message}")
        }
        runCatching { conn?.disconnect() }
    }

    private fun parseConfig(rawJson: String): RemoteAppConfig {
        val root = JSONObject(rawJson)
        val version = root.optInt("configVersion", 1).coerceAtLeast(1)

        val browserObj = root.optJSONObject("browser")
        val browser = if (browserObj != null) {
            val hosts = parseStringList(
                browserObj.optJSONArray("youtubeAdBlockHosts"),
                RemoteBrowserConfig.DEFAULT_YOUTUBE_AD_BLOCK_HOSTS,
            ).map { it.trim().lowercase() }
                .filter { it.isNotEmpty() && !FORBIDDEN_BLOCK_HOSTS.any { bad -> it == bad || it.endsWith(".$bad") } }
                .ifEmpty { RemoteBrowserConfig.DEFAULT_YOUTUBE_AD_BLOCK_HOSTS }

            val patterns = parseStringList(
                browserObj.optJSONArray("downloadableUrlPatterns"),
                RemoteBrowserConfig.DEFAULT_DOWNLOADABLE_URL_PATTERNS,
            ).filter { pat ->
                pat.isNotBlank() && runCatching { Regex(pat, RegexOption.IGNORE_CASE) }.isSuccess
            }.ifEmpty { RemoteBrowserConfig.DEFAULT_DOWNLOADABLE_URL_PATTERNS }

            RemoteBrowserConfig(
                enableYoutubeAdSkip = browserObj.optBoolean("enableYoutubeAdSkip", true),
                enableWebPip = browserObj.optBoolean("enableWebPip", true),
                userAgentStripWv = browserObj.optBoolean("userAgentStripWv", true),
                metaStripWvAndVersion = browserObj.optBoolean("metaStripWvAndVersion", true),
                youtubeAdBlockHosts = hosts,
                youtubeCustomCss = browserObj.optString("youtubeCustomCss", "").take(MAX_SCRIPT_CHARS),
                youtubePipCss = browserObj.optString("youtubePipCss", "").take(MAX_SCRIPT_CHARS),
                youtubeAdSkipJs = browserObj.optString("youtubeAdSkipJs", "").take(MAX_SCRIPT_CHARS),
                downloadableUrlPatterns = patterns,
                hybridEnabled = browserObj.optBoolean("hybridEnabled", true),
                hybridClientHints = browserObj.optString("hybridClientHints", "").trim().take(256),
                sponsorBlockEnabled = browserObj.optBoolean("sponsorBlockEnabled", true),
            )
        } else {
            RemoteBrowserConfig()
        }

        val uiObj = root.optJSONObject("ui")
        val ui = if (uiObj != null) {
            val sites = parseQuickBrowseSites(uiObj.optJSONArray("quickBrowseSites"))
                .ifEmpty { RemoteUiConfig.DEFAULT_QUICK_BROWSE_SITES }
            val accent = uiObj.optString("accentColorHex", "#E50914")
                .trim()
                .takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#E50914"
            RemoteUiConfig(
                announcementBannerText = uiObj.optString("announcementBannerText", "").trim().take(240),
                accentColorHex = accent,
                quickBrowseSites = sites,
            )
        } else {
            RemoteUiConfig()
        }

        return RemoteAppConfig(
            configVersion = version,
            browser = browser,
            ui = ui,
        )
    }

    private fun parseStringList(arr: JSONArray?, fallback: List<String>): List<String> {
        if (arr == null) return fallback
        val result = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "").trim()
            if (v.isNotEmpty()) result.add(v)
        }
        return if (result.isEmpty()) fallback else result
    }

    private fun parseQuickBrowseSites(arr: JSONArray?): List<RemoteQuickBrowseSite> {
        if (arr == null) return emptyList()
        val result = ArrayList<RemoteQuickBrowseSite>()
        for (i in 0 until arr.length().coerceAtMost(4)) {
            val obj = arr.optJSONObject(i) ?: continue
            val label = obj.optString("label", "").trim()
            val url = obj.optString("url", "").trim()
            if (label.isEmpty() || (!url.startsWith("https://", true) && !url.startsWith("http://", true))) {
                continue
            }
            val id = obj.optString("id", label.lowercase()).trim().ifEmpty { label.lowercase() }
            result.add(RemoteQuickBrowseSite(id = id, label = label, url = url))
        }
        return result
    }

    companion object {
        private const val TAG = "XPlayRemoteConfig"
        private const val PREFS_NAME = "xplay_remote_config"
        private const val KEY_CACHED_JSON = "cached_config_json"
        private const val CONFIG_URL =
            "https://raw.githubusercontent.com/kumarritik2250m-creator/XPlay/main/remote/xplay-config.json"
        private const val TIMEOUT_MS = 4_000
        private const val MAX_PAYLOAD_BYTES = 256 * 1024
        private const val MAX_SCRIPT_CHARS = 32 * 1024
        private val HEX_COLOR_REGEX = Regex("""^#[0-9a-fA-F]{6}$""")
        private val FORBIDDEN_BLOCK_HOSTS = listOf(
            "googlevideo.com",
            "ytimg.com",
            "youtube.com",
            "youtu.be",
            "facebook.com",
            "m.facebook.com",
            "web.facebook.com",
            "fbcdn.net",
            "fbsbx.com",
            "instagram.com",
            "cdninstagram.com",
            "static.cdninstagram.com",
            "meta.com",
        )

        @Volatile
        var activeConfig: RemoteAppConfig = RemoteAppConfig()
            private set
    }
}
