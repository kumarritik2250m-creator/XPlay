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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
internal object XPlayWebDebugLog {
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

private val AD_BLOCK_URL_SUBSTRINGS = listOf(
    "/pagead/",
    "/api/stats/ads",
    "/ptracking",
    "/ytcs/",
    "/adview",
)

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

private const val YOUTUBE_AD_AND_UI_FIX_JS = """
(function() {
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  window.__xplayCleanup = function() {
    window.__xplayInPip = false;
    window.__xplayPipActive = false;
    window.__xplayAudioOnly = false;
    window.__xplayKeepAlive = false;
    window.__xplayEnteringPip = false;
    window.__xplayMediaActive = false;
    window.__xplayDockedMode = false;
    window.__xplayUserPaused = false;
    var fns = window.__xplayCleanupFns || [];
    for (var i = 0; i < fns.length; i++) {
      try { fns[i](); } catch (e) {}
    }
    window.__xplayCleanupFns = [];
    window.__xplayAdCleanerInstalled = false;
    window.__xplayBgPlayInstalled = false;
    window.__xplayScrollWatcherInstalled = false;
  };

  var styleId = '__xplay_yt_ui_style';
  var pipStyleId = 'xplay-pip-style';
  var dockedStyleId = 'xplay-docked-style';
  var remoteStyleId = '__xplay_yt_remote_css';
  var lastStyleKey = '';

  var DEFAULT_PIP_CSS = [
    'html, body { margin: 0 !important; padding: 0 !important; width: 100vw !important; height: 100vh !important; overflow: hidden !important; background: #000 !important; }',
    '#player-container-id, .player-container, #player, #movie_player, .html5-video-player, .html5-video-container { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; min-height: 0 !important; margin: 0 !important; padding: 0 !important; transform: none !important; background: #000 !important; z-index: 2147483640 !important; }',
    'video.html5-main-video, #movie_player video, .html5-video-container video { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; margin: 0 !important; padding: 0 !important; transform: none !important; object-fit: contain !important; background: #000 !important; visibility: visible !important; opacity: 1 !important; }',
    'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-pivot-bar-renderer, .watch-below-the-player, ytm-item-section-renderer, .player-controls-content, .player-controls-top, .player-controls-middle, .player-controls-bottom, .player-controls-background, .player-controls-background-container, .ytp-chrome-top, .ytp-chrome-bottom, .ytp-gradient-top, .ytp-gradient-bottom, .ytm-autonav-toggle-button-container, .ytm-closed-captioning-button, .ytp-watermark, .branding-img-container { display: none !important; opacity: 0 !important; visibility: hidden !important; pointer-events: none !important; }'
  ].join('\n');

  var DOCKED_HIDE_PLAYER_CSS = [
    '#player-container-id, .player-container, #player, .player-size, ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-pivot-bar-renderer { display: none !important; height: 0 !important; min-height: 0 !important; max-height: 0 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; visibility: hidden !important; pointer-events: none !important; }',
    'ytm-app, #app, .page-container, ytm-watch, ytm-single-column-watch-next-results-renderer, #content { padding-top: 0 !important; margin-top: 0 !important; top: 0 !important; }'
  ].join('\n');

  function pauseAndMuteWebVideos(mute) {
    try {
      var vids = document.querySelectorAll('video');
      for (var i = 0; i < vids.length; i++) {
        vids[i].muted = !!mute;
        if (mute && !vids[i].paused) {
          var orig = window.__xplayOrigPause;
          if (orig) { orig.call(vids[i]); } else { vids[i].pause(); }
        }
      }
      if (mute) {
        var mp = document.getElementById('movie_player');
        if (mp && typeof mp.pauseVideo === 'function') {
          try { mp.pauseVideo(); } catch (e) {}
        }
      }
    } catch (e) {}
  }

  window.__xplaySetDockedMode = function(enabled, scrollTop) {
    var on = !!enabled;
    var prev = !!window.__xplayDockedMode;
    window.__xplayDockedMode = on;
    if (!document.head) return;
    var existing = document.getElementById(dockedStyleId);
    if (on) {
      if (!existing) {
        existing = document.createElement('style');
        existing.id = dockedStyleId;
        document.head.appendChild(existing);
      }
      if (existing.textContent !== DOCKED_HIDE_PLAYER_CSS) {
        existing.textContent = DOCKED_HIDE_PLAYER_CSS;
      }
      pauseAndMuteWebVideos(true);
      if (scrollTop || !prev) {
        try { window.scrollTo(0, 0); } catch (e) {}
      }
    } else {
      if (existing) existing.remove();
      if (prev) {
        pauseAndMuteWebVideos(false);
        dispatchResizeSoon();
      }
    }
  };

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
    }, 120);
  }

  function injectBaseStyles(force) {
    if (!document.head) return;
    var applyWatchFix = isWatchPage() && !isFullscreenActive() && !window.__xplayPipActive;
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

    var playerFixCss = applyWatchFix ? [
      '#player-container-id, .player-size { aspect-ratio: 16 / 9 !important; width: 100% !important; max-width: 100% !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; overflow: hidden !important; background: #000 !important; }',
      '#player-container-id .html5-video-player, #player-container-id .html5-video-container, #player-container-id video.html5-main-video, .player-size .html5-video-player, .player-size .html5-video-container, .player-size video.html5-main-video { width: 100% !important; height: 100% !important; top: 0 !important; left: 0 !important; object-fit: contain !important; visibility: visible !important; opacity: 1 !important; }'
    ].join('\n') : '';

    var nextText = adAndPromoCss + '\n' + playerFixCss;
    if (s.textContent !== nextText) {
      s.textContent = nextText;
    }
  }

  function applyPipStyle() {
    if (!document.head) return;
    var existing = document.getElementById(pipStyleId);
    if (!existing) {
      existing = document.createElement('style');
      existing.id = pipStyleId;
      document.head.appendChild(existing);
    }
    var overrideCss = (typeof window.__xplayCustomPipCss === 'string' && window.__xplayCustomPipCss.trim())
      ? window.__xplayCustomPipCss
      : DEFAULT_PIP_CSS;
    if (existing.textContent !== overrideCss) {
      existing.textContent = overrideCss;
    }
  }

  window.__xplaySetPip = function(enabled, shouldResume) {
    if (!document.head) return;
    var enter = !!enabled;
    var wasPip = !!window.__xplayInPip;
    window.__xplayInPip = enter;
    window.__xplayPipActive = enter;

    var existing = document.getElementById(pipStyleId);
    if (!enter) {
      if (existing) existing.remove();
      if (window.__xplaySyncKeepAlive) {
        window.__xplaySyncKeepAlive(false);
      } else {
        window.__xplayKeepAlive = !!window.__xplayAudioOnly;
      }
      resetPlayerInlineStyles();
      injectBaseStyles(true);
      dispatchResizeSoon();
      return;
    }

    if (!isWatchPage()) {
      return;
    }

    if (!wasPip) {
      window.__xplayKeepAliveTripped = false;
      if (window.__xplayResetKeepAliveBreaker) {
        window.__xplayResetKeepAliveBreaker();
      }
    }
    // Apply full-bleed solid-black PiP CSS immediately (no fullscreen DOM churn or delayed fallback flash)
    applyPipStyle();
    injectBaseStyles(true);

    if (window.__xplaySyncKeepAlive) {
      window.__xplaySyncKeepAlive(!wasPip && !!shouldResume);
    } else {
      window.__xplayKeepAlive = true;
    }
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
    injectBaseStyles(true);
    return;
  }
  window.__xplayAdCleanerInstalled = true;
  window.__xplayPipActive = false;
  window.__xplayInPip = false;
  window.__xplayPipEnteredFs = false;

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
    if (!window.__xplayAdCleanerInstalled) return;
    if (window.__xplayDockedMode) {
      pauseAndMuteWebVideos(true);
    }
    injectBaseStyles(false);
    hideOpenAppButtonsByText();

    var player = document.querySelector('#movie_player, .html5-video-player');
    var isAd = !!(
      player &&
      (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))
    );
    var video = document.querySelector('video');
    if (isAd) {
      var skipSelectors = [
        '.ytp-skip-ad-button',
        '.ytp-ad-skip-button',
        '.ytp-ad-skip-button-modern',
        '.ytp-ad-skip-button-slot button',
        '.ytp-ad-overlay-close-button'
      ];
      for (var i = 0; i < skipSelectors.length; i++) {
        var btn = document.querySelector(skipSelectors[i]);
        if (btn && btn.offsetParent !== null) {
          try { btn.click(); } catch (e) {}
        }
      }
      if (video && Number.isFinite(video.duration) && video.duration > 0) {
        if (!speedingAd) {
          prevMuted = video.muted;
          speedingAd = true;
        }
        video.muted = true;
        try { video.playbackRate = 16; } catch (e) {}
        try {
          var targetTime = Math.max(0, video.duration - 0.1);
          if (video.currentTime < targetTime) {
            video.currentTime = targetTime;
          }
        } catch (e) {}
      }
    } else if (video) {
      if (speedingAd || video.playbackRate !== 1) {
        try { video.playbackRate = 1; } catch (e) {}
      }
      if (speedingAd) {
        if (prevMuted !== null) video.muted = prevMuted;
        prevMuted = null;
        speedingAd = false;
      }
      if (video.style.visibility === 'hidden') video.style.removeProperty('visibility');
      if (video.style.opacity === '0') video.style.removeProperty('opacity');
    }
  }

  function onFullscreenChange() {
    if (!isFullscreenActive() && !window.__xplayPipActive) {
      resetPlayerInlineStyles();
    }
    injectBaseStyles(true);
    dispatchResizeSoon();
  }

  function onYtNavigateFinish() {
    if (!isFullscreenActive() && !window.__xplayPipActive) {
      resetPlayerInlineStyles();
    }
    injectBaseStyles(true);
    dispatchResizeSoon();
  }

  document.addEventListener('fullscreenchange', onFullscreenChange, { passive: true });
  document.addEventListener('webkitfullscreenchange', onFullscreenChange, { passive: true });
  window.addEventListener('yt-navigate-finish', onYtNavigateFinish, { passive: true });

  var moTimer = null;
  function scheduleSweep() {
    if (moTimer) return;
    moTimer = setTimeout(function() {
      moTimer = null;
      sweepAdsAndUi();
    }, 180);
  }

  sweepAdsAndUi();
  var sweepInterval = setInterval(sweepAdsAndUi, 250);
  var observer = null;
  if (document.documentElement) {
    observer = new MutationObserver(scheduleSweep);
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }

  window.__xplayCleanupFns.push(function() {
    clearInterval(sweepInterval);
    if (moTimer) { clearTimeout(moTimer); moTimer = null; }
    if (observer) { observer.disconnect(); observer = null; }
    document.removeEventListener('fullscreenchange', onFullscreenChange);
    document.removeEventListener('webkitfullscreenchange', onFullscreenChange);
    window.removeEventListener('yt-navigate-finish', onYtNavigateFinish);
    [styleId, pipStyleId, dockedStyleId, remoteStyleId].forEach(function(id) {
      var el = document.getElementById(id);
      if (el) el.remove();
    });
    resetPlayerInlineStyles();
  });
})();
"""

private const val YOUTUBE_BG_PLAY_JS = """
(function() {
  if (window.__xplayBgPlayInstalled) return;
  window.__xplayBgPlayInstalled = true;
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  window.__xplayEnteringPip = !!window.__xplayEnteringPip;
  window.__xplayKeepAlive = !!(window.__xplayInPip || window.__xplayAudioOnly || window.__xplayEnteringPip);
  window.__xplayAudioOnly = !!window.__xplayAudioOnly;
  window.__xplayUserPaused = !!window.__xplayUserPaused;
  window.__xplayMediaActive = !!window.__xplayMediaActive;
  window.__xplayKeepAliveTripped = false;

  // Override visibility, focus & lifecycle events when keep-alive, entering PiP, or active /watch media
  var origHiddenDesc = null;
  var origVisDesc = null;
  var origWkHiddenDesc = null;
  var origWkVisDesc = null;
  var origHasFocus = null;
  var origPause = null;
  var resumeTimer = null;
  var userPauseFallbackTimer = null;
  var autoResumeTimestamps = [];
  var lastBlockedPauseLogAt = 0;

  function isWatchPath() {
    var p = (location.pathname || '').toLowerCase();
    return p === '/watch' || p.indexOf('/watch/') === 0;
  }
  function isKeepAliveWatch() {
    return !!(window.__xplayKeepAlive || window.__xplayEnteringPip) && isWatchPath();
  }
  function isShieldActive() {
    return !!(window.__xplayKeepAlive || window.__xplayEnteringPip || (isWatchPath() && window.__xplayMediaActive && !window.__xplayUserPaused));
  }
  function clearResumeTimer() {
    if (resumeTimer) {
      clearTimeout(resumeTimer);
      resumeTimer = null;
    }
  }
  function resetBreaker() {
    clearResumeTimer();
    autoResumeTimestamps = [];
    window.__xplayKeepAliveTripped = false;
  }
  window.__xplayResetKeepAliveBreaker = resetBreaker;

  function resumeMedia(v) {
    try {
      var mp = document.getElementById('movie_player');
      if (mp && typeof mp.playVideo === 'function') {
        try { mp.playVideo(); } catch (e) {}
      }
      if (v && v.paused && !v.ended && v.readyState >= 2 && typeof v.play === 'function') {
        var pr = v.play();
        if (pr && typeof pr.catch === 'function') { pr.catch(function() {}); }
      }
    } catch (e) {}
  }

  window.__xplaySyncKeepAlive = function(shouldResume) {
    window.__xplayKeepAlive = !!(window.__xplayInPip || window.__xplayAudioOnly || window.__xplayEnteringPip);
    if (!window.__xplayKeepAlive) {
      resetBreaker();
      return;
    }
    if (shouldResume && !window.__xplayUserPaused && !window.__xplayKeepAliveTripped) {
      resetBreaker();
      clearResumeTimer();
      resumeTimer = setTimeout(function() {
        resumeTimer = null;
        try {
          var v = document.querySelector('video');
          if (isKeepAliveWatch() && !window.__xplayUserPaused && !window.__xplayKeepAliveTripped && v && v.paused && !v.ended && v.readyState >= 2) {
            resumeMedia(v);
          }
        } catch (e) {}
      }, 150);
    }
  };

  window.__xplaySetAudioOnly = function(enabled, shouldResume) {
    window.__xplayAudioOnly = !!enabled;
    if (enabled) resetBreaker();
    window.__xplaySyncKeepAlive(!!shouldResume);
  };

  try {
    origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden') || Object.getOwnPropertyDescriptor(document, 'hidden');
    origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState') || Object.getOwnPropertyDescriptor(document, 'visibilityState');
    origWkHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitHidden') || Object.getOwnPropertyDescriptor(document, 'webkitHidden');
    origWkVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitVisibilityState') || Object.getOwnPropertyDescriptor(document, 'webkitVisibilityState');

    Object.defineProperty(document, 'hidden', {
      get: function() {
        if (isShieldActive()) return false;
        return origHiddenDesc && origHiddenDesc.get ? origHiddenDesc.get.call(document) : false;
      },
      configurable: true
    });
    Object.defineProperty(document, 'visibilityState', {
      get: function() {
        if (isShieldActive()) return 'visible';
        return origVisDesc && origVisDesc.get ? origVisDesc.get.call(document) : 'visible';
      },
      configurable: true
    });
    Object.defineProperty(document, 'webkitHidden', {
      get: function() {
        if (isShieldActive()) return false;
        return origWkHiddenDesc && origWkHiddenDesc.get ? origWkHiddenDesc.get.call(document) : false;
      },
      configurable: true
    });
    Object.defineProperty(document, 'webkitVisibilityState', {
      get: function() {
        if (isShieldActive()) return 'visible';
        return origWkVisDesc && origWkVisDesc.get ? origWkVisDesc.get.call(document) : 'visible';
      },
      configurable: true
    });
    if (typeof document.hasFocus === 'function') {
      origHasFocus = document.hasFocus;
      document.hasFocus = function() {
        if (isShieldActive()) return true;
        return origHasFocus.call(document);
      };
    }
  } catch (e) {}

  var blockLifecycleEvent = function(e) {
    if (isShieldActive()) {
      e.stopImmediatePropagation();
    }
  };
  var shieldedEvents = ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'blur', 'freeze'];
  for (var si = 0; si < shieldedEvents.length; si++) {
    document.addEventListener(shieldedEvents[si], blockLifecycleEvent, true);
    window.addEventListener(shieldedEvents[si], blockLifecycleEvent, true);
  }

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

  var lastVideoLogTs = {};
  function logVideoState(eventName, v, extra) {
    try {
      if (!window.__xplayBgPlayInstalled || !window.XPlayBridge || !window.XPlayBridge.onVideoStateLog) return;
      var now = Date.now();
      var prev = lastVideoLogTs[eventName] || 0;
      var forceLog = eventName === 'error' || eventName === 'breaker' || eventName === 'js-pause-blocked' || eventName === 'native-pause' || (isKeepAliveWatch() && (eventName === 'pause' || eventName === 'play'));
      if (!forceLog && now - prev < 1000) return;
      lastVideoLogTs[eventName] = now;
      var player = document.querySelector('#movie_player, .html5-video-player');
      var adShowing = !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
      var ct = (v && isFinite(v.currentTime)) ? v.currentTime.toFixed(2) : 'NaN';
      var errCode = (v && v.error) ? (' err=' + v.error.code) : '';
      var detail = 't=' + ct +
        ' paused=' + !!(v && v.paused) +
        ' rs=' + (v ? v.readyState : -1) +
        ' ad=' + adShowing +
        ' userPaused=' + !!window.__xplayUserPaused +
        ' mediaActive=' + !!window.__xplayMediaActive +
        ' enteringPip=' + !!window.__xplayEnteringPip +
        ' inPip=' + !!window.__xplayInPip +
        ' audioOnly=' + !!window.__xplayAudioOnly +
        errCode +
        (extra ? (' ' + extra) : '');
      window.XPlayBridge.onVideoStateLog(eventName, detail);
    } catch (e) {}
  }

  // Idempotently wrap HTMLMediaElement.prototype.pause (YouTube-only) to block non-user JS heartbeat pauses during PiP/Audio-Only
  try {
    if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && typeof HTMLMediaElement.prototype.pause === 'function') {
      origPause = window.__xplayOrigPause || HTMLMediaElement.prototype.pause;
      window.__xplayOrigPause = origPause;
      if (!window.__xplayPauseWrapped) {
        window.__xplayPauseWrapped = true;
        HTMLMediaElement.prototype.pause = function() {
          if ((window.__xplayKeepAlive || window.__xplayEnteringPip) &&
              !window.__xplayUserPaused &&
              !this.ended &&
              this.readyState >= 2 &&
              isWatchPath()) {
            var now = Date.now();
            if (now - lastBlockedPauseLogAt >= 2000) {
              lastBlockedPauseLogAt = now;
              var frame = '';
              try {
                var lines = String(new Error('pause').stack || '').split('\n');
                for (var li = 1; li < lines.length; li++) {
                  var cleaned = lines[li].trim();
                  if (cleaned && cleaned.indexOf('__xplay') === -1) {
                    frame = cleaned.slice(0, 120);
                    break;
                  }
                }
              } catch (e) {}
              logVideoState('js-pause-blocked', this, frame);
            }
            return;
          }
          return origPause.apply(this, arguments);
        };
      }
    }
  } catch (e) {}

  // Detect real trusted user clicks on YouTube play/pause controls
  function onUserControlClick(e) {
    try {
      if (!e || !e.isTrusted || !e.target || typeof e.target.closest !== 'function') return;
      var btn = e.target.closest('.ytp-play-button, .player-control-play-pause-icon, button[aria-label*="Pause" i], button[aria-label*="Play" i]');
      if (!btn) return;
      var inPlayer = btn.closest('#movie_player, .html5-video-player, #player-container-id, .player-controls-middle');
      if (!inPlayer) return;
      var label = (btn.getAttribute('aria-label') || '').toLowerCase();
      var v = document.querySelector('video');
      var isPauseTap = label.indexOf('pause') !== -1 || (label.indexOf('play') === -1 && !!(v && !v.paused));
      if (isPauseTap) {
        window.__xplayUserPaused = true;
        window.__xplayMediaActive = false;
        clearResumeTimer();
        if (userPauseFallbackTimer) clearTimeout(userPauseFallbackTimer);
        userPauseFallbackTimer = setTimeout(function() {
          userPauseFallbackTimer = null;
          try {
            if (!window.__xplayUserPaused) return;
            var vid = document.querySelector('video');
            if (vid && !vid.paused && !vid.ended) {
              var mp = document.getElementById('movie_player');
              if (mp && typeof mp.pauseVideo === 'function') {
                try { mp.pauseVideo(); } catch (err) {}
              }
              if (window.__xplayOrigPause) {
                window.__xplayOrigPause.call(vid);
              }
            }
          } catch (err) {}
        }, 80);
      } else {
        window.__xplayUserPaused = false;
        if (isWatchPath()) window.__xplayMediaActive = true;
        resetBreaker();
      }
    } catch (err) {}
  }
  document.addEventListener('click', onUserControlClick, true);

  function hookVideo(v) {
    if (!v || v.__xplayHooked) return;
    v.__xplayHooked = true;
    v.addEventListener('play', function() {
      if (window.__xplayDockedMode) {
        try {
          v.muted = true;
          var mp = document.getElementById('movie_player');
          if (mp && typeof mp.pauseVideo === 'function') { mp.pauseVideo(); }
          var orig = window.__xplayOrigPause;
          if (orig) { orig.call(v); } else { v.pause(); }
        } catch (e) {}
        return;
      }
      clearResumeTimer();
      logVideoState('play', v);
      pushMeta(v, true);
    });
    v.addEventListener('playing', function() {
      if (window.__xplayDockedMode) {
        try {
          v.muted = true;
          var orig2 = window.__xplayOrigPause;
          if (orig2) { orig2.call(v); } else { v.pause(); }
        } catch (e) {}
        return;
      }
      clearResumeTimer();
      if (isWatchPath()) {
        window.__xplayMediaActive = true;
      }
      logVideoState('playing', v);
      pushMeta(v, true);
    });
    v.addEventListener('pause', function() {
      if (isKeepAliveWatch() && !window.__xplayUserPaused && !window.__xplayKeepAliveTripped && !v.ended && v.readyState >= 2) {
        logVideoState('native-pause', v);
        var now = Date.now();
        autoResumeTimestamps = autoResumeTimestamps.filter(function(ts) { return now - ts < 3000; });
        if (autoResumeTimestamps.length >= 3) {
          window.__xplayKeepAliveTripped = true;
          clearResumeTimer();
          var stk = '';
          try { stk = String(new Error('pause-loop').stack || '').replace(/\s+/g, ' ').slice(0, 120); } catch (e) {}
          logVideoState('breaker', v, 'max3in3s ' + stk);
        } else {
          autoResumeTimestamps.push(now);
          clearResumeTimer();
          resumeTimer = setTimeout(function() {
            resumeTimer = null;
            if (isKeepAliveWatch() && !window.__xplayUserPaused && !window.__xplayKeepAliveTripped && v.paused && !v.ended && v.readyState >= 2) {
              resumeMedia(v);
            }
          }, 150);
        }
      } else {
        logVideoState('pause', v);
      }
      pushMeta(v, true);
    });
    v.addEventListener('waiting', function() { logVideoState('waiting', v); });
    v.addEventListener('stalled', function() { logVideoState('stalled', v); });
    v.addEventListener('error', function() { logVideoState('error', v); });
    v.addEventListener('ended', function() {
      window.__xplayMediaActive = false;
      clearResumeTimer();
      pushMeta(v, true);
    });
    v.addEventListener('seeked', function() { pushMeta(v, true); });
    v.addEventListener('loadedmetadata', function() { pushMeta(v, true); });
    v.addEventListener('durationchange', function() { pushMeta(v, true); });
    v.addEventListener('timeupdate', function() { pushMeta(v, false); });
  }

  function scanVideos() {
    if (!window.__xplayBgPlayInstalled) return;
    var vids = document.querySelectorAll('video');
    for (var i = 0; i < vids.length; i++) hookVideo(vids[i]);
  }

  scanVideos();
  var scanInterval = setInterval(scanVideos, 1200);

  window.__xplayCleanupFns.push(function() {
    clearInterval(scanInterval);
    if (userPauseFallbackTimer) { clearTimeout(userPauseFallbackTimer); userPauseFallbackTimer = null; }
    resetBreaker();
    for (var ci = 0; ci < shieldedEvents.length; ci++) {
      document.removeEventListener(shieldedEvents[ci], blockLifecycleEvent, true);
      window.removeEventListener(shieldedEvents[ci], blockLifecycleEvent, true);
    }
    document.removeEventListener('click', onUserControlClick, true);
    try {
      if (window.__xplayOrigPause && typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype) {
        HTMLMediaElement.prototype.pause = window.__xplayOrigPause;
      }
    } catch (e) {}
    window.__xplayPauseWrapped = false;
    try { delete window.__xplayOrigPause; } catch (e) { window.__xplayOrigPause = null; }
    try {
      if (origHasFocus) {
        document.hasFocus = origHasFocus;
      } else {
        delete document.hasFocus;
      }
    } catch (e) {}
    try { delete document.hidden; } catch (e) {}
    try { delete document.visibilityState; } catch (e) {}
    try { delete document.webkitHidden; } catch (e) {}
    try { delete document.webkitVisibilityState; } catch (e) {}
    window.__xplayMediaActive = false;
    window.__xplayEnteringPip = false;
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

private fun injectYouTubeScripts(view: WebView, config: RemoteBrowserConfig) {
    val host = (view as? XPlayWebView)?.currentMainHost.orEmpty()
    if (!isYouTubeHost(host) || isMetaHost(host)) return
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
        val ev = event?.trim().orEmpty().take(24)
        val dt = detail?.trim().orEmpty().take(160)
        if (ev.isNotEmpty()) {
            XPlayWebDebugLog.log("video[$ev] $dt")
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
    onInterceptYouTubeVideo: ((url: String, videoId: String) -> Unit)? = null,
    onLeftYouTubeWatch: (() -> Unit)? = null,
    bypassHybridVideoIds: Set<String> = emptySet(),
    pendingFallbackLoad: Pair<String, Long>? = null,
    isDockedPlayerVisible: Boolean = false,
    isNativeFullscreen: Boolean = false,
    isWatchDockedCssActive: Boolean = false,
    dockedTopHeightDp: Dp = 0.dp,
    showBottomMiniBar: Boolean = false,
    dockedTopContent: (@Composable (Modifier) -> Unit)? = null,
    bottomOverlayContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val currentInterceptCallback by androidx.compose.runtime.rememberUpdatedState(onInterceptYouTubeVideo)
    val currentLeftWatchCallback by androidx.compose.runtime.rememberUpdatedState(onLeftYouTubeWatch)
    val currentBypassIds by androidx.compose.runtime.rememberUpdatedState(bypassHybridVideoIds)
    val currentWatchDockedCss by androidx.compose.runtime.rememberUpdatedState(isWatchDockedCssActive)
    val lastInterceptedIdRef = remember { mutableStateOf<Pair<String, Long>?>(null) }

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

    // If initialUrl changes to a different site/URL while the WebView instance is reused, navigate immediately
    // (recreating cleanly across the YouTube <-> non-YouTube boundary to strictly enforce Meta isolation).
    LaunchedEffect(initialUrl, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val reqHost = extractHost(initialUrl)
        val liveHost = wv.currentMainHost.ifBlank { extractHost(wv.url) }
        val reqIsYt = isYouTubeHost(initialUrl)
        val liveIsYt = isYouTubeHost(liveHost)
        if (reqHost.isNotEmpty() && liveHost.isNotEmpty() && reqHost != liveHost) {
            XPlayWebDebugLog.log("initialUrl changed host=$liveHost -> $reqHost (recreate=${reqIsYt != liveIsYt})")
            if (reqIsYt != liveIsYt) {
                recreateWebViewForUrl(initialUrl)
            } else {
                currentUrl = initialUrl
                activeInitialUrl = initialUrl
                wv.loadUrl(initialUrl)
            }
        }
    }

    // Handle silent fallback URL reload strictly for matching platform (never let stale YouTube fallback hijack FB/IG)
    LaunchedEffect(pendingFallbackLoad?.second, webViewRef) {
        val fallback = pendingFallbackLoad ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        val targetUrl = fallback.first
        if (isYouTubeHost(targetUrl) != isYouTubeHost(initialUrl)) {
            XPlayWebDebugLog.log("ignored stale cross-site fallback=$targetUrl while initial=$initialUrl")
            return@LaunchedEffect
        }
        if (isYouTubeHost(wv.currentMainHost) != isYouTubeHost(targetUrl)) {
            recreateWebViewForUrl(targetUrl)
        } else {
            currentUrl = targetUrl
            wv.loadUrl(targetUrl)
        }
    }

    // Sync YouTube-only docked CSS & mute/pause guard with native ExoPlayer state (never runs on non-YouTube hosts)
    LaunchedEffect(isWatchDockedCssActive, isCurrentYouTube, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!isYouTubeHost(wv.currentMainHost)) return@LaunchedEffect
        val active = isWatchDockedCssActive && isCurrentYouTube
        wv.evaluateJavascript(
            "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode($active, $active);}",
            null,
        )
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
            val shouldResume = isInPipMode && WebMediaBridge.wasPlayingBeforePip && !WebMediaBridge.userPaused
            WebMediaBridge.applyPipStyleNow(enter = isInPipMode, shouldResume = shouldResume)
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
                    if (keepAlive || onYouTube) {
                        // NEVER call webView.onPause() or pauseTimers() while in PiP / Audio-Only / YouTube background
                        if (onYouTube) {
                            WebMediaPlaybackService.onHostPaused(appContext)
                        }
                    } else {
                        wv.onPause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    val wasAudioOnly = WebMediaBridge.isAudioOnlyBackground
                    if (!WebMediaBridge.isInPipMode) {
                        WebMediaBridge.exitAudioOnlyBackground()
                    }
                    WebMediaPlaybackService.onHostResumed()
                    wv.onResume()
                    if (onYouTube && wasAudioOnly && !WebMediaBridge.isInPipMode) {
                        wv.post {
                            wv.evaluateJavascript(
                                "if(window.__xplaySyncKeepAlive){window.__xplaySyncKeepAlive(false);}",
                                null,
                            )
                        }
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
                                    val lastCrash = com.xplay.media.crash.LastCrashRecorder.readLastCrash(appContext)
                                    if (targetWv == null) {
                                        clipboard.setText(AnnotatedString("$baseLog\nDOM=no-webview\nLAST_CRASH=$lastCrash"))
                                        Toast.makeText(context, "Debug log copied", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val nativeInfo = "native={w=${targetWv.width},h=${targetWv.height},vis=${targetWv.visibility},alpha=${targetWv.alpha},contentH=${targetWv.contentHeight}}"
                                        val copied = AtomicBoolean(false)
                                        fun finishCopy(domJson: String) {
                                            if (copied.compareAndSet(false, true)) {
                                                clipboard.setText(AnnotatedString("$baseLog\nDOM=$domJson $nativeInfo\nLAST_CRASH=$lastCrash"))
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

    // Single stable solid-black root Box (WebView stays mounted in ONE slot forever — zero reload/scroll loss):
    // Child 1 (zIndex 0f): single stable WebView slot.
    // Child 2 (zIndex 10f): visible M3 dark top toolbar (#141416), hidden in docked watch / fullscreen / PiP.
    // Child 3 (zIndex 11f): floating Download pill or bottom NativeMiniPlayerBar.
    // Child 4 (zIndex 12f): docked top 16:9 (or fullscreen / PiP full-bleed) Native Media3 ExoPlayer.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Child 1: bottom layer WebView container (0.dp insets in PiP/fullscreen, below 16:9 player when docked, below 56.dp bar otherwise)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f)
                .then(
                    if (isInPipMode || customVideoView != null || isNativeFullscreen) {
                        Modifier
                    } else {
                        Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(
                                top = if (isCurrentYouTube && isDockedPlayerVisible) dockedTopHeightDp else 56.dp,
                                bottom = if (isCurrentYouTube && showBottomMiniBar) 56.dp else 0.dp,
                            )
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

                                // Expose JS bridge strictly on YouTube WebView instances only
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
                                }

                                val reqWithFeature = runCatching {
                                    val cls = Class.forName("androidx.webkit.WebViewFeature")
                                    val field = cls.getField("REQUESTED_WITH_HEADER_ALLOW_LIST")
                                    val featureName = field.get(null) as String
                                    val isSupported = cls.getMethod("isFeatureSupported", String::class.java)
                                        .invoke(null, featureName) as Boolean
                                    if (isSupported) "supported" else "unsupported"
                                }.getOrElse { "unavailable" }
                                val wvPkg = runCatching {
                                    WebView.getCurrentWebViewPackage()?.let { "${it.packageName}/${it.versionName}" }
                                }.getOrNull() ?: "unknown"
                                XPlayWebDebugLog.log(
                                    "init sdk=${Build.VERSION.SDK_INT} wv=$wvPkg host=$currentMainHost adBlock=$isAdBlockActive yt=$isInitialYouTube metaStrip=${initialBrowserCfg.metaStripWvAndVersion} reqWith=$reqWithFeature ua=${settings.userAgentString}",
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
                                                webViewInstance.evaluateJavascript("if(window.__xplaySetPip){window.__xplaySetPip(false, false);}", null)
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
                                            if (nextIsYouTube && !isMetaHost(targetStr)) {
                                                val interceptCb = currentInterceptCallback
                                                val hybridOn = RemoteConfigManager.activeConfig.browser.hybridEnabled
                                                if (hybridOn && interceptCb != null) {
                                                    val vid = com.xplay.media.hybrid.YouTubeStreamResolver.extractYouTubeVideoId(targetStr)
                                                    if (vid != null && !currentBypassIds.contains(vid)) {
                                                        val now = System.currentTimeMillis()
                                                        val last = lastInterceptedIdRef.value
                                                        if (last == null || last.first != vid || now - last.second > 1_200L) {
                                                            lastInterceptedIdRef.value = vid to now
                                                            XPlayWebDebugLog.log("hybrid: docked nav shouldOverride id=$vid")
                                                            wv?.evaluateJavascript(
                                                                "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode(true,true);}",
                                                                null,
                                                            )
                                                            interceptCb(targetStr, vid)
                                                        }
                                                    } else if (vid == null) {
                                                        currentLeftWatchCallback?.invoke()
                                                    }
                                                }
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
                                            return WebResourceResponse(
                                                "text/plain",
                                                "utf-8",
                                                200,
                                                "OK",
                                                buildAdBlockCorsHeaders(origin),
                                                ByteArrayInputStream(ByteArray(0)),
                                            )
                                        }
                                        return null
                                    }

                                    private fun syncPageStateAndInject(view: WebView?, url: String?, resetScroll: Boolean) {
                                        if (url.isNullOrBlank()) return
                                        val host = extractHost(url)
                                        (view as? XPlayWebView)?.updateNavigationHost(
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
                                        injectYouTubeScripts(view, RemoteConfigManager.activeConfig.browser)
                                        val vid = com.xplay.media.hybrid.YouTubeStreamResolver.extractYouTubeVideoId(url)
                                        val shouldDockCss = currentWatchDockedCss && vid != null && !currentBypassIds.contains(vid)
                                        view.evaluateJavascript(
                                            "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode($shouldDockCss, false);}",
                                            null,
                                        )
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        XPlayWebDebugLog.log("onPageStarted $url")
                                        syncPageStateAndInject(view, url, resetScroll = true)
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
                                            injectYouTubeScripts(view, RemoteConfigManager.activeConfig.browser)
                                            val vid = com.xplay.media.hybrid.YouTubeStreamResolver.extractYouTubeVideoId(url)
                                            val shouldDockCss = currentWatchDockedCss && vid != null && !currentBypassIds.contains(vid)
                                            view.evaluateJavascript(
                                                "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode($shouldDockCss, false);}",
                                                null,
                                            )
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        if (isMetaHost(url)) {
                                            XPlayWebDebugLog.log("doUpdateVisitedHistory reload=$isReload url=$url")
                                        } else if (!url.isNullOrBlank() && isYouTubeHost(url)) {
                                            val interceptCb = currentInterceptCallback
                                            val hybridOn = RemoteConfigManager.activeConfig.browser.hybridEnabled
                                            if (hybridOn && interceptCb != null) {
                                                val vid = com.xplay.media.hybrid.YouTubeStreamResolver.extractYouTubeVideoId(url)
                                                if (vid != null && !currentBypassIds.contains(vid)) {
                                                    val now = System.currentTimeMillis()
                                                    val last = lastInterceptedIdRef.value
                                                    if (isReload || last == null || last.first != vid || now - last.second > 1_200L) {
                                                        lastInterceptedIdRef.value = vid to now
                                                        XPlayWebDebugLog.log("hybrid: docked spa id=$vid")
                                                        view?.evaluateJavascript(
                                                            "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode(true,true);}",
                                                            null,
                                                        )
                                                        interceptCb(url, vid)
                                                    }
                                                } else if (vid == null) {
                                                    lastInterceptedIdRef.value = null
                                                    view?.evaluateJavascript(
                                                        "if(window.__xplaySetDockedMode){window.__xplaySetDockedMode(false,false);}",
                                                        null,
                                                    )
                                                    currentLeftWatchCallback?.invoke()
                                                }
                                            }
                                        }
                                        syncPageStateAndInject(view, url, resetScroll = true)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isPageCommitted = true
                                        XPlayWebDebugLog.log("onPageFinished $url")
                                        runCatching { CookieManager.getInstance().flush() }
                                        syncPageStateAndInject(view, url, resetScroll = false)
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

        val effectiveDocked = isCurrentYouTube && isDockedPlayerVisible
        val effectiveFullscreen = isCurrentYouTube && isNativeFullscreen
        val effectiveMiniBar = isCurrentYouTube && showBottomMiniBar

        // Child 2: top browser toolbar (hidden in docked watch, fullscreen, or PiP)
        if (!isInPipMode && customVideoView == null && !effectiveDocked && !effectiveFullscreen) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f)
                    .fillMaxWidth(),
            ) {
                browserToolbar()
            }
        }

        // Child 3: compact floating red Download pill (only outside docked watch/fullscreen/PiP)
        if (!isInPipMode && customVideoView == null && !effectiveDocked && !effectiveFullscreen && isDownloadable && downloadPillAlpha > 0.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .zIndex(11f)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 68.dp)
                    .graphicsLayer {
                        alpha = downloadPillAlpha
                        translationY = downloadPillOffsetY
                    }
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(BrowserAccentRed)
                    .clickable(enabled = showDownloadPill) {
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

        // Child 3b: compact YouTube-style bottom Miniplayer Bar when docked player is minimized / Audio-Only
        if (!isInPipMode && !effectiveFullscreen && effectiveMiniBar && bottomOverlayContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(11f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                bottomOverlayContent()
            }
        }

        // Child 4: Docked top 16:9 Native Media3 ExoPlayer (or fillMaxSize in landscape fullscreen / PiP)
        if (dockedTopContent != null && (effectiveDocked || effectiveFullscreen)) {
            val playerSlotModifier = if (effectiveFullscreen || isInPipMode) {
                Modifier
                    .fillMaxSize()
                    .zIndex(20f)
            } else {
                Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(12f)
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding()
                    .height(dockedTopHeightDp)
            }
            dockedTopContent(playerSlotModifier)
        }
    }
}
