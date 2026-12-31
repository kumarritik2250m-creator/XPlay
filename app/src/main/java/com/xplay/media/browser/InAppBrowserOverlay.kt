package com.xplay.media.browser

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.XPlayThemeValues
import java.io.ByteArrayInputStream
import java.util.Locale

private val BrowserBaseColor = Color(0xFF121316)
private val BrowserBarColor = Color(0xFF1C1D23)
private val BrowserShieldGreen = Color(0xFF22C55E)
private val BrowserDownloadMaroon = Color(0xFF7F1D1D)

private val AD_BLOCK_HOSTS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.com",
)

private val AD_BLOCK_URL_SUBSTRINGS = listOf(
    "youtube.com/pagead/",
    "youtube.com/api/stats/ads",
)

private const val YOUTUBE_AD_CLEANER_JS = """
(function() {
  if (window.__xplayAdCleanerInstalled) return;
  window.__xplayAdCleanerInstalled = true;

  var styleId = '__xplay_yt_ad_style';
  function injectStyle() {
    if (document.getElementById(styleId) || !document.head) return;
    var s = document.createElement('style');
    s.id = styleId;
    s.textContent = [
      'ytm-promoted-sparkles-web-renderer',
      'ytm-promoted-video-renderer',
      'ytm-ad-slot-renderer',
      'ytm-companion-slot-renderer',
      'ytm-banner-promo-renderer',
      'ytm-statement-banner-renderer',
      'ytm-in-feed-ad-layout-renderer',
      '.ytp-ad-overlay-container',
      '.ytp-ad-message-container',
      '.video-ads',
      '#masthead-ad'
    ].join(',') + '{display:none!important;visibility:hidden!important;height:0!important;}';
    document.head.appendChild(s);
  }

  var prevMuted = null;
  var speedingAd = false;

  function sweepAds() {
    injectStyle();
    var skipSelectors = [
      '.ytp-ad-skip-button',
      '.ytp-ad-skip-button-modern',
      '.ytp-skip-ad-button',
      '.ytp-ad-overlay-close-button'
    ];
    for (var i = 0; i < skipSelectors.length; i++) {
      var btn = document.querySelector(skipSelectors[i]);
      if (btn && btn.offsetParent !== null) {
        try { btn.click(); } catch (e) {}
      }
    }
    var player = document.querySelector('#movie_player, .html5-video-player');
    var video = document.querySelector('video');
    var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
    if (video && isAd) {
      if (!speedingAd) {
        prevMuted = video.muted;
        speedingAd = true;
      }
      video.muted = true;
      video.playbackRate = 16;
      if (isFinite(video.duration) && video.duration > 0 && video.currentTime < video.duration - 0.1) {
        video.currentTime = video.duration;
      }
    } else if (video && speedingAd) {
      video.playbackRate = 1;
      if (prevMuted !== null) video.muted = prevMuted;
      prevMuted = null;
      speedingAd = false;
    }
  }

  sweepAds();
  setInterval(sweepAds, 500);
  if (document.documentElement) {
    new MutationObserver(sweepAds).observe(document.documentElement, { childList: true, subtree: true });
  }
})();
"""

private const val YOUTUBE_BG_PLAY_JS = """
(function() {
  if (window.__xplayBgPlayInstalled) return;
  window.__xplayBgPlayInstalled = true;

  try {
    Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
    Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
    Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
    Object.defineProperty(document, 'webkitVisibilityState', { get: function() { return 'visible'; }, configurable: true });
  } catch (e) {}

  var blockEvent = function(e) {
    e.stopImmediatePropagation();
  };
  document.addEventListener('visibilitychange', blockEvent, true);
  document.addEventListener('webkitvisibilitychange', blockEvent, true);
  window.addEventListener('pagehide', blockEvent, true);

  function notify(playing) {
    try {
      if (window.XPlayBridge && window.XPlayBridge.onPlaybackChanged) {
        var title = (document.title || 'YouTube').replace(/\s*-\s*YouTube$/i, '').trim();
        window.XPlayBridge.onPlaybackChanged(!!playing, title || 'YouTube');
      }
    } catch (e) {}
  }

  function hookVideo(v) {
    if (!v || v.__xplayHooked) return;
    v.__xplayHooked = true;
    v.addEventListener('play', function() { notify(true); });
    v.addEventListener('playing', function() { notify(true); });
    v.addEventListener('pause', function() { notify(false); });
    v.addEventListener('ended', function() { notify(false); });
  }

  function scanVideos() {
    var vids = document.querySelectorAll('video');
    for (var i = 0; i < vids.length; i++) hookVideo(vids[i]);
  }

  scanVideos();
  setInterval(scanVideos, 1200);
})();
"""

internal fun isYouTubeUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { Uri.parse(url).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
    return host == "youtube.com" ||
        host.endsWith(".youtube.com") ||
        host == "youtu.be"
}

private fun isBlockedYouTubeAdUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.US)
    if (AD_BLOCK_URL_SUBSTRINGS.any { lower.contains(it) }) return true
    val host = runCatching { Uri.parse(lower).host }.getOrNull().orEmpty()
    if (host.isEmpty()) return false
    return AD_BLOCK_HOSTS.any { domain -> host == domain || host.endsWith(".$domain") }
}

private fun displayHost(url: String): String {
    return runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url
}

/**
 * Custom WebView subclass that keeps Chromium media decoders alive when the
 * window becomes hidden (screen off / app minimized) while on YouTube.
 */
private class BackgroundAudioWebView(context: Context) : WebView(context) {
    @Volatile
    var keepPlayingInBackground: Boolean = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepPlayingInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}

