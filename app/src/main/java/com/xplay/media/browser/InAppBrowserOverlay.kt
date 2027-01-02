package com.xplay.media.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.xplay.media.XPlayApp
import com.xplay.media.config.RemoteAppConfig
import com.xplay.media.config.RemoteBrowserConfig
import com.xplay.media.config.RemoteConfigManager
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private val BrowserBaseColor = Color(0xFF0F0F0F)
private val BrowserBarColor = Color(0xFF141416)
private val BrowserPillColor = Color(0xFF242428)
private val BrowserMenuColor = Color(0xFF1C1D23)
private val BrowserAccentRed = Color(0xFFE50914)
private val BrowserUrlText = Color(0xFFE5E7EB)
private val BrowserMutedIcon = Color(0xFFB0B3BE)

private const val WEB_LOG_TAG = "XPlayWeb"

/**
 * Thread-safe in-memory ring buffer (max 60 lines) capturing WebView lifecycle,
 * UA/engine info, adblock state, redirects, HTTP/SSL errors, and console messages
 * so users can copy diagnostics directly from the browser overflow menu.
 */
private object XPlayWebDebugLog {
    private const val MAX_LINES = 60
    private val lines = ArrayDeque<String>(MAX_LINES)
    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(msg: String) {
        val ts = timeFmt.format(Date())
        val entry = "$ts $msg"
        if (lines.size >= MAX_LINES) {
            lines.removeFirst()
        }
        lines.addLast(entry)
    }

    @Synchronized
    fun dump(): String = if (lines.isEmpty()) "(no XPlayWeb logs recorded)" else lines.joinToString("\n")
}

private fun buildAdBlockCorsHeaders(origin: String): Map<String, String> = mapOf(
    "Access-Control-Allow-Origin" to origin,
    "Access-Control-Allow-Credentials" to "true",
    "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers" to "*",
    "Vary" to "Origin",
    "Cache-Control" to "no-store",
)

private const val AD_BREAK_URL_SUBSTRING = "/youtubei/v1/player/ad_break"
private const val STATS_ADS_URL_SUBSTRING = "/api/stats/ads"

private val JSON_AD_STUB_SUBSTRINGS = listOf(
    AD_BREAK_URL_SUBSTRING,
    STATS_ADS_URL_SUBSTRING,
)

private val AD_BLOCK_URL_SUBSTRINGS = listOf(
    "/pagead/",
    STATS_ADS_URL_SUBSTRING,
    "/ptracking",
    "/ytcs/",
    "/adview",
    AD_BREAK_URL_SUBSTRING,
)

private fun isJsonAdStubUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.US)
    return JSON_AD_STUB_SUBSTRINGS.any { lower.contains(it) }
}

