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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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

private const val YOUTUBE_AD_AND_UI_FIX_JS = """
(function() {
  var styleId = '__xplay_yt_ui_style';
  var pipStyleId = '__xplay_yt_pip_style';

  function isShorts() {
    return (location.pathname || '').indexOf('/shorts/') === 0;
  }

  function injectBaseStyles() {
    if (!document.head) return;
    var s = document.getElementById(styleId);
    if (!s) {
      s = document.createElement('style');
      s.id = styleId;
      document.head.appendChild(s);
    }
    var adAndPromoCss = [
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
      '#masthead-ad',
      'ytm-mobile-topbar-renderer .open-app-button',
      'ytm-mobile-topbar-renderer a[href*="vnd.youtube"]',
      'ytm-mobile-topbar-renderer a[href*="play.google.com"]',
      'ytm-mobile-topbar-renderer [aria-label*="Open App" i]',
      'ytm-mobile-topbar-renderer [aria-label*="Open in app" i]',
      'button[aria-label*="Open App" i]',
      'button[aria-label*="Open in app" i]',
      'ytm-upsell-dialog-renderer',
      'ytm-app-banner-renderer',
      'ytm-promo-banner-renderer',
      'ytm-mealbar-promo-renderer',
      'ytm-open-in-app-banner-renderer',
      '.open-in-app-banner',
      '.ytm-autonav-bar-open-app',
      '[class*="open-app"]',
      '[class*="app-upsell"]'
    ].join(',') + '{display:none!important;visibility:hidden!important;height:0!important;width:0!important;margin:0!important;padding:0!important;pointer-events:none!important;}';

    var playerFixCss = isShorts() ? '' : [
      '.player-container,#player-container-id,#player,.player-container.sticky-player,ytm-watch .player-container{position:relative!important;top:0!important;left:0!important;width:100vw!important;max-width:100%!important;height:auto!important;aspect-ratio:16/9!important;overflow:hidden!important;transform:none!important;z-index:2!important;}',
      '#movie_player,.html5-video-player,.html5-video-container{width:100%!important;max-width:100%!important;height:100%!important;max-height:100%!important;}',
      '#player video,.player-container video,.html5-main-video{width:100vw!important;max-width:100%!important;height:100%!important;min-height:0!important;aspect-ratio:16/9!important;object-fit:contain!important;left:0!important;top:0!important;}',
      'ytm-watch .watch-below-the-player,ytm-single-column-watch-next-results-renderer,.related-chips-slot-wrapper,ytm-slim-video-metadata-section-renderer{position:relative!important;top:0!important;margin-top:0!important;padding-top:0!important;}',
      'ytm-app.sticky-player,ytm-app{padding-top:0!important;}'
    ].join('\n');

    var nextText = adAndPromoCss + '\n' + playerFixCss;
    if (s.textContent !== nextText) {
      s.textContent = nextText;
    }
  }

  window.__xplaySetPip = function(enabled) {
    if (!document.head) return;
    var existing = document.getElementById(pipStyleId);
    if (!enabled) {
      if (existing) existing.remove();
      return;
    }
    if (!existing) {
      existing = document.createElement('style');
      existing.id = pipStyleId;
      document.head.appendChild(existing);
    }
    existing.textContent = [
      'html,body{overflow:hidden!important;background:#000!important;margin:0!important;padding:0!important;}',
      'ytm-mobile-topbar-renderer,ytm-pivot-bar-renderer,.watch-below-the-player,ytm-single-column-watch-next-results-renderer{display:none!important;}',
      '#player-container-id,#player,.player-container,#movie_player,.html5-video-player,.html5-video-container{position:fixed!important;inset:0!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;z-index:999999!important;background:#000!important;}',
      'video,.html5-main-video{width:100vw!important;height:100vh!important;object-fit:contain!important;top:0!important;left:0!important;}'
    ].join('\n');
  };

  if (window.__xplayAdCleanerInstalled) {
    injectBaseStyles();
    return;
  }
  window.__xplayAdCleanerInstalled = true;

  var prevMuted = null;
  var speedingAd = false;

  function hideOpenAppButtonsByText() {
    var nodes = document.querySelectorAll('ytm-mobile-topbar-renderer a, ytm-mobile-topbar-renderer button, ytm-banner-promo-renderer, ytm-upsell-dialog-renderer');
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var txt = (el.textContent || '').trim().toLowerCase();
      if (txt === 'open app' || txt === 'open in app' || txt === 'get the app' || txt === 'use app') {
        el.style.setProperty('display', 'none', 'important');
      }
    }
  }

  function sweepAdsAndUi() {
    injectBaseStyles();
    hideOpenAppButtonsByText();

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

  sweepAdsAndUi();
  setInterval(sweepAdsAndUi, 500);
  if (document.documentElement) {
    new MutationObserver(sweepAdsAndUi).observe(document.documentElement, { childList: true, subtree: true });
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

  function readTitle() {
    var selectors = [
      'ytm-slim-video-information-renderer h2',
      'h2.slim-video-information-title',
      '.slim-video-metadata-title',
      'ytm-video-description-header-renderer h2'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && el.textContent && el.textContent.trim()) {
        return el.textContent.trim();
      }
    }
    var docTitle = (document.title || 'YouTube').replace(/\s*-\s*YouTube$/i, '').trim();
    return docTitle || 'YouTube';
  }

  function readChannel() {
    var selectors = [
      'ytm-slim-owner-renderer .slim-owner-channel-name',
      '.slim-owner-channel-name',
      '.reel-player-header-renderer .channel-name',
      'ytm-slim-owner-renderer a'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && el.textContent && el.textContent.trim()) {
        return el.textContent.trim().split('\n')[0].trim();
      }
    }
    return 'YouTube';
  }

  var lastTimeUpdatePush = 0;
  function pushMeta(video, force) {
    try {
      if (!window.XPlayBridge) return;
      var now = Date.now();
      if (!force && now - lastTimeUpdatePush < 1000) return;
      lastTimeUpdatePush = now;
      var playing = !!(video && !video.paused && !video.ended);
      var dur = (video && isFinite(video.duration) && video.duration > 0) ? Math.round(video.duration * 1000) : 0;
      var pos = (video && isFinite(video.currentTime) && video.currentTime >= 0) ? Math.round(video.currentTime * 1000) : 0;
      var title = readTitle();
      var channel = readChannel();
      if (window.XPlayBridge.onMetadataChanged) {
        window.XPlayBridge.onMetadataChanged(playing, title, channel, dur, pos);
      } else if (window.XPlayBridge.onPlaybackChanged) {
        window.XPlayBridge.onPlaybackChanged(playing, title);
      }
    } catch (e) {}
  }

  function hookVideo(v) {
    if (!v || v.__xplayHooked) return;
    v.__xplayHooked = true;
    v.addEventListener('play', function() { pushMeta(v, true); });
    v.addEventListener('playing', function() { pushMeta(v, true); });
    v.addEventListener('pause', function() { pushMeta(v, true); });
    v.addEventListener('ended', function() { pushMeta(v, true); });
    v.addEventListener('seeked', function() { pushMeta(v, true); });
    v.addEventListener('loadedmetadata', function() { pushMeta(v, true); });
    v.addEventListener('durationchange', function() { pushMeta(v, true); });
    v.addEventListener('timeupdate', function() { pushMeta(v, false); });
  }

  function scanVideos() {
    var vids = document.querySelectorAll('video');
    for (var i = 0; i < vids.length; i++) hookVideo(vids[i]);
  }

  scanVideos();
  setInterval(scanVideos, 1200);
})();
"""