private class XPlayWebJsBridge(
    private val appContext: Context,
) {
    @JavascriptInterface
    fun onPlaybackChanged(playing: Boolean, title: String?) {
        WebMediaBridge.onPlaybackEvent(appContext, playing, title)
    }
}

/**
 * Full-screen in-app dark WebView overlay for Quick-Browse sites (YouTube, Facebook, Instagram)
 * with YouTube ad filtering, background YouTube audio playback, and a floating Download pill.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun InAppBrowserOverlay(
    initialUrl: String,
    onDismiss: () -> Unit,
    onDownloadUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val accent = XPlayThemeValues.tokens.accent

    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var pageTitle by remember(initialUrl) { mutableStateOf(displayHost(initialUrl)) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<BackgroundAudioWebView?>(null) }

    // Keep thread-safe copy of active page URL for shouldInterceptRequest (background thread)
    val pageUrlHolder = remember { arrayOf(initialUrl) }
    val isCurrentYouTube = remember(currentUrl) { isYouTubeUrl(currentUrl) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(isCurrentYouTube) {
        webViewRef?.keepPlayingInBackground = isCurrentYouTube
        WebMediaBridge.updateYouTubeFlag(isCurrentYouTube)
        if (isCurrentYouTube && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (!isCurrentYouTube) {
            WebMediaPlaybackService.stop(appContext)
        }
    }

    fun handleBackOrClose() {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    BackHandler(onBack = { handleBackOrClose() })

    // Manage WebView lifecycle without pausing YouTube media when minimized / screen off
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (isYouTubeUrl(pageUrlHolder[0])) {
                        WebMediaPlaybackService.onHostPaused(appContext)
                    } else {
                        wv.onPause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    WebMediaPlaybackService.onHostResumed()
                    wv.onResume()
                    if (isYouTubeUrl(pageUrlHolder[0])) {
                        wv.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                        wv.evaluateJavascript(YOUTUBE_AD_CLEANER_JS, null)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Properly clean up WebView and background service when browser overlay closes
    DisposableEffect(Unit) {
        onDispose {
            WebMediaPlaybackService.stop(appContext)
            webViewRef?.let { wv ->
                WebMediaBridge.detach(wv)
                runCatching {
                    wv.keepPlayingInBackground = false
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.onPause()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrowserBaseColor)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Dark Matte Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(BrowserBarColor)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { handleBackOrClose() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                ) {
                    Text(
                        text = pageTitle.ifBlank { displayHost(currentUrl) },
                        color = PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = appFont,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isCurrentYouTube) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Ad blocking active",
                                tint = BrowserShieldGreen,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = displayHost(currentUrl),
                            color = TextMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = appFont,
                        )
                    }
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reload page",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(21.dp),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close browser",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = BrowserBarColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            } else {
                HorizontalDivider(thickness = 1.dp, color = MatteHairline)
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    BackgroundAudioWebView(ctx).apply {
                        keepPlayingInBackground = isYouTubeUrl(initialUrl)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false

                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        addJavascriptInterface(XPlayWebJsBridge(appContext), "XPlayBridge")

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                val cleaned = title?.trim()
                                if (!cleaned.isNullOrEmpty()) {
                                    pageTitle = cleaned
                                    if (isYouTubeUrl(pageUrlHolder[0])) {
                                        val ytTitle = cleaned.replace(Regex("\\s*-\\s*YouTube$", RegexOption.IGNORE_CASE), "").trim()
                                        WebMediaBridge.currentTitle.value = ytTitle.ifEmpty { "YouTube" }
                                    }
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url ?: return false
                                val scheme = target.scheme?.lowercase(Locale.US)
                                if (scheme == "http" || scheme == "https") {
                                    return false
                                }
                                // Keep intent:// redirects inside the WebView via fallback URL when present
                                if (scheme == "intent") {
                                    val fallback = runCatching {
                                        Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME)
                                            .getStringExtra("browser_fallback_url")
                                    }.getOrNull()
                                    if (!fallback.isNullOrBlank()) {
                                        view?.loadUrl(fallback)
                                    }
                                }
                                return true
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                if (isYouTubeUrl(pageUrlHolder[0]) && isBlockedYouTubeAdUrl(reqUrl)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0)),
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                if (!url.isNullOrBlank()) {
                                    pageUrlHolder[0] = url
                                    currentUrl = url
                                    val yt = isYouTubeUrl(url)
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = yt
                                    WebMediaBridge.updateYouTubeFlag(yt)
                                    if (yt && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_CLEANER_JS, null)
                                    }
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (!url.isNullOrBlank()) {
                                    pageUrlHolder[0] = url
                                    currentUrl = url
                                    val yt = isYouTubeUrl(url)
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = yt
                                    WebMediaBridge.updateYouTubeFlag(yt)
                                    if (yt && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_CLEANER_JS, null)
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (!url.isNullOrBlank()) {
                                    pageUrlHolder[0] = url
                                    currentUrl = url
                                    if (isYouTubeUrl(url) && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_CLEANER_JS, null)
                                    }
                                }
                            }
                        }

                        WebMediaBridge.attach(
                            webView = this,
                            isYouTube = isYouTubeUrl(initialUrl),
                            onClose = onDismiss,
                        )
                        webViewRef = this
                        loadUrl(initialUrl)
                    }
                },
            )
        }

        // Floating bottom-right dark maroon/red Download pill button
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 20.dp)
                .height(46.dp)
                .clip(CircleShape)
                .background(BrowserDownloadMaroon)
                .clickable {
                    val urlToDownload = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                    onDownloadUrl(urlToDownload)
                }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Download current video",
                tint = PrimaryWhite,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = "Download",
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = appFont,
            )
        }
    }
}