private val META_PASSTHROUGH_HOSTS = listOf(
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

private val NEVER_BLOCK_HOSTS = listOf(
    "googlevideo.com",
    "ytimg.com",
) + META_PASSTHROUGH_HOSTS

private val NEVER_BLOCK_URL_SUBSTRINGS = listOf(
    "youtubei/v1/player",
    "youtubei/v1/next",
    "/s/player/",
    "base.js",
    "/generate_204",
    "/api/stats/playback",
    "/api/stats/watchtime",
)

private val YOUTUBE_DOC_START_ORIGINS = setOf(
    "https://m.youtube.com",
    "https://www.youtube.com",
    "https://youtube.com",
)

/**
 * Document-start ad JSON stripper (YouTube origins ONLY).
 * - Strips ONLY adPlacements, playerAds, and adSlots keys (never touches streamingData or videoDetails).
 * - Hooks:
 *   a) window.ytInitialPlayerResponse via safe Object.defineProperty (try/catch)
 *   b) window.fetch for /youtubei/v1/player (excluding /ad_break), string URL or Request object
 *   c) XMLHttpRequest for /youtubei/v1/player (excluding /ad_break), ONLY when readyState === 4
 *      and (responseType === '' || responseType === 'text'), with strict try/catch fallback
 */
private const val YOUTUBE_FETCH_AD_STRIP_JS = """
(function() {
  if (window.__xplayFetchHooked) return;
  window.__xplayFetchHooked = true;
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];

  var AD_KEYS = ['adPlacements', 'playerAds', 'adSlots'];

  function stripAdKeys(obj) {
    if (!obj || typeof obj !== 'object') return false;
    var changed = false;
    for (var i = 0; i < AD_KEYS.length; i++) {
      var k = AD_KEYS[i];
      if (Object.prototype.hasOwnProperty.call(obj, k)) {
        try {
          delete obj[k];
          changed = true;
        } catch (e) {
          try { obj[k] = undefined; changed = true; } catch (e2) {}
        }
      }
    }
    return changed;
  }

  function isPlayerApiUrl(rawUrl) {
    if (!rawUrl || typeof rawUrl !== 'string') return false;
    var lower = rawUrl.toLowerCase();
    return lower.indexOf('/youtubei/v1/player') !== -1 && lower.indexOf('/ad_break') === -1;
  }

  // a) Safe hook on window.ytInitialPlayerResponse
  var origInitialDesc = null;
  var currentInitial = window.ytInitialPlayerResponse;
  if (currentInitial && typeof currentInitial === 'object') {
    stripAdKeys(currentInitial);
  }
  try {
    origInitialDesc = Object.getOwnPropertyDescriptor(window, 'ytInitialPlayerResponse');
    if (!origInitialDesc || origInitialDesc.configurable) {
      Object.defineProperty(window, 'ytInitialPlayerResponse', {
        get: function() { return currentInitial; },
        set: function(val) {
          try {
            if (val && typeof val === 'object') stripAdKeys(val);
          } catch (e) {}
          currentInitial = val;
        },
        configurable: true
      });
    }
  } catch (e) {}

  // b) Safe wrapper on window.fetch ONLY for /youtubei/v1/player (excluding /ad_break)
  var origFetch = typeof window.fetch === 'function' ? window.fetch : null;
  if (origFetch) {
    window.fetch = function(input, init) {
      var reqUrl = '';
      try {
        reqUrl = typeof input === 'string'
          ? input
          : (input && input.url ? input.url : '');
      } catch (e) {}

      var promise = origFetch.apply(this, arguments);
      if (!isPlayerApiUrl(reqUrl)) return promise;

      return promise.then(function(origRes) {
        try {
          if (!origRes || !origRes.ok) return origRes;
          var ct = (origRes.headers && origRes.headers.get('content-type')) || '';
          if (ct.toLowerCase().indexOf('json') === -1) return origRes;
          return origRes.clone().json().then(function(data) {
            try {
              if (!stripAdKeys(data)) return origRes;
              var headers = new Headers(origRes.headers);
              headers.delete('content-length');
              headers.delete('content-encoding');
              return new Response(JSON.stringify(data), {
                status: origRes.status,
                statusText: origRes.statusText,
                headers: headers
              });
            } catch (e) {
              return origRes;
            }
          }).catch(function() {
            return origRes;
          });
        } catch (e) {
          return origRes;
        }
      });
    };
  }

  // c) Safe XMLHttpRequest hook ONLY for /youtubei/v1/player (excluding /ad_break)
  var origXhrOpen = (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype)
    ? XMLHttpRequest.prototype.open
    : null;
  var origRespTextDesc = (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype)
    ? Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, 'responseText')
    : null;
  var origRespDesc = (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype)
    ? Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, 'response')
    : null;

  function stripTextPayload(xhr, raw) {
    if (typeof raw !== 'string' || raw.length === 0) return raw;
    if (xhr.__xplayStrippedRaw === raw) return xhr.__xplayStrippedOut;
    try {
      var trimmed = raw.trimStart ? raw.trimStart() : raw.replace(/^\s+/, '');
      if (trimmed.charAt(0) !== '{') return raw;
      var parsed = JSON.parse(raw);
      if (!stripAdKeys(parsed)) {
        xhr.__xplayStrippedRaw = raw;
        xhr.__xplayStrippedOut = raw;
        return raw;
      }
      var cleaned = JSON.stringify(parsed);
      xhr.__xplayStrippedRaw = raw;
      xhr.__xplayStrippedOut = cleaned;
      return cleaned;
    } catch (e) {
      return raw;
    }
  }

  if (origXhrOpen && origRespTextDesc && origRespTextDesc.configurable && origRespDesc && origRespDesc.configurable) {
    try {
      XMLHttpRequest.prototype.open = function(method, url) {
        try {
          var urlStr = typeof url === 'string' ? url : (url && url.href ? url.href : String(url || ''));
          this.__xplayIsPlayerXhr = isPlayerApiUrl(urlStr);
          this.__xplayStrippedRaw = null;
          this.__xplayStrippedOut = null;
        } catch (e) {
          this.__xplayIsPlayerXhr = false;
        }
        return origXhrOpen.apply(this, arguments);
      };

      Object.defineProperty(XMLHttpRequest.prototype, 'responseText', {
        get: function() {
          var raw = origRespTextDesc.get.call(this);
          try {
            if (this.readyState === 4 && this.__xplayIsPlayerXhr && (this.responseType === '' || this.responseType === 'text')) {
              return stripTextPayload(this, raw);
            }
          } catch (e) {}
          return raw;
        },
        configurable: true
      });

      Object.defineProperty(XMLHttpRequest.prototype, 'response', {
        get: function() {
          var raw = origRespDesc.get.call(this);
          try {
            if (this.readyState === 4 && this.__xplayIsPlayerXhr && (this.responseType === '' || this.responseType === 'text')) {
              return stripTextPayload(this, raw);
            }
          } catch (e) {}
          return raw;
        },
        configurable: true
      });
    } catch (e) {}
  }

  window.__xplayCleanupFns.push(function() {
    try { if (origFetch) window.fetch = origFetch; } catch (e) {}
    try { if (origXhrOpen) XMLHttpRequest.prototype.open = origXhrOpen; } catch (e) {}
    try { if (origRespTextDesc && origRespTextDesc.configurable) Object.defineProperty(XMLHttpRequest.prototype, 'responseText', origRespTextDesc); } catch (e) {}
    try { if (origRespDesc && origRespDesc.configurable) Object.defineProperty(XMLHttpRequest.prototype, 'response', origRespDesc); } catch (e) {}
    try {
      if (origInitialDesc && origInitialDesc.configurable) {
        Object.defineProperty(window, 'ytInitialPlayerResponse', origInitialDesc);
      } else {
        delete window.ytInitialPlayerResponse;
        window.ytInitialPlayerResponse = currentInitial;
      }
    } catch (e) {}
    window.__xplayFetchHooked = false;
  });
})();
"""

private const val YOUTUBE_AD_AND_UI_FIX_JS = """
(function() {
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  window.__xplayCleanup = function() {
    window.__xplayInPip = false;
    window.__xplayAudioOnly = false;
    window.__xplayUserPaused = false;
    window.__xplayPausedExternally = false;
    try { document.documentElement.classList.remove('xplay-pip'); } catch (e) {}
    var fns = window.__xplayCleanupFns || [];
    for (var i = 0; i < fns.length; i++) {
      try { fns[i](); } catch (e) {}
    }
    window.__xplayCleanupFns = [];
    window.__xplayAdCleanerInstalled = false;
    window.__xplayBgPlayInstalled = false;
    window.__xplayFetchHooked = false;
    window.__xplayScrollWatcherInstalled = false;
  };

  var styleId = '__xplay_yt_ui_style';
  var remotePipStyleId = 'xplay-pip-remote-style';
  var remoteStyleId = '__xplay_yt_remote_css';
  var lastStyleKey = '';

  var PIP_CSS = [
    'html.xplay-pip, html.xplay-pip body { margin: 0 !important; padding: 0 !important; width: 100vw !important; height: 100vh !important; overflow: hidden !important; background: #000 !important; }',
    'html.xplay-pip ytm-mobile-topbar-renderer, html.xplay-pip .mobile-topbar-header, html.xplay-pip ytm-pivot-bar-renderer, html.xplay-pip #below, html.xplay-pip .watch-below-the-player, html.xplay-pip ytm-item-section-renderer, html.xplay-pip .player-controls-content, html.xplay-pip .player-controls-top, html.xplay-pip .player-controls-middle, html.xplay-pip .player-controls-bottom, html.xplay-pip .player-controls-background, html.xplay-pip .player-controls-background-container, html.xplay-pip .ytp-chrome-top, html.xplay-pip .ytp-chrome-bottom, html.xplay-pip .ytp-gradient-top, html.xplay-pip .ytp-gradient-bottom, html.xplay-pip .ytm-autonav-toggle-button-container, html.xplay-pip .ytm-closed-captioning-button, html.xplay-pip .ytp-watermark, html.xplay-pip .branding-img-container { display: none !important; opacity: 0 !important; visibility: hidden !important; pointer-events: none !important; }',
    'html.xplay-pip #player-container-id, html.xplay-pip .player-container, html.xplay-pip #player, html.xplay-pip #movie_player, html.xplay-pip .html5-video-player, html.xplay-pip .html5-video-container { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; min-height: 0 !important; margin: 0 !important; padding: 0 !important; transform: none !important; background: #000 !important; z-index: 2147483640 !important; }',
    'html.xplay-pip video.html5-main-video, html.xplay-pip #movie_player video, html.xplay-pip .html5-video-container video { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; margin: 0 !important; padding: 0 !important; transform: none !important; object-fit: contain !important; background: #000 !important; visibility: visible !important; opacity: 1 !important; }'
  ].join('\n');

  function isWatchPage() {
    var p = (location.pathname || '').toLowerCase();
    return p === '/watch' || p.indexOf('/watch/') === 0;
  }

  function isFullscreenActive() {
    return !!(document.fullscreenElement || document.webkitFullscreenElement);
  }

  function resetPlayerInlineStyles() {
    var els = document.querySelectorAll('#player-container-id, .player-container, .player-size, #movie_player, .html5-video-player, .html5-video-container, video.html5-main-video');
    for (var i = 0; i < els.length; i++) {
      var st = els[i].style;
      if (!st) continue;
      st.removeProperty('height');
      st.removeProperty('min-height');
      st.removeProperty('max-height');
      st.removeProperty('width');
      st.removeProperty('top');
      st.removeProperty('left');
      st.removeProperty('right');
      st.removeProperty('bottom');
      st.removeProperty('inset');
      st.removeProperty('position');
      st.removeProperty('transform');
      st.removeProperty('padding-top');
      st.removeProperty('padding-bottom');
    }
  }

  function dispatchResizeSoon() {
    try { window.dispatchEvent(new Event('resize')); } catch (e) {}
    setTimeout(function() {
      try { window.dispatchEvent(new Event('resize')); } catch (e) {}
    }, 100);
  }

  function injectBaseStyles(force) {
    if (!document.head) return;
    var applyWatchFix = isWatchPage() && !isFullscreenActive() && !window.__xplayInPip;
    var key = applyWatchFix ? 'watch' : 'other';
    var s = document.getElementById(styleId);
    if (!force && s && lastStyleKey === key) return;
    lastStyleKey = key;
    if (!s) {
      s = document.createElement('style');
      s.id = styleId;
      document.head.appendChild(s);
    }
    var adAndPromoCss = [
      'ytm-promoted-sparkles-web-renderer',
      'ytm-promoted-video-renderer',
      'ytm-ad-slot-renderer',
      'ad-slot-renderer',
      'ytm-companion-slot-renderer',
      'ytm-companion-ad-renderer',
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

    var playerFixCss = applyWatchFix ? [
      '#player-container-id, .player-size { aspect-ratio: 16 / 9 !important; width: 100% !important; max-width: 100% !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; overflow: hidden !important; background: #000 !important; }',
      '#player-container-id .html5-video-player, #player-container-id .html5-video-container, #player-container-id video.html5-main-video, .player-size .html5-video-player, .player-size .html5-video-container, .player-size video.html5-main-video { width: 100% !important; height: 100% !important; top: 0 !important; left: 0 !important; object-fit: contain !important; visibility: visible !important; opacity: 1 !important; }'
    ].join('\n') : '';

    var nextText = adAndPromoCss + '\n' + playerFixCss + '\n' + PIP_CSS;
    if (s.textContent !== nextText) {
      s.textContent = nextText;
    }
  }

  function applyRemotePipCss(cssText) {
    if (!document.head) return;
    var el = document.getElementById(remotePipStyleId);
    if (!cssText) {
      if (el) el.remove();
      return;
    }
    if (!el) {
      el = document.createElement('style');
      el.id = remotePipStyleId;
      document.head.appendChild(el);
    }
    if (el.textContent !== cssText) el.textContent = cssText;
  }

  // Instant reversible html.xplay-pip class toggle — NEVER calls video.play()
  window.__xplaySetPip = function(enabled) {
    var enter = !!enabled;
    if (enter) window.__xplayLastTrustedTapMs = 0;
    window.__xplayInPip = enter;
    injectBaseStyles(false);
    var root = document.documentElement;
    if (!enter) {
      if (root) root.classList.remove('xplay-pip');
      applyRemotePipCss('');
      resetPlayerInlineStyles();
      injectBaseStyles(true);
      dispatchResizeSoon();
      return;
    }
    if (!isWatchPage()) return;
    if (root) root.classList.add('xplay-pip');
    var customCss = (typeof window.__xplayCustomPipCss === 'string' && window.__xplayCustomPipCss.trim())
      ? window.__xplayCustomPipCss
      : '';
    applyRemotePipCss(customCss);
    injectBaseStyles(true);
  };

  window.__xplayApplyCustomCss = function(cssText) {
    if (!document.head) return;
    var el = document.getElementById(remoteStyleId);
    if (!cssText) {
      if (el) el.remove();
      return;
    }
    if (!el) {
      el = document.createElement('style');
      el.id = remoteStyleId;
      document.head.appendChild(el);
    }
    if (el.textContent !== cssText) el.textContent = cssText;
  };

  if (window.__xplayAdCleanerInstalled) {
    injectBaseStyles(false);
    return;
  }
  window.__xplayAdCleanerInstalled = true;
  window.__xplayInPip = !!window.__xplayInPip;

  var adActiveNow = false;
  var observedPlayer = null;
  var observedParent = null;
  var playerClassObserver = null;
  var parentReplaceObserver = null;
  var finderObserver = null;
  var hookedAdVideo = null;
  var skipSelectors = [
    '.ytp-ad-skip-button',
    '.ytp-skip-ad-button',
    '.ytp-ad-skip-button-modern',
    'button[class*="skip"]'
  ];

  function logAdEvent(eventName, detail) {
    try {
      if (window.XPlayBridge && window.XPlayBridge.onVideoStateLog) {
        window.XPlayBridge.onVideoStateLog(eventName, detail || '');
      }
    } catch (e) {}
  }

  function getWatchPlayer() {
    return document.getElementById('movie_player');
  }

  function getWatchVideo() {
    var mp = getWatchPlayer();
    return mp ? mp.querySelector('video') : null;
  }

  function isPlayerShowingAd(player) {
    return !!(
      player &&
      (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))
    );
  }

  function handleActiveAd(player) {
    var v = player ? player.querySelector('video') : null;
    if (v) {
      if (!v.muted) {
        try { v.muted = true; } catch (e) {}
      }
      if (Number.isFinite(v.duration) && v.duration > 0) {
        var target = Math.max(0, v.duration - 0.05);
        if (v.currentTime < target) {
          try { v.currentTime = target; } catch (e) {
            try { v.playbackRate = 16; } catch (e2) {}
          }
        }
      } else {
        try { v.playbackRate = 16; } catch (e) {}
      }
    }
    var scope = player || document;
    for (var i = 0; i < skipSelectors.length; i++) {
      var buttons = scope.querySelectorAll(skipSelectors[i]);
      for (var bi = 0; bi < buttons.length; bi++) {
        var btn = buttons[bi];
        if (btn && btn.offsetParent !== null) {
          try { btn.click(); } catch (e) {}
        }
      }
    }
  }

  function onAdVideoDurationOrMeta() {
    var player = getWatchPlayer();
    if (!isPlayerShowingAd(player)) return;
    handleActiveAd(player);
  }

  function hookAdVideoIfNeeded(player) {
    var v = player ? player.querySelector('video') : null;
    if (!v || v === hookedAdVideo) return;
    if (hookedAdVideo) {
      hookedAdVideo.removeEventListener('durationchange', onAdVideoDurationOrMeta);
      hookedAdVideo.removeEventListener('loadedmetadata', onAdVideoDurationOrMeta);
    }
    hookedAdVideo = v;
    v.addEventListener('durationchange', onAdVideoDurationOrMeta);
    v.addEventListener('loadedmetadata', onAdVideoDurationOrMeta);
  }

  function checkAdClassState() {
    if (!window.__xplayAdCleanerInstalled) return;
    var player = getWatchPlayer();
    if (player && player !== observedPlayer) {
      attachPlayerObserver();
      return;
    }
    if (isPlayerShowingAd(player)) {
      if (!adActiveNow) {
        adActiveNow = true;
        window.__xplayPausedExternally = false;
        var vid = player ? player.querySelector('video') : null;
        var durStr = (vid && Number.isFinite(vid.duration)) ? vid.duration.toFixed(1) : 'NaN';
        logAdEvent('ad-detected', 'dur=' + durStr);
      }
      hookAdVideoIfNeeded(player);
      handleActiveAd(player);
    } else if (adActiveNow) {
      adActiveNow = false;
      window.__xplayPausedExternally = false;
      var v = getWatchVideo();
      if (v) {
        try { v.muted = false; } catch (e) {}
        try { v.playbackRate = 1; } catch (e) {}
      }
      logAdEvent('ad-skipped', 'restored muted=false rate=1');
    }
  }

  function observePlayerParent(player) {
    var parent = player && player.parentElement;
    if (!parent || parent === observedParent) return;
    if (parentReplaceObserver) {
      parentReplaceObserver.disconnect();
      parentReplaceObserver = null;
    }
    observedParent = parent;
    parentReplaceObserver = new MutationObserver(function() {
      var cur = getWatchPlayer();
      if (cur !== observedPlayer || (observedPlayer && !observedPlayer.isConnected)) {
        ensurePlayerObserver();
      }
    });
    parentReplaceObserver.observe(parent, { childList: true });
  }

  function attachPlayerObserver() {
    var player = getWatchPlayer();
    if (!player) return false;
    if (player !== observedPlayer) {
      if (playerClassObserver) {
        playerClassObserver.disconnect();
        playerClassObserver = null;
      }
      observedPlayer = player;
      playerClassObserver = new MutationObserver(checkAdClassState);
      playerClassObserver.observe(player, { attributes: true, attributeFilter: ['class'] });
      observePlayerParent(player);
    }
    checkAdClassState();
    return true;
  }

  function ensurePlayerObserver() {
    if (attachPlayerObserver()) {
      if (finderObserver) {
        finderObserver.disconnect();
        finderObserver = null;
      }
      return;
    }
    if (!finderObserver && document.documentElement) {
      finderObserver = new MutationObserver(function() {
        if (attachPlayerObserver() && finderObserver) {
          finderObserver.disconnect();
          finderObserver = null;
        }
      });
      finderObserver.observe(document.documentElement, { childList: true, subtree: true });
    }
  }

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

  function onFullscreenChange() {
    if (!isFullscreenActive() && !window.__xplayInPip) {
      resetPlayerInlineStyles();
    }
    injectBaseStyles(true);
    dispatchResizeSoon();
  }

  function onSpaNavigate() {
    if (!isFullscreenActive() && !window.__xplayInPip) {
      resetPlayerInlineStyles();
    }
    injectBaseStyles(true);
    hideOpenAppButtonsByText();
    ensurePlayerObserver();
    dispatchResizeSoon();
  }

  document.addEventListener('fullscreenchange', onFullscreenChange, { passive: true });
  document.addEventListener('webkitfullscreenchange', onFullscreenChange, { passive: true });
  window.addEventListener('yt-navigate-finish', onSpaNavigate, { passive: true });
  window.addEventListener('state-navigateend', onSpaNavigate, { passive: true });

  injectBaseStyles(true);
  hideOpenAppButtonsByText();
  ensurePlayerObserver();

  window.__xplayCleanupFns.push(function() {
    if (playerClassObserver) { playerClassObserver.disconnect(); playerClassObserver = null; }
    if (parentReplaceObserver) { parentReplaceObserver.disconnect(); parentReplaceObserver = null; }
    if (finderObserver) { finderObserver.disconnect(); finderObserver = null; }
    if (hookedAdVideo) {
      hookedAdVideo.removeEventListener('durationchange', onAdVideoDurationOrMeta);
      hookedAdVideo.removeEventListener('loadedmetadata', onAdVideoDurationOrMeta);
      hookedAdVideo = null;
    }
    observedPlayer = null;
    observedParent = null;
    adActiveNow = false;
    document.removeEventListener('fullscreenchange', onFullscreenChange);
    document.removeEventListener('webkitfullscreenchange', onFullscreenChange);
    window.removeEventListener('yt-navigate-finish', onSpaNavigate);
    window.removeEventListener('state-navigateend', onSpaNavigate);
    [styleId, remotePipStyleId, remoteStyleId].forEach(function(id) {
      var el = document.getElementById(id);
      if (el) el.remove();
    });
    resetPlayerInlineStyles();
  });
})();
"""

/**
 * Clean Page Visibility API spoofing + PiP/Audio-Only pause guard + metadata bridge (YouTube hosts ONLY).
 * - Idempotent HTMLMediaElement.prototype.pause wrapper active strictly during PiP or Audio-Only background
 *   when not user-paused, not externally paused, not ended, inside #movie_player, and no ad is showing.
 * - ZERO video.play() / mp.playVideo() auto-resume loops or setInterval watchdogs.
 * - Blocks Chromium's own post-call AUDIOFOCUS_GAIN auto-resume via __xplayPausedExternally
 *   latch so playback only resumes when the user explicitly taps Play.
 */
private const val YOUTUBE_BG_PLAY_JS = """
(function() {
  if (!window.__xplayOrigPause) {
    window.__xplayOrigPause = HTMLMediaElement.prototype.pause;
  }
  if (window.__xplayBgPlayInstalled) return;
  window.__xplayBgPlayInstalled = true;
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  window.__xplayInPip = !!window.__xplayInPip;
  window.__xplayAudioOnly = !!window.__xplayAudioOnly;
  window.__xplayUserPaused = !!window.__xplayUserPaused;
  window.__xplayPausedExternally = !!window.__xplayPausedExternally;
  window.__xplayLastTrustedTapMs = window.__xplayLastTrustedTapMs || 0;

  if (!window.__xplayPauseWrapped) {
    window.__xplayPauseWrapped = true;
    var lastBlockedPauseLogAt = 0;
    HTMLMediaElement.prototype.pause = function() {
      try {
        var inWatchPlayer = !!(this && this.closest && this.closest('#movie_player'));
        var adShowing = !!document.querySelector('#movie_player.ad-showing, #movie_player.ad-interrupting');
        if (
          (window.__xplayInPip === true || window.__xplayAudioOnly === true) &&
          !window.__xplayUserPaused &&
          !window.__xplayPausedExternally &&
          !this.ended &&
          inWatchPlayer &&
          !adShowing
        ) {
          var now = Date.now();
          var trustedAgeMs = now - (window.__xplayLastTrustedTapMs || 0);
          if (trustedAgeMs <= 1500) {
            if (window.XPlayBridge && window.XPlayBridge.onVideoStateLog) {
              window.XPlayBridge.onVideoStateLog(
                'pause-allowed-trusted-tap',
                'trustedAgeMs=' + trustedAgeMs + ' inPip=' + !!window.__xplayInPip + ' audioOnly=' + !!window.__xplayAudioOnly
              );
            }
            return window.__xplayOrigPause.apply(this, arguments);
          }
          if (now - lastBlockedPauseLogAt >= 2000) {
            lastBlockedPauseLogAt = now;
            var stack = '';
            try {
              var raw = (new Error().stack || '').split('\n');
              var frames = [];
              for (var fi = 2; fi < raw.length && frames.length < 4; fi++) {
                var line = raw[fi].trim().replace(/^at\s+/, '');
                if (line) frames.push(line);
              }
              stack = frames.join(' | ');
            } catch (se) {}
            if (window.XPlayBridge && window.XPlayBridge.onVideoStateLog) {
              var prefix = 'inPip=' + !!window.__xplayInPip +
                ' audioOnly=' + !!window.__xplayAudioOnly +
                ' trustedAgeMs=' + trustedAgeMs + ' ';
              window.XPlayBridge.onVideoStateLog('page-pause-blocked', (prefix + stack).slice(0, 160));
            }
          }
          return;
        }
      } catch (e) {}
      return window.__xplayOrigPause.apply(this, arguments);
    };
  }

  var origHiddenDesc = null;
  var origVisDesc = null;
  var origWkHiddenDesc = null;
  var origWkVisDesc = null;
  var videoWasPlaying = false;
  var lastVideoSrc = '';
  var lastUserPlayGestureAt = 0;
  var lastNativePlayAt = 0;
  var lastTimeUpdatePush = 0;
  var lastVideoLogTs = {};

  function isWatchPath() {
    var p = (location.pathname || '').toLowerCase();
    return p === '/watch' || p.indexOf('/watch/') === 0;
  }

  function getWatchPlayer() {
    return document.getElementById('movie_player');
  }

  function isWatchVideo(el) {
    if (!el || el.tagName !== 'VIDEO') return false;
    var mp = getWatchPlayer();
    return !!(mp && mp.contains(el));
  }

  function isAdShowing() {
    var player = getWatchPlayer();
    return !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
  }

  // Clean Page Visibility API spoofing on YouTube hosts so Chromium keeps playing naturally in PiP/background
  try {
    origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden') || Object.getOwnPropertyDescriptor(document, 'hidden');
    origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState') || Object.getOwnPropertyDescriptor(document, 'visibilityState');
    origWkHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitHidden') || Object.getOwnPropertyDescriptor(document, 'webkitHidden');
    origWkVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitVisibilityState') || Object.getOwnPropertyDescriptor(document, 'webkitVisibilityState');

    Object.defineProperty(document, 'hidden', {
      get: function() { return false; },
      configurable: true
    });
    Object.defineProperty(document, 'visibilityState', {
      get: function() { return 'visible'; },
      configurable: true
    });
    Object.defineProperty(document, 'webkitHidden', {
      get: function() { return false; },
      configurable: true
    });
    Object.defineProperty(document, 'webkitVisibilityState', {
      get: function() { return 'visible'; },
      configurable: true
    });
  } catch (e) {}

  var blockLifecycleEvent = function(e) {
    e.stopImmediatePropagation();
  };
  var shieldedEvents = ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'];
  for (var si = 0; si < shieldedEvents.length; si++) {
    document.addEventListener(shieldedEvents[si], blockLifecycleEvent, true);
    window.addEventListener(shieldedEvents[si], blockLifecycleEvent, true);
  }

  window.__xplaySetAudioOnly = function(enabled) {
    if (!!enabled) window.__xplayLastTrustedTapMs = 0;
    window.__xplayAudioOnly = !!enabled;
  };

  window.__xplayAllowPlayFromNative = function() {
    lastNativePlayAt = Date.now();
    window.__xplayUserPaused = false;
    window.__xplayPausedExternally = false;
  };

  window.__xplayMarkExternalPause = function() {
    window.__xplayPausedExternally = true;
    videoWasPlaying = false;
  };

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

  function pushMeta(video, force) {
    try {
      if (!window.__xplayBgPlayInstalled || !window.XPlayBridge) return;
      var now = Date.now();
      if (!force && now - lastTimeUpdatePush < 1000) return;
      lastTimeUpdatePush = now;
      var playing = !!(video && !video.paused && !video.ended && video.readyState >= 2);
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

  function logVideoState(eventName, v, extra) {
    try {
      if (!window.__xplayBgPlayInstalled || !window.XPlayBridge || !window.XPlayBridge.onVideoStateLog) return;
      var now = Date.now();
      var prev = lastVideoLogTs[eventName] || 0;
      var forceLog = eventName === 'error' || eventName === 'auto-resume-blocked' || eventName === 'pause' || eventName === 'play';
      if (!forceLog && now - prev < 1000) return;
      lastVideoLogTs[eventName] = now;
      var ct = (v && isFinite(v.currentTime)) ? v.currentTime.toFixed(2) : 'NaN';
      var errCode = (v && v.error) ? (' err=' + v.error.code) : '';
      var detail = 't=' + ct +
        ' paused=' + !!(v && v.paused) +
        ' rs=' + (v ? v.readyState : -1) +
        ' ad=' + isAdShowing() +
        ' userPaused=' + !!window.__xplayUserPaused +
        ' extPaused=' + !!window.__xplayPausedExternally +
        ' inPip=' + !!window.__xplayInPip +
        ' audioOnly=' + !!window.__xplayAudioOnly +
        errCode +
        (extra ? (' ' + extra) : '');
      window.XPlayBridge.onVideoStateLog(eventName, detail);
    } catch (e) {}
  }

  function onAnyTrustedTap(e) {
    try {
      if (e && e.isTrusted === true) {
        window.__xplayLastTrustedTapMs = Date.now();
      }
    } catch (err) {}
  }
  var trustedTapEvents = ['pointerdown', 'touchstart', 'click'];
  if (!window.__xplayTrustedTapListenerInstalled) {
    window.__xplayTrustedTapListenerInstalled = true;
    for (var ti = 0; ti < trustedTapEvents.length; ti++) {
      document.addEventListener(trustedTapEvents[ti], onAnyTrustedTap, true);
    }
  }

  // Track trusted user gestures so manual Play/Pause works on the very first tap
  function onUserPointerOrClick(e) {
    try {
      if (!e || !e.isTrusted) return;
      lastUserPlayGestureAt = Date.now();
      if (!e.target || typeof e.target.closest !== 'function') return;
      var btn = e.target.closest('.ytp-play-button, .player-control-play-pause-icon, button[aria-label*="Pause" i], button[aria-label*="Play" i]');
      if (!btn) {
        var link = e.target.closest('a[href*="/watch"], a[href*="/shorts/"]');
        if (link) {
          window.__xplayUserPaused = false;
          window.__xplayPausedExternally = false;
        }
        return;
      }
      var inPlayer = btn.closest('#movie_player');
      if (!inPlayer) return;
      var label = (btn.getAttribute('aria-label') || '').toLowerCase();
      var v = inPlayer.querySelector('video');
      var isPauseTap = label.indexOf('pause') !== -1 || (label.indexOf('play') === -1 && !!(v && !v.paused));
      if (isPauseTap) {
        window.__xplayUserPaused = true;
        window.__xplayPausedExternally = false;
      } else {
        window.__xplayUserPaused = false;
        window.__xplayPausedExternally = false;
      }
    } catch (err) {}
  }
  document.addEventListener('click', onUserPointerOrClick, true);

  function onNavigateClearLatch() {
    window.__xplayPausedExternally = false;
    window.__xplayUserPaused = false;
    videoWasPlaying = false;
  }
  window.addEventListener('yt-navigate-finish', onNavigateClearLatch, { passive: true });
  window.addEventListener('state-navigateend', onNavigateClearLatch, { passive: true });

  // Capture-phase listeners targeting ONLY #movie_player video (never feed previews)
  function onMediaEvent(e) {
    var v = e && e.target;
    if (!isWatchVideo(v)) return;
    var type = e.type;
    var now = Date.now();
    var src = v.currentSrc || v.src || '';
    if (src && lastVideoSrc && src !== lastVideoSrc) {
      lastVideoSrc = src;
      videoWasPlaying = false;
    } else if (src && !lastVideoSrc) {
      lastVideoSrc = src;
    }

    if (type === 'loadstart' || type === 'emptied') {
      videoWasPlaying = false;
      return;
    }

    if (type === 'play') {
      var allowRecent = (now - lastUserPlayGestureAt < 1500) || (now - lastNativePlayAt < 2000);
      if ((window.__xplayPausedExternally || window.__xplayUserPaused) && !allowRecent && isWatchPath() && !isAdShowing()) {
        logVideoState('auto-resume-blocked', v);
        try {
          if (window.__xplayOrigPause) {
            window.__xplayOrigPause.call(v);
          } else {
            v.pause();
          }
        } catch (err) {}
        pushMeta(v, true);
        return;
      }
      if (allowRecent) {
        window.__xplayPausedExternally = false;
        window.__xplayUserPaused = false;
      }
      logVideoState('play', v);
      pushMeta(v, true);
      return;
    }

    if (type === 'playing') {
      videoWasPlaying = true;
      logVideoState('playing', v);
      pushMeta(v, true);
      return;
    }

    if (type === 'pause') {
      // Do NOT set __xplayPausedExternally here: ad transitions and buffering also fire 'pause'.
      // __xplayPausedExternally is set ONLY by native Kotlin (call/AudioFocus loss or PiP Pause).
      videoWasPlaying = false;
      logVideoState('pause', v);
      pushMeta(v, true);
      return;
    }

    if (type === 'ended') {
      videoWasPlaying = false;
      pushMeta(v, true);
      return;
    }

    if (type === 'waiting' || type === 'stalled' || type === 'error') {
      logVideoState(type, v);
      return;
    }

    if (type === 'seeked' || type === 'loadedmetadata' || type === 'durationchange') {
      pushMeta(v, true);
      return;
    }

    if (type === 'timeupdate') {
      pushMeta(v, false);
    }
  }

  var mediaEvents = ['loadstart', 'emptied', 'play', 'playing', 'pause', 'ended', 'waiting', 'stalled', 'error', 'seeked', 'loadedmetadata', 'durationchange', 'timeupdate'];
  for (var mi = 0; mi < mediaEvents.length; mi++) {
    document.addEventListener(mediaEvents[mi], onMediaEvent, true);
  }

  window.__xplayCleanupFns.push(function() {
    for (var ci = 0; ci < shieldedEvents.length; ci++) {
      document.removeEventListener(shieldedEvents[ci], blockLifecycleEvent, true);
      window.removeEventListener(shieldedEvents[ci], blockLifecycleEvent, true);
    }
    for (var mci = 0; mci < mediaEvents.length; mci++) {
      document.removeEventListener(mediaEvents[mci], onMediaEvent, true);
    }
    for (var tci = 0; tci < trustedTapEvents.length; tci++) {
      document.removeEventListener(trustedTapEvents[tci], onAnyTrustedTap, true);
    }
    window.__xplayTrustedTapListenerInstalled = false;
    document.removeEventListener('click', onUserPointerOrClick, true);
    window.removeEventListener('yt-navigate-finish', onNavigateClearLatch);
    window.removeEventListener('state-navigateend', onNavigateClearLatch);
    if (window.__xplayOrigPause) {
      try { HTMLMediaElement.prototype.pause = window.__xplayOrigPause; } catch (e) {}
    }
    window.__xplayPauseWrapped = false;
    try { delete document.hidden; } catch (e) {}
    try { delete document.visibilityState; } catch (e) {}
    try { delete document.webkitHidden; } catch (e) {}
    try { delete document.webkitVisibilityState; } catch (e) {}
  });
})();
"""

private const val SCROLL_WATCHER_JS = """
(function() {
  if (window.__xplayScrollWatcherInstalled) return;
  window.__xplayScrollWatcherInstalled = true;
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  var lastY = window.scrollY || 0;
  var settleTimer = null;
  function emitScroll(isDown) {
    if (window.XPlayBridge && window.XPlayBridge.onScrollDirection) {
      window.XPlayBridge.onScrollDirection(isDown);
    }
  }
  function handleScroll(y) {
    var dy = y - lastY;
    lastY = y;
    if (settleTimer) clearTimeout(settleTimer);
    if (y < 40 || dy < -8) {
      emitScroll(false);
      return;
    }
    if (dy > 10) {
      emitScroll(true);
    }
    settleTimer = setTimeout(function() {
      emitScroll(false);
    }, 420);
  }
  function onScroll() {
    handleScroll(window.scrollY || document.documentElement.scrollTop || 0);
  }
  window.addEventListener('scroll', onScroll, { passive: true, capture: true });
  window.__xplayCleanupFns.push(function() {
    if (settleTimer) { clearTimeout(settleTimer); settleTimer = null; }
    window.removeEventListener('scroll', onScroll, { capture: true });
  });
})();
"""

private fun extractHost(urlOrHost: String?): String {
    if (urlOrHost.isNullOrBlank()) return ""
    val trimmed = urlOrHost.trim()
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    return runCatching { Uri.parse(candidate).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
}

/**
 * Matches ONLY exact domain or subdomain of youtube.com / youtu.be.
 * Never performs substring matching against URL paths or query parameters.
 */
internal fun isYouTubeHost(urlOrHost: String?): Boolean {
    val host = extractHost(urlOrHost)
    if (host.isEmpty()) return false
    return host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"
}

internal fun isYouTubeUrl(url: String?): Boolean = isYouTubeHost(url)

private fun isMetaHost(urlOrHost: String?): Boolean {
    val host = extractHost(urlOrHost)
    if (host.isEmpty()) return false
    return META_PASSTHROUGH_HOSTS.any { domain -> host == domain || host.endsWith(".$domain") }
}

private fun isBlockedYouTubeAdUrl(
    url: String,
    adBlockHosts: List<String> = RemoteBrowserConfig.DEFAULT_YOUTUBE_AD_BLOCK_HOSTS,
): Boolean {
    val lower = url.lowercase(Locale.US)
    val parsed = runCatching { Uri.parse(lower) }.getOrNull() ?: return false
    val host = parsed.host.orEmpty()
    if (host.isEmpty()) return false

    // Explicit Meta domain pass-through (never block even inside fallback checks)
    if (isMetaHost(host)) {
        return false
    }
    // Never block video/audio segments, thumbnails, core player API/JS, or Meta resources
    if (NEVER_BLOCK_HOSTS.any { domain -> host == domain || host.endsWith(".$domain") }) {
        return false
    }
    // Check /youtubei/v1/player/ad_break and /api/stats/ads BEFORE NEVER_BLOCK_URL_SUBSTRINGS
    if (isJsonAdStubUrl(lower)) {
        return true
    }
    if (NEVER_BLOCK_URL_SUBSTRINGS.any { lower.contains(it) }) {
        return false
    }
    if (AD_BLOCK_URL_SUBSTRINGS.any { lower.contains(it) }) {
        return true
    }
    return adBlockHosts.any { domain -> host == domain || host.endsWith(".$domain") }
}

private fun isDownloadableMediaUrl(
    url: String?,
    compiledPatterns: List<Regex> = emptyList(),
): Boolean {
    if (url.isNullOrBlank()) return false
    if (compiledPatterns.isNotEmpty()) {
        if (compiledPatterns.any { it.containsMatchIn(url) }) return true
    }
    val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    val host = parsed.host?.lowercase(Locale.US).orEmpty()
    val path = parsed.path?.lowercase(Locale.US).orEmpty()

    if (host == "youtu.be") {
        return path.trim('/').isNotEmpty()
    }
    if (host == "youtube.com" || host.endsWith(".youtube.com")) {
        return path.startsWith("/watch") ||
            path.startsWith("/shorts/") ||
            path.startsWith("/live/")
    }
    if (host == "fb.watch") {
        return path.trim('/').isNotEmpty()
    }
    if (host == "facebook.com" || host.endsWith(".facebook.com")) {
        return path.startsWith("/reel/") ||
            path.startsWith("/reels/") ||
            path.startsWith("/watch") ||
            path.startsWith("/videos/") ||
            path.contains("/videos/") ||
            path.startsWith("/share/r/") ||
            path.startsWith("/share/v/")
    }
    if (host == "instagram.com" || host.endsWith(".instagram.com")) {
        return path.startsWith("/reel/") ||
            path.startsWith("/reels/") ||
            path.startsWith("/p/") ||
            path.startsWith("/tv/")
    }
    return false
}

private fun displayHost(url: String): String {
    val host = runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: return url
    return if (host.equals("www.instagram.com", ignoreCase = true)) {
        "instagram.com"
    } else {
        host
    }
}

private fun isHttpsUrl(url: String): Boolean {
    return url.trim().startsWith("https://", ignoreCase = true)
}

private fun injectYouTubeScripts(
    view: WebView,
    config: RemoteBrowserConfig,
    isPageStarted: Boolean = false,
) {
    val xwv = view as? XPlayWebView
    val host = xwv?.currentMainHost.orEmpty()
    if (!isYouTubeHost(host) || isMetaHost(host)) return

    if (isPageStarted) {
        if (config.enableYoutubeAdSkip && xwv?.docStartAdStripInstalled != true) {
            view.evaluateJavascript(YOUTUBE_FETCH_AD_STRIP_JS, null)
        }
        return
    }

    val gen = xwv?.docGeneration ?: -1
    if (xwv != null && xwv.lastInjectedDocGen == gen) {
        return
    }
    xwv?.lastInjectedDocGen = gen

    if (config.enableYoutubeAdSkip && xwv?.docStartAdStripInstalled != true) {
        view.evaluateJavascript(YOUTUBE_FETCH_AD_STRIP_JS, null)
    }
    view.evaluateJavascript(YOUTUBE_BG_PLAY_JS, null)
    if (config.enableYoutubeAdSkip) {
        view.evaluateJavascript(YOUTUBE_AD_AND_UI_FIX_JS, null)
        val customCss = config.youtubeCustomCss.trim()
        if (customCss.isNotEmpty()) {
            val quotedCss = JSONObject.quote(customCss)
            view.evaluateJavascript("if(window.__xplayApplyCustomCss){window.__xplayApplyCustomCss($quotedCss);}", null)
        }
        val customJs = config.youtubeAdSkipJs.trim()
        if (customJs.isNotEmpty()) {
            view.evaluateJavascript(customJs, null)
        }
    }
    view.evaluateJavascript(SCROLL_WATCHER_JS, null)
}

/**
 * Custom WebView subclass that keeps Chromium media decoders alive when the
 * window becomes hidden (PiP / Audio-Only background / screen off) while on YouTube,
 * tracks strict YouTube-only ad-block isolation, and notifies scroll direction.
 */
private class XPlayWebView(context: Context) : WebView(context) {
    @Volatile
    var currentMainHost: String = ""

    @Volatile
    var isAdBlockActive: Boolean = false

    @Volatile
    var keepPlayingInBackground: Boolean = false

    @Volatile
    var docGeneration: Int = 0

    @Volatile
    var lastInjectedDocGen: Int = -1

    @Volatile
    var docStartAdStripInstalled: Boolean = false

    @Volatile
    var onScrollDirectionChanged: ((isScrollingDown: Boolean) -> Unit)? = null

    /**
     * Updates [currentMainHost] and [isAdBlockActive] immediately on the main thread.
     * When switching FROM YouTube TO any non-YouTube site, immediately disables ad-blocking,
     * stops loading stale requests, and tears down all injected YouTube styles/timers/observers.
     */
    fun updateNavigationHost(url: String?, stopWhenLeavingYouTube: Boolean) {
        val nextHost = extractHost(url)
        val prevHost = currentMainHost
        val wasYouTube = isYouTubeHost(prevHost)
        val nextIsYouTube = isYouTubeHost(nextHost)
        currentMainHost = nextHost
        isAdBlockActive = nextIsYouTube
        keepPlayingInBackground = nextIsYouTube
        if (prevHost != nextHost) {
            XPlayWebDebugLog.log("host=$nextHost adBlock=$nextIsYouTube (from=$prevHost)")
        }
        if (wasYouTube && !nextIsYouTube) {
            if (stopWhenLeavingYouTube) {
                runCatching { stopLoading() }
            }
            cleanupYouTubeArtifacts()
        }
    }

    fun cleanupYouTubeArtifacts() {
        isAdBlockActive = false
        keepPlayingInBackground = false
        lastInjectedDocGen = -1
        runCatching {
            evaluateJavascript("if(window.__xplayCleanup){window.__xplayCleanup();}", null)
        }
    }

    override fun loadUrl(url: String) {
        updateNavigationHost(url, stopWhenLeavingYouTube = true)
        super.loadUrl(url)
    }

    override fun loadUrl(url: String, additionalHttpHeaders: MutableMap<String, String>) {
        updateNavigationHost(url, stopWhenLeavingYouTube = true)
        super.loadUrl(url, additionalHttpHeaders)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        if ((keepPlayingInBackground || WebMediaBridge.shouldKeepWebAlive()) &&
            visibility != View.VISIBLE
        ) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if ((keepPlayingInBackground || WebMediaBridge.shouldKeepWebAlive()) &&
            visibility != View.VISIBLE
        ) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        val dy = t - oldt
        when {
            t < 40 -> onScrollDirectionChanged?.invoke(false)
            dy > 10 -> onScrollDirectionChanged?.invoke(true)
            dy < -8 -> onScrollDirectionChanged?.invoke(false)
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

    @JavascriptInterface
    fun onVideoStateLog(event: String?, detail: String?) {
        val ev = event?.trim().orEmpty().take(28)
        val dt = detail?.trim().orEmpty().take(160)
        if (ev.isNotEmpty()) {
            val prefix = if (ev == "page-pause-blocked") {
                "ktAudioOnly=${WebMediaBridge.isAudioOnlyBackground} "
            } else {
                ""
            }
            XPlayWebDebugLog.log("video[$ev] $prefix$dt")
        }
    }
}

/**
 * Full-screen in-app dark WebView overlay for Quick-Browse sites (YouTube, Facebook, Instagram)
 * with Material 3 pill toolbar, YouTube-scoped ad filtering, background audio playback,
 * PiP mini-player, and a debounced auto-hiding Download pill on playable video/post URLs.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
internal fun InAppBrowserOverlay(
    initialUrl: String,
    isInPipMode: Boolean = false,
    onDismiss: () -> Unit,
    onDownloadUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val appFont = XPlayThemeValues.tokens.appFontFamily

    val remoteConfig by (appContext as? XPlayApp)
        ?.remoteConfigManager?.config
        ?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(RemoteAppConfig()) }
    val browserConfig = remoteConfig.browser
    val compiledDownloadPatterns = remember(browserConfig.downloadableUrlPatterns) {
        browserConfig.downloadableUrlPatterns.mapNotNull { pat ->
            runCatching { Regex(pat, RegexOption.IGNORE_CASE) }.getOrNull()
        }
    }

    var activeInitialUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var loadProgress by remember(initialUrl) { mutableIntStateOf(0) }
    var webViewGeneration by remember(initialUrl) { mutableIntStateOf(0) }
    var isPageCommitted by remember(activeInitialUrl, webViewGeneration) { mutableStateOf(false) }
    var initialUrlLoadedForGen by remember(activeInitialUrl, webViewGeneration) { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<XPlayWebView?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isScrollingDown by remember { mutableStateOf(false) }
    var scrollSettleJob by remember { mutableStateOf<Job?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val handledIntentFallbacks = remember(activeInitialUrl, webViewGeneration) { mutableSetOf<String>() }

    val isCurrentYouTube = remember(currentUrl) { isYouTubeUrl(currentUrl) }
    val isDownloadable = remember(currentUrl, compiledDownloadPatterns) {
        isDownloadableMediaUrl(currentUrl, compiledDownloadPatterns)
    }
    val isLoading = loadProgress in 1..99
    val showLaunchOverlay = !isInPipMode && customVideoView == null && !isPageCommitted && loadProgress < 25

    fun recreateWebViewForUrl(targetUrl: String) {
        XPlayWebDebugLog.log("recreateWebView target=$targetUrl")
        webViewRef?.let { oldWv ->
            WebMediaBridge.detach(oldWv)
            runCatching {
                oldWv.cleanupYouTubeArtifacts()
                oldWv.stopLoading()
                oldWv.setOnTouchListener(null)
                oldWv.onScrollDirectionChanged = null
                (oldWv.parent as? ViewGroup)?.removeView(oldWv)
                oldWv.removeAllViews()
                oldWv.destroy()
            }
        }
        webViewRef = null
        currentUrl = targetUrl
        activeInitialUrl = targetUrl
        loadProgress = 0
        isPageCommitted = false
        initialUrlLoadedForGen = false
        webViewGeneration++
    }

    // Load activeInitialUrl strictly ONCE per (activeInitialUrl, webViewGeneration) — never inside AndroidView.update
    LaunchedEffect(webViewRef, activeInitialUrl, webViewGeneration) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!initialUrlLoadedForGen) {
            initialUrlLoadedForGen = true
            wv.loadUrl(activeInitialUrl)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    fun onScrollDirectionEvent(scrollingDown: Boolean) {
        if (!scrollingDown) {
            scrollSettleJob?.cancel()
            scrollSettleJob = null
            if (isScrollingDown) isScrollingDown = false
        } else {
            if (!isScrollingDown) isScrollingDown = true
            scrollSettleJob?.cancel()
            scrollSettleJob = scope.launch {
                delay(420L)
                isScrollingDown = false
            }
        }
    }

    val showDownloadPill = !isInPipMode && customVideoView == null && isDownloadable && !isScrollingDown
    val downloadPillAlpha by animateFloatAsState(
        targetValue = if (showDownloadPill) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "browserDownloadPillAlpha",
    )
    val downloadPillOffsetY by animateFloatAsState(
        targetValue = if (showDownloadPill) 0f else 24f,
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

    var lastAppliedPipMode by remember(initialUrl) { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(isInPipMode, isCurrentYouTube) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isInPipMode) {
            wv.setBackgroundColor(android.graphics.Color.BLACK)
        }
        if (isCurrentYouTube && lastAppliedPipMode != isInPipMode) {
            lastAppliedPipMode = isInPipMode
            WebMediaBridge.applyPipStyleNow(enter = isInPipMode)
        }
    }

    fun handleBackOrClose() {
        val cb = customViewCallback
        if (customVideoView != null && cb != null) {
            runCatching { cb.onCustomViewHidden() }
            customVideoView = null
            customViewCallback = null
            return
        }
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    BackHandler(onBack = { handleBackOrClose() })

    // Manage WebView lifecycle without pausing YouTube media, PiP video, or Audio-Only playback
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            val onYouTube = isYouTubeHost(wv.currentMainHost)
            val keepAlive = WebMediaBridge.shouldKeepWebAlive()
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                -> {
                    if (event == Lifecycle.Event.ON_STOP) {
                        WebMediaBridge.onHostStopped()
                    }
                    if (keepAlive || onYouTube || WebMediaBridge.isAudioOnlyBackground) {
                        // NEVER call webView.onPause() or pauseTimers() while in PiP / Audio-Only / YouTube background
                        if (onYouTube) {
                            WebMediaPlaybackService.onHostPaused(appContext)
                        }
                    } else {
                        wv.onPause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!WebMediaBridge.isInPipMode) {
                        val remainingGrace = WebMediaBridge.remainingAudioOnlyTransitionGraceMs()
                        WebMediaBridge.exitAudioOnlyBackground(source = "overlay-ON_RESUME")
                        if (remainingGrace == 0L) {
                            WebMediaBridge.forceResetPageFlags(source = "overlay-ON_RESUME")
                        }
                    }
                    WebMediaPlaybackService.onHostResumed()
                    wv.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Hold solid black window background while browser overlay is mounted (restore on close),
    // wire WebMediaBridge diagnostic logs, and clean up WebView and background service on close.
    DisposableEffect(Unit) {
        val logSink: (String) -> Unit = { msg -> XPlayWebDebugLog.log(msg) }
        WebMediaBridge.debugLogSink = logSink
        val hostWindow = (context as? Activity)?.window
        val prevWindowBg = hostWindow?.decorView?.background
        hostWindow?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        onDispose {
            if (WebMediaBridge.debugLogSink === logSink) {
                WebMediaBridge.debugLogSink = null
            }
            if (!WebMediaBridge.isInPipMode && hostWindow != null) {
                runCatching { hostWindow.setBackgroundDrawable(prevWindowBg) }
            }
            scrollSettleJob?.cancel()
            customViewCallback?.let { cb -> runCatching { cb.onCustomViewHidden() } }
            customVideoView = null
            customViewCallback = null
            WebMediaPlaybackService.stop(appContext)
            webViewRef?.let { wv ->
                WebMediaBridge.detach(wv)
                runCatching {
                    wv.setOnTouchListener(null)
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

    val browserToolbar: @Composable () -> Unit = {
        // Modern Single-Row Material 3 Dark Pill Toolbar (#141416 container, #242428 URL pill)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BrowserBarColor)
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { handleBackOrClose() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Center URL Pill Capsule (#242428, CircleShape, 38.dp height)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(BrowserPillColor)
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (isHttpsUrl(currentUrl)) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Secure HTTPS",
                                tint = BrowserMutedIcon,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = displayHost(currentUrl),
                            color = BrowserUrlText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = appFont,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (isLoading) webViewRef?.stopLoading() else webViewRef?.reload()
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = if (isLoading) "Stop loading" else "Reload page",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.width(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser options",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            modifier = Modifier.background(BrowserMenuColor),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Open in Browser",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open in Browser",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val target = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            },
                                        )
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Copy Link",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy Link",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val target = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                                    clipboard.setText(AnnotatedString(target))
                                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Share",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share link",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val target = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, target)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share link"))
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Clear Browser Cache & Cookies",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "Clear browser cache and cookies",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val targetWv = webViewRef
                                    val reloadUrl = targetWv?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                                    XPlayWebDebugLog.log("deepClear start url=$reloadUrl")
                                    runCatching { WebStorage.getInstance().deleteAllData() }
                                    runCatching {
                                        targetWv?.clearCache(true)
                                        targetWv?.clearHistory()
                                        targetWv?.clearFormData()
                                    }
                                    // One-time Service Worker unregister on the currently open host
                                    targetWv?.post {
                                        runCatching {
                                            targetWv.evaluateJavascript(
                                                "(function(){try{if(navigator.serviceWorker&&navigator.serviceWorker.getRegistrations){navigator.serviceWorker.getRegistrations().then(function(rs){rs.forEach(function(r){r.unregister();});});}}catch(e){}})();",
                                                null,
                                            )
                                        }
                                    }
                                    handledIntentFallbacks.clear()
                                    val cm = CookieManager.getInstance()
                                    cm.removeAllCookies {
                                        runCatching { cm.flush() }
                                        targetWv?.post {
                                            isPageCommitted = false
                                            targetWv.loadUrl(reloadUrl)
                                        }
                                    }
                                    runCatching { cm.flush() }
                                    Toast.makeText(
                                        context,
                                        "Browser cache, cookies & storage cleared",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                            if (isCurrentYouTube) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Background Audio",
                                            color = PrimaryWhite,
                                            fontFamily = appFont,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Headphones,
                                            contentDescription = "Play in background audio mode",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        XPlayWebDebugLog.log("Background Audio selected from menu")
                                        WebMediaBridge.enterAudioOnlyBackground(appContext)
                                        runCatching { (context as? Activity)?.moveTaskToBack(true) }
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Copy Debug Log",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.BugReport,
                                        contentDescription = "Copy browser debug log",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    val targetWv = webViewRef
                                    val baseLog = XPlayWebDebugLog.dump()
                                    if (targetWv == null) {
                                        clipboard.setText(AnnotatedString("$baseLog\nDOM=no-webview"))
                                        Toast.makeText(context, "Debug log copied", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val nativeInfo = "native={w=${targetWv.width},h=${targetWv.height},vis=${targetWv.visibility},alpha=${targetWv.alpha},contentH=${targetWv.contentHeight}}"
                                        val copied = AtomicBoolean(false)
                                        fun finishCopy(domJson: String) {
                                            if (copied.compareAndSet(false, true)) {
                                                clipboard.setText(AnnotatedString("$baseLog\nDOM=$domJson $nativeInfo"))
                                                Toast.makeText(context, "Debug log copied", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        scope.launch {
                                            delay(500L)
                                            finishCopy("timeout")
                                        }
                                        val probeJs = "(function(){try{var b=document.body,d=document.documentElement;var el=b||d;return JSON.stringify({url:location.href,readyState:document.readyState,w:window.innerWidth,h:window.innerHeight,scrollH:d?d.scrollHeight:-1,bg:el?getComputedStyle(el).backgroundColor:'',htmlLen:d&&d.outerHTML?d.outerHTML.length:-1,textLen:b&&b.innerText?b.innerText.trim().length:-1,bodyChildren:b&&b.children?b.children.length:-1,cookieLen:document.cookie?document.cookie.length:0,swCount:-1});}catch(e){return 'err:'+e;}})();"
                                        runCatching {
                                            targetWv.evaluateJavascript(probeJs) { result ->
                                                finishCopy(result ?: "null")
                                            }
                                        }.onFailure { err ->
                                            finishCopy("evalError:${err.message}")
                                        }
                                    }
                                },
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.width(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close browser",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Razor-thin 2.dp XPlay red loading bar flush along bottom edge of toolbar
                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                        color = BrowserAccentRed,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.dp),
                    )
                }
            }
        }
    }

    // Single stable solid-black root Box:
    // Child 1 (zIndex 0f): single stable WebView slot (no opaque background above toolbar).
    // Child 2 (zIndex 10f): visible M3 dark top toolbar (#141416), hidden in PiP / fullscreen video.
    // Child 3 (zIndex 11f): floating Download pill, hidden in PiP / fullscreen video.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Child 1: bottom layer WebView container (0.dp insets in PiP, cleared below 56.dp toolbar otherwise)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f)
                .then(
                    if (isInPipMode || customVideoView != null) {
                        Modifier
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(top = 56.dp)
                    },
                ),
        ) {
            key(activeInitialUrl, webViewGeneration) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val isInitialYouTube = isYouTubeHost(activeInitialUrl)
                            XPlayWebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                visibility = View.VISIBLE
                                alpha = 1f
                                // Keep default LAYER_TYPE_NONE so HTML5 <video> overlays render reliably on Vivo/iQOO/Android
                                setLayerType(View.LAYER_TYPE_NONE, null)
                                setBackgroundColor(android.graphics.Color.BLACK)
                                isVerticalScrollBarEnabled = true
                                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                                isNestedScrollingEnabled = true
                                setOnTouchListener { v, event ->
                                    when (event.actionMasked) {
                                        MotionEvent.ACTION_DOWN,
                                        MotionEvent.ACTION_MOVE,
                                        -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                        MotionEvent.ACTION_UP,
                                        MotionEvent.ACTION_CANCEL,
                                        -> v.parent?.requestDisallowInterceptTouchEvent(false)
                                    }
                                    false
                                }
                                updateNavigationHost(activeInitialUrl, stopWhenLeavingYouTube = false)
                                onScrollDirectionChanged = { scrollingDown ->
                                    onScrollDirectionEvent(scrollingDown)
                                }
                                val initialBrowserCfg = RemoteConfigManager.activeConfig.browser
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.loadsImagesAutomatically = true
                                settings.allowContentAccess = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.textZoom = 100
                                settings.setSupportMultipleWindows(false)
                                // Match the device WebView engine version & Client Hints.
                                // On non-YouTube (Meta) hosts, metaStripWvAndVersion toggles stripping "; wv" + "Version/4.0 "
                                // while preserving the real Chrome/xxx token so Client Hints stay aligned.
                                val baseUa = WebSettings.getDefaultUserAgent(ctx)
                                settings.userAgentString = if (isInitialYouTube) {
                                    if (initialBrowserCfg.userAgentStripWv) {
                                        baseUa.replace("; wv", "")
                                    } else {
                                        baseUa
                                    }
                                } else if (initialBrowserCfg.metaStripWvAndVersion) {
                                    baseUa
                                        .replace("; wv", "")
                                        .replace("Version/4.0 ", "")
                                        .replace(Regex("\\s{2,}"), " ")
                                        .trim()
                                } else {
                                    baseUa
                                }
                                setInitialScale(0)

                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)

                                // Expose JS bridge & document-start ad stripper strictly on YouTube WebView instances only
                                if (isInitialYouTube) {
                                    addJavascriptInterface(
                                        XPlayWebJsBridge(
                                            appContext = appContext,
                                            scrollDirectionListener = { scrollingDown ->
                                                post { onScrollDirectionEvent(scrollingDown) }
                                            },
                                        ),
                                        "XPlayBridge",
                                    )
                                    if (initialBrowserCfg.enableYoutubeAdSkip) {
                                        val installed = runCatching {
                                            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                                WebViewCompat.addDocumentStartJavaScript(
                                                    this,
                                                    YOUTUBE_FETCH_AD_STRIP_JS,
                                                    YOUTUBE_DOC_START_ORIGINS,
                                                )
                                                true
                                            } else {
                                                false
                                            }
                                        }.getOrDefault(false)
                                        docStartAdStripInstalled = installed
                                        XPlayWebDebugLog.log("docStartAdStrip installed=$installed")
                                    }
                                }

                                val reqWithFeature = runCatching {
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                        "supported"
                                    } else {
                                        "unsupported"
                                    }
                                }.getOrElse { "unavailable" }
                                val wvPkg = runCatching {
                                    WebView.getCurrentWebViewPackage()?.let { "${it.packageName}/${it.versionName}" }
                                }.getOrNull() ?: "unknown"
                                XPlayWebDebugLog.log(
                                    "init sdk=${Build.VERSION.SDK_INT} wv=$wvPkg host=$currentMainHost adBlock=$isAdBlockActive yt=$isInitialYouTube docStart=$docStartAdStripInstalled metaStrip=${initialBrowserCfg.metaStripWvAndVersion} reqWith=$reqWithFeature ua=${settings.userAgentString}",
                                )
                                onResume()

                                val webViewInstance = this
                                webChromeClient = object : WebChromeClient() {
                                    override fun getDefaultVideoPoster(): Bitmap {
                                        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?,
                                    ): Boolean {
                                        return false
                                    }

                                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                        if (consoleMessage != null) {
                                            val lvl = consoleMessage.messageLevel()
                                            if (lvl == ConsoleMessage.MessageLevel.ERROR || lvl == ConsoleMessage.MessageLevel.WARNING) {
                                                val msg = "JS $lvl [${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}] ${consoleMessage.message()}"
                                                XPlayWebDebugLog.log(msg.take(260))
                                                if (lvl == ConsoleMessage.MessageLevel.ERROR) {
                                                    Log.e(WEB_LOG_TAG, msg)
                                                } else {
                                                    Log.w(WEB_LOG_TAG, msg)
                                                }
                                            }
                                        }
                                        return super.onConsoleMessage(consoleMessage)
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) {
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        if (customVideoView != null) {
                                            callback?.onCustomViewHidden()
                                            return
                                        }
                                        customVideoView = view
                                        customViewCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        customVideoView = null
                                        customViewCallback = null
                                        webViewInstance.post {
                                            if (isYouTubeHost(webViewInstance.currentMainHost) &&
                                                !WebMediaBridge.isInPipMode &&
                                                !WebMediaBridge.isAudioOnlyBackground
                                            ) {
                                                webViewInstance.evaluateJavascript("if(window.__xplaySetPip){window.__xplaySetPip(false);}", null)
                                            }
                                        }
                                    }

                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        if (newProgress >= 25 && !isPageCommitted) {
                                            isPageCommitted = true
                                        }
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        val cleaned = title?.trim()
                                        if (!cleaned.isNullOrEmpty() && isYouTubeHost(webViewInstance.currentMainHost)) {
                                            val ytTitle = cleaned.replace(
                                                Regex("\\s*-\\s*YouTube$", RegexOption.IGNORE_CASE),
                                                "",
                                            ).trim()
                                            WebMediaBridge.currentTitle.value = ytTitle.ifEmpty { "YouTube" }
                                        }
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        // Never block sub-frames/iframes used by Meta login/hydration
                                        if (request != null && !request.isForMainFrame) {
                                            return false
                                        }
                                        val target = request?.url ?: return false
                                        val scheme = target.scheme?.lowercase(Locale.US)
                                        val targetStr = target.toString()
                                        XPlayWebDebugLog.log("shouldOverride main=${request.isForMainFrame} url=$targetStr")
                                        if (scheme == "http" || scheme == "https") {
                                            val wv = view as? XPlayWebView
                                            val wasYouTube = isYouTubeHost(wv?.currentMainHost)
                                            val nextIsYouTube = isYouTubeHost(targetStr)
                                            if (wv != null && wasYouTube != nextIsYouTube) {
                                                // Recreate WebView cleanly across YouTube <-> non-YouTube boundary
                                                wv.post { recreateWebViewForUrl(targetStr) }
                                                return true
                                            }
                                            wv?.updateNavigationHost(
                                                url = targetStr,
                                                stopWhenLeavingYouTube = true,
                                            )
                                            return false
                                        }
                                        if (scheme == "intent") {
                                            val fallback = runCatching {
                                                Intent.parseUri(targetStr, Intent.URI_INTENT_SCHEME)
                                                    .getStringExtra("browser_fallback_url")
                                            }.getOrNull()
                                            if (!fallback.isNullOrBlank() &&
                                                (fallback.startsWith("http://", true) || fallback.startsWith("https://", true)) &&
                                                !fallback.equals("about:blank", ignoreCase = true) &&
                                                handledIntentFallbacks.add(fallback)
                                            ) {
                                                XPlayWebDebugLog.log("intent fallback=$fallback")
                                                val wv = view as? XPlayWebView
                                                if (wv != null && isYouTubeHost(wv.currentMainHost) != isYouTubeHost(fallback)) {
                                                    wv.post { recreateWebViewForUrl(fallback) }
                                                } else {
                                                    view?.loadUrl(fallback)
                                                }
                                            }
                                        }
                                        // Safely swallow fb://, instagram://, market://, intent://
                                        return true
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse? {
                                        // Zero interference on non-YouTube sites; never call webView.url off main thread
                                        val wv = (view as? XPlayWebView) ?: webViewInstance
                                        if (!wv.isAdBlockActive || !isYouTubeHost(wv.currentMainHost)) {
                                            return null
                                        }
                                        val reqUrl = request?.url?.toString() ?: return null
                                        // Explicit pass-through for Meta domains & CDNs
                                        if (isMetaHost(reqUrl)) {
                                            return null
                                        }
                                        val cfg = RemoteConfigManager.activeConfig.browser
                                        if (!cfg.enableYoutubeAdSkip) {
                                            return null
                                        }
                                        if (isBlockedYouTubeAdUrl(reqUrl, cfg.youtubeAdBlockHosts)) {
                                            val origin = request.requestHeaders
                                                ?.entries
                                                ?.firstOrNull { it.key.equals("Origin", ignoreCase = true) }
                                                ?.value
                                                ?.takeIf { it.isNotBlank() }
                                                ?: "https://m.youtube.com"
                                            val isJsonStub = isJsonAdStubUrl(reqUrl)
                                            val mimeType = if (isJsonStub) "application/json" else "text/plain"
                                            val bodyBytes = if (isJsonStub) "{}".toByteArray(Charsets.UTF_8) else ByteArray(0)
                                            return WebResourceResponse(
                                                mimeType,
                                                "utf-8",
                                                200,
                                                "OK",
                                                buildAdBlockCorsHeaders(origin),
                                                ByteArrayInputStream(bodyBytes),
                                            )
                                        }
                                        return null
                                    }

                                    private fun syncPageStateAndInject(
                                        view: WebView?,
                                        url: String?,
                                        resetScroll: Boolean,
                                        isPageStarted: Boolean = false,
                                    ) {
                                        if (url.isNullOrBlank()) return
                                        val host = extractHost(url)
                                        val xwv = view as? XPlayWebView
                                        if (isPageStarted && xwv != null) {
                                            xwv.docGeneration += 1
                                            xwv.lastInjectedDocGen = -1
                                        }
                                        xwv?.updateNavigationHost(
                                            url = url,
                                            stopWhenLeavingYouTube = false,
                                        )
                                        if (currentUrl != url) currentUrl = url
                                        if (resetScroll) {
                                            scrollSettleJob?.cancel()
                                            isScrollingDown = false
                                        }
                                        val yt = isYouTubeHost(url)
                                        WebMediaBridge.updateYouTubeFlag(yt)
                                        // ZERO scripts/CSS/observers on non-YouTube hosts
                                        if (!yt || isMetaHost(host) || view == null) return
                                        injectYouTubeScripts(
                                            view = view,
                                            config = RemoteConfigManager.activeConfig.browser,
                                            isPageStarted = isPageStarted,
                                        )
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        XPlayWebDebugLog.log("onPageStarted $url")
                                        syncPageStateAndInject(view, url, resetScroll = true, isPageStarted = true)
                                    }

                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        isPageCommitted = true
                                        XPlayWebDebugLog.log("onPageCommitVisible $url")
                                        if (!url.isNullOrBlank()) {
                                            val host = extractHost(url)
                                            (view as? XPlayWebView)?.updateNavigationHost(
                                                url = url,
                                                stopWhenLeavingYouTube = false,
                                            )
                                            if (currentUrl != url) currentUrl = url
                                            val yt = isYouTubeHost(url)
                                            if (!yt || isMetaHost(host) || view == null) return
                                            injectYouTubeScripts(
                                                view = view,
                                                config = RemoteConfigManager.activeConfig.browser,
                                                isPageStarted = false,
                                            )
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        if (isMetaHost(url)) {
                                            XPlayWebDebugLog.log("doUpdateVisitedHistory reload=$isReload url=$url")
                                        }
                                        syncPageStateAndInject(view, url, resetScroll = true, isPageStarted = false)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isPageCommitted = true
                                        XPlayWebDebugLog.log("onPageFinished $url")
                                        runCatching { CookieManager.getInstance().flush() }
                                        syncPageStateAndInject(view, url, resetScroll = false, isPageStarted = false)
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        val msg = "ERR(${error?.errorCode}) main=${request?.isForMainFrame} ${error?.description} url=${request?.url}"
                                        XPlayWebDebugLog.log(msg.take(260))
                                        if (request?.isForMainFrame == true) {
                                            Log.e(WEB_LOG_TAG, msg)
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?,
                                    ) {
                                        super.onReceivedHttpError(view, request, errorResponse)
                                        val msg = "HTTP ${errorResponse?.statusCode} main=${request?.isForMainFrame} ${errorResponse?.reasonPhrase} url=${request?.url}"
                                        XPlayWebDebugLog.log(msg.take(260))
                                        if (request?.isForMainFrame == true) {
                                            Log.e(WEB_LOG_TAG, msg)
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?,
                                    ) {
                                        val msg = "SSL err=${error?.primaryError} url=${error?.url}"
                                        XPlayWebDebugLog.log(msg.take(260))
                                        Log.e(WEB_LOG_TAG, msg)
                                        // Never call handler.proceed() on SSL errors
                                        handler?.cancel()
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean {
                                        val msg = "onRenderProcessGone didCrash=${detail?.didCrash()} priority=${detail?.rendererPriorityAtExit()} host=${webViewInstance.currentMainHost}"
                                        XPlayWebDebugLog.log(msg)
                                        Log.e(WEB_LOG_TAG, msg)
                                        view?.post {
                                            runCatching {
                                                WebMediaBridge.detach(webViewInstance)
                                                (webViewInstance.parent as? ViewGroup)?.removeView(webViewInstance)
                                                webViewInstance.destroy()
                                            }
                                            webViewRef = null
                                            webViewGeneration++
                                        }
                                        return true
                                    }
                                }

                                WebMediaBridge.attach(
                                    webView = this,
                                    isYouTube = isYouTubeHost(currentMainHost),
                                    onClose = onDismiss,
                                )
                                webViewRef = this
                            }
                        },
                    )
                }

                // Matte dark launch overlay preventing black flash until page commits or reaches 25%
                androidx.compose.animation.AnimatedVisibility(
                    visible = showLaunchOverlay,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BrowserBaseColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = BrowserAccentRed,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                val fullscreenView = customVideoView
                if (fullscreenView != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(android.graphics.Color.BLACK)
                            }
                        },
                        update = { container ->
                            if (fullscreenView.parent !== container) {
                                (fullscreenView.parent as? ViewGroup)?.removeView(fullscreenView)
                                container.removeAllViews()
                                container.addView(
                                    fullscreenView,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    ),
                                )
                            }
                        },
                    )
                }
            }

        // Child 2: top browser toolbar (stable slot; visually collapsed in PiP / fullscreen video)
        val hideChrome = isInPipMode || customVideoView != null
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(10f)
                .fillMaxWidth()
                .then(
                    if (hideChrome) {
                        Modifier
                            .height(0.dp)
                            .graphicsLayer { alpha = 0f }
                    } else {
                        Modifier
                    },
                ),
        ) {
            browserToolbar()
        }

        // Child 3: compact floating red Download pill (stable slot; alpha=0 and disabled in PiP)
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .zIndex(11f)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 68.dp)
                .graphicsLayer {
                    alpha = if (hideChrome || !isDownloadable) 0f else downloadPillAlpha
                    translationY = downloadPillOffsetY
                }
                .height(if (hideChrome || !isDownloadable) 0.dp else 34.dp)
                .clip(CircleShape)
                .background(BrowserAccentRed)
                .clickable(enabled = showDownloadPill && downloadPillAlpha > 0.01f) {
                    val urlToDownload = webViewRef?.url?.takeIf { it.isNotBlank() } ?: currentUrl
                    onDownloadUrl(urlToDownload)
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Download current video",
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Download",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = appFont,
            )
        }
    }
}