private const val SCROLL_WATCHER_JS = """
(function() {
  if (window.__xplayScrollWatcherInstalled) return;
  window.__xplayScrollWatcherInstalled = true;
  var lastY = window.scrollY || 0;
  var lastReportedDown = false;
  function handleScroll(y) {
    var dy = y - lastY;
    if (y < 40) {
      if (lastReportedDown && window.XPlayBridge && window.XPlayBridge.onScrollDirection) {
        lastReportedDown = false;
        window.XPlayBridge.onScrollDirection(false);
      }
    } else if (dy > 14 && !lastReportedDown) {
      lastReportedDown = true;
      if (window.XPlayBridge && window.XPlayBridge.onScrollDirection) {
        window.XPlayBridge.onScrollDirection(true);
      }
    } else if (dy < -10 && lastReportedDown) {
      lastReportedDown = false;
      if (window.XPlayBridge && window.XPlayBridge.onScrollDirection) {
        window.XPlayBridge.onScrollDirection(false);
      }
    }
    lastY = y;
  }
  window.addEventListener('scroll', function() {
    handleScroll(window.scrollY || document.documentElement.scrollTop || 0);
  }, { passive: true, capture: true });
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
 * window becomes hidden (screen off / app minimized) while on YouTube, and
 * notifies scroll direction so the compact Download pill can auto-hide cleanly.
 */
private class BackgroundAudioWebView(context: Context) : WebView(context) {
    @Volatile
    var keepPlayingInBackground: Boolean = false

    @Volatile
    var onScrollDirectionChanged: ((isScrollingDown: Boolean) -> Unit)? = null

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepPlayingInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        val dy = t - oldt
        when {
            t < 40 -> onScrollDirectionChanged?.invoke(false)
            dy > 14 -> onScrollDirectionChanged?.invoke(true)
            dy < -10 -> onScrollDirectionChanged?.invoke(false)
        }
    }
}

private class XPlayWebJsBridge(
    private val appContext: Context,
    private val scrollDirectionListener: (Boolean) -> Unit,
) {
    @JavascriptInterface
    fun onPlaybackChanged(playing: Boolean, title: String?) {
        WebMediaBridge.onPlaybackEvent(appContext, playing, title)
    }

    @JavascriptInterface
    fun onMetadataChanged(
        playing: Boolean,
        title: String?,
        channel: String?,
        durationMs: Long,
        positionMs: Long,
    ) {
        WebMediaBridge.onMetadataEvent(
            context = appContext,
            playing = playing,
            title = title,
            channel = channel,
            durationMsValue = durationMs,
            positionMsValue = positionMs,
        )
    }

    @JavascriptInterface
    fun onScrollDirection(isScrollingDown: Boolean) {
        scrollDirectionListener(isScrollingDown)
    }
}

/**
 * Full-screen in-app dark WebView overlay for Quick-Browse sites (YouTube, Facebook, Instagram)
 * with YouTube ad filtering, UI fixes, background audio playback, PiP mini-player, and auto-hiding Download pill.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun InAppBrowserOverlay(
    initialUrl: String,
    isInPipMode: Boolean = false,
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
    var showDownloadPill by remember { mutableStateOf(true) }

    // Keep thread-safe copy of active page URL for shouldInterceptRequest (background thread)
    val pageUrlHolder = remember { arrayOf(initialUrl) }
    val isCurrentYouTube = remember(currentUrl) { isYouTubeUrl(currentUrl) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    val downloadPillAlpha by animateFloatAsState(
        targetValue = if (!isInPipMode && showDownloadPill) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "browserDownloadPillAlpha",
    )
    val downloadPillOffsetY by animateFloatAsState(
        targetValue = if (!isInPipMode && showDownloadPill) 0f else 28f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "browserDownloadPillOffset",
    )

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

    LaunchedEffect(isInPipMode, isCurrentYouTube) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isCurrentYouTube) {
            wv.post {
                wv.evaluateJavascript("if(window.__xplaySetPip){window.__xplaySetPip($isInPipMode);}", null)
            }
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
                        wv.evaluateJavascript(YOUTUBE_AD_AND_UI_FIX_JS, null)
                    }
                    wv.evaluateJavascript(SCROLL_WATCHER_JS, null)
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
                    wv.onScrollDirectionChanged = null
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
            .background(if (isInPipMode) Color.Black else BrowserBaseColor)
            .then(
                if (isInPipMode) {
                    Modifier
                } else {
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                },
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isInPipMode) {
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
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    BackgroundAudioWebView(ctx).apply {
                        keepPlayingInBackground = isYouTubeUrl(initialUrl)
                        onScrollDirectionChanged = { scrollingDown ->
                            showDownloadPill = !scrollingDown
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        // Force clean mobile Chrome User-Agent so m.youtube.com serves full-width mobile player
                        val defaultUa = settings.userAgentString.orEmpty()
                        settings.userAgentString = if (defaultUa.contains("Mobile", ignoreCase = true)) {
                            defaultUa.replace("; wv", "")
                        } else {
                            "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        }
                        setInitialScale(0)

                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)

                        addJavascriptInterface(
                            XPlayWebJsBridge(
                                appContext = appContext,
                                scrollDirectionListener = { scrollingDown ->
                                    post { showDownloadPill = !scrollingDown }
                                },
                            ),
                            "XPlayBridge",
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                val cleaned = title?.trim()
                                if (!cleaned.isNullOrEmpty()) {
                                    pageTitle = cleaned
                                    if (isYouTubeUrl(pageUrlHolder[0])) {
                                        val ytTitle = cleaned.replace(
                                            Regex("\\s*-\\s*YouTube$", RegexOption.IGNORE_CASE),
                                            "",
                                        ).trim()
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
                                    showDownloadPill = true
                                    val yt = isYouTubeUrl(url)
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = yt
                                    WebMediaBridge.updateYouTubeFlag(yt)
                                    if (yt && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_AND_UI_FIX_JS, null)
                                    }
                                    view?.evaluateJavascript(SCROLL_WATCHER_JS, null)
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (!url.isNullOrBlank()) {
                                    pageUrlHolder[0] = url
                                    currentUrl = url
                                    showDownloadPill = true
                                    val yt = isYouTubeUrl(url)
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = yt
                                    WebMediaBridge.updateYouTubeFlag(yt)
                                    if (yt && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_AND_UI_FIX_JS, null)
                                    }
                                    view?.evaluateJavascript(SCROLL_WATCHER_JS, null)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (!url.isNullOrBlank()) {
                                    pageUrlHolder[0] = url
                                    currentUrl = url
                                    if (isYouTubeUrl(url) && view != null) {
                                        view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
                                        view.evaluateJavascript(YOUTUBE_AD_AND_UI_FIX_JS, null)
                                    }
                                    view?.evaluateJavascript(SCROLL_WATCHER_JS, null)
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

        // Compact floating bottom-right dark maroon/red Download pill (hidden in PiP & auto-hides on scroll down)
        if (!isInPipMode && downloadPillAlpha > 0.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 14.dp)
                    .graphicsLayer {
                        alpha = downloadPillAlpha
                        translationY = downloadPillOffsetY
                    }
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(BrowserDownloadMaroon)
                    .clickable(enabled = showDownloadPill) {
                        val urlToDownload = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                        onDownloadUrl(urlToDownload)
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download current video",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Download",
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }
    }
}
