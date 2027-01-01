package com.xplay.media.browser

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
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
import java.util.Locale

private val BrowserBaseColor = Color(0xFF0F0F0F)
private val BrowserBarColor = Color(0xFF0F0F0F)
private val BrowserPillColor = Color(0xFF1F2024)
private val BrowserMenuColor = Color(0xFF1C1D23)
private val BrowserAccentRed = Color(0xFFE50914)
private val BrowserMutedIcon = Color(0xFFB0B3BE)

private const val WEB_LOG_TAG = "XPlayWeb"

private val EMPTY_AD_CORS_HEADERS = mapOf(
    "Access-Control-Allow-Origin" to "*",
    "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers" to "*",
    "Cache-Control" to "no-store",
)

private val AD_BLOCK_URL_SUBSTRINGS = listOf(
    "/pagead/",
    "/api/stats/ads",
    "/ptracking",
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
)

private const val YOUTUBE_AD_AND_UI_FIX_JS = """
(function() {
  window.__xplayCleanupFns = window.__xplayCleanupFns || [];
  window.__xplayCleanup = function() {
    window.__xplayInPip = false;
    window.__xplayPipActive = false;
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
  var pipStyleId = '__xplay_yt_pip_style';
  var remoteStyleId = '__xplay_yt_remote_css';
  var lastStyleKey = '';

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

  function applyPipFallbackStyle() {
    if (!document.head) return;
    var existing = document.getElementById(pipStyleId);
    if (!existing) {
      existing = document.createElement('style');
      existing.id = pipStyleId;
      document.head.appendChild(existing);
    }
    existing.textContent = [
      'html,body{overflow:hidden!important;background:#000!important;margin:0!important;padding:0!important;}',
      'ytm-app > *:not(#player-container-id),ytm-mobile-topbar-renderer,ytm-pivot-bar-renderer,.watch-below-the-player,ytm-single-column-watch-next-results-renderer{display:none!important;}',
      '#player-container-id{position:fixed!important;inset:0!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;z-index:999999!important;background:#000!important;padding:0!important;margin:0!important;}',
      '#player-container-id .player-size,#player-container-id #player,#player-container-id .player-container,#player-container-id #movie_player,#player-container-id .html5-video-player,#player-container-id .html5-video-container{width:100%!important;height:100%!important;max-height:100%!important;background:#000!important;}',
      '#player-container-id video,.html5-main-video{width:100%!important;height:100%!important;object-fit:contain!important;visibility:visible!important;opacity:1!important;}'
    ].join('\n');
  }

  window.__xplaySetPip = function(enabled, shouldResume) {
    if (!document.head) return;
    var enter = !!enabled;
    window.__xplayInPip = enter;
    window.__xplayPipActive = enter;

    var existing = document.getElementById(pipStyleId);
    if (!enter) {
      if (existing) existing.remove();
      if (window.__xplayPipEnteredFs) {
        window.__xplayPipEnteredFs = false;
        try {
          if (document.fullscreenElement && document.exitFullscreen) {
            document.exitFullscreen().catch(function() {});
          } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
            document.webkitExitFullscreen();
          }
        } catch (e) {}
      }
      resetPlayerInlineStyles();
      injectBaseStyles(true);
      dispatchResizeSoon();
      return;
    }

    if (!isWatchPage()) {
      return;
    }

    // Preferred: enter HTML5 fullscreen so WebChromeClient.onShowCustomView owns the native surface
    var enteredFs = false;
    try {
      if (!isFullscreenActive()) {
        var fsBtn = document.querySelector('button.fullscreen-icon, .ytp-fullscreen-button, button[aria-label*="Full screen" i]');
        var v = document.querySelector('video');
        if (fsBtn && fsBtn.offsetParent !== null) {
          fsBtn.click();
          enteredFs = true;
        } else if (v && v.requestFullscreen) {
          v.requestFullscreen().catch(function() {
            if (window.__xplayInPip) applyPipFallbackStyle();
          });
          enteredFs = true;
        } else if (v && v.webkitRequestFullscreen) {
          v.webkitRequestFullscreen();
          enteredFs = true;
        }
      } else {
        enteredFs = true;
      }
    } catch (e) {
      enteredFs = false;
    }
    window.__xplayPipEnteredFs = enteredFs;

    // Fallback: pin #player-container-id cleanly and hide siblings if custom view doesn't take over
    setTimeout(function() {
      if (window.__xplayInPip && !isFullscreenActive()) {
        applyPipFallbackStyle();
      }
    }, enteredFs ? 160 : 0);

    injectBaseStyles(true);

    // Resume playback if Activity transition momentarily paused the video
    if (shouldResume) {
      setTimeout(function() {
        try {
          var v2 = document.querySelector('video');
          if (window.__xplayInPip && v2 && v2.paused && !v2.ended) {
            v2.play().catch(function() {});
          }
        } catch (e) {}
      }, 200);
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
    injectBaseStyles(false);
    hideOpenAppButtonsByText();

    var player = document.querySelector('#movie_player, .html5-video-player');
    var isAd = !!(
      (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) ||
      document.querySelector('.ad-showing, .ad-interrupting')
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
      if (video) {
        if (!speedingAd) {
          prevMuted = video.muted;
          speedingAd = true;
        }
        video.muted = true;
        try { video.playbackRate = 16; } catch (e) {}
        if (Number.isFinite(video.duration) && video.duration > 0) {
          try {
            var targetTime = Math.max(0, video.duration - 0.1);
            if (video.currentTime < targetTime) {
              video.currentTime = targetTime;
            }
          } catch (e) {}
        }
      }
    } else if (video) {
      if (speedingAd) {
        try { video.playbackRate = 1; } catch (e) {}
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
    [styleId, pipStyleId, remoteStyleId].forEach(function(id) {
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

  // Override visibility ONLY while window.__xplayInPip === true on YouTube /watch
  var origHiddenDesc = null;
  var origVisDesc = null;
  var origWkHiddenDesc = null;
  var origWkVisDesc = null;
  function isPipWatch() {
    var p = (location.pathname || '').toLowerCase();
    return !!window.__xplayInPip && (p === '/watch' || p.indexOf('/watch/') === 0);
  }
  try {
    origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden') || Object.getOwnPropertyDescriptor(document, 'hidden');
    origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState') || Object.getOwnPropertyDescriptor(document, 'visibilityState');
    origWkHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitHidden') || Object.getOwnPropertyDescriptor(document, 'webkitHidden');
    origWkVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, 'webkitVisibilityState') || Object.getOwnPropertyDescriptor(document, 'webkitVisibilityState');

    Object.defineProperty(document, 'hidden', {
      get: function() {
        if (isPipWatch()) return false;
        return origHiddenDesc && origHiddenDesc.get ? origHiddenDesc.get.call(document) : false;
      },
      configurable: true
    });
    Object.defineProperty(document, 'visibilityState', {
      get: function() {
        if (isPipWatch()) return 'visible';
        return origVisDesc && origVisDesc.get ? origVisDesc.get.call(document) : 'visible';
      },
      configurable: true
    });
    Object.defineProperty(document, 'webkitHidden', {
      get: function() {
        if (isPipWatch()) return false;
        return origWkHiddenDesc && origWkHiddenDesc.get ? origWkHiddenDesc.get.call(document) : false;
      },
      configurable: true
    });
    Object.defineProperty(document, 'webkitVisibilityState', {
      get: function() {
        if (isPipWatch()) return 'visible';
        return origWkVisDesc && origWkVisDesc.get ? origWkVisDesc.get.call(document) : 'visible';
      },
      configurable: true
    });
  } catch (e) {}

  var blockVisibilityInPip = function(e) {
    if (isPipWatch()) {
      e.stopImmediatePropagation();
    }
  };
  document.addEventListener('visibilitychange', blockVisibilityInPip, true);
  document.addEventListener('webkitvisibilitychange', blockVisibilityInPip, true);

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
    if (!window.__xplayBgPlayInstalled) return;
    var vids = document.querySelectorAll('video');
    for (var i = 0; i < vids.length; i++) hookVideo(vids[i]);
  }

  scanVideos();
  var scanInterval = setInterval(scanVideos, 1200);

  window.__xplayCleanupFns.push(function() {
    clearInterval(scanInterval);
    document.removeEventListener('visibilitychange', blockVisibilityInPip, true);
    document.removeEventListener('webkitvisibilitychange', blockVisibilityInPip, true);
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
    val host = (view as? BackgroundAudioWebView)?.currentMainHost.orEmpty()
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
 * window becomes hidden (screen off / app minimized) while on YouTube, tracks
 * strict YouTube-only ad-block isolation, and notifies scroll direction for the Download pill.
 */
private class BackgroundAudioWebView(context: Context) : WebView(context) {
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
        val wasYouTube = isYouTubeHost(currentMainHost)
        val nextIsYouTube = isYouTubeHost(nextHost)
        currentMainHost = nextHost
        isAdBlockActive = nextIsYouTube
        keepPlayingInBackground = nextIsYouTube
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
        if ((keepPlayingInBackground || WebMediaBridge.isInPipMode) && visibility != View.VISIBLE) {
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

    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var loadProgress by remember(initialUrl) { mutableIntStateOf(0) }
    var webViewGeneration by remember(initialUrl) { mutableIntStateOf(0) }
    var isPageCommitted by remember(initialUrl, webViewGeneration) { mutableStateOf(false) }
    var initialUrlLoadedForGen by remember(initialUrl, webViewGeneration) { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<BackgroundAudioWebView?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isScrollingDown by remember { mutableStateOf(false) }
    var scrollSettleJob by remember { mutableStateOf<Job?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val handledIntentFallbacks = remember(initialUrl, webViewGeneration) { mutableSetOf<String>() }

    val isCurrentYouTube = remember(currentUrl) { isYouTubeUrl(currentUrl) }
    val isDownloadable = remember(currentUrl, compiledDownloadPatterns) {
        isDownloadableMediaUrl(currentUrl, compiledDownloadPatterns)
    }
    val isLoading = loadProgress in 1..99
    val showLaunchOverlay = !isInPipMode && customVideoView == null && !isPageCommitted && loadProgress < 25

    // Load initialUrl strictly ONCE per (initialUrl, webViewGeneration) — never inside AndroidView.update
    LaunchedEffect(webViewRef, initialUrl, webViewGeneration) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!initialUrlLoadedForGen) {
            initialUrlLoadedForGen = true
            wv.loadUrl(initialUrl)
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

    LaunchedEffect(isInPipMode, isCurrentYouTube) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isInPipMode) {
            wv.setBackgroundColor(android.graphics.Color.BLACK)
        }
        if (isCurrentYouTube) {
            val shouldResume = isInPipMode && WebMediaBridge.wasPlayingBeforePip
            wv.post {
                wv.evaluateJavascript("if(window.__xplaySetPip){window.__xplaySetPip($isInPipMode, $shouldResume);}", null)
            }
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

    // Manage WebView lifecycle without pausing YouTube media or PiP video
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            val onYouTube = isYouTubeHost(wv.currentMainHost)
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (WebMediaBridge.isInPipMode) {
                        // NEVER call webView.onPause() or pauseTimers() while in PiP
                        if (onYouTube) {
                            WebMediaPlaybackService.onHostPaused(appContext)
                        }
                    } else if (onYouTube) {
                        WebMediaPlaybackService.onHostPaused(appContext)
                    } else {
                        wv.onPause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    WebMediaPlaybackService.onHostResumed()
                    wv.onResume()
                    if (onYouTube) {
                        injectYouTubeScripts(wv, RemoteConfigManager.activeConfig.browser)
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
            if (!isInPipMode && customVideoView == null) {
                // Modern Single-Row Material 3 Dark Pill Toolbar (#0F0F0F)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .background(BrowserBarColor),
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
                                tint = PrimaryWhite,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        // Center URL Pill Capsule (#1F2024, CircleShape, 38.dp height)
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
                                color = PrimaryWhite,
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
                                    tint = BrowserMutedIcon,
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
                                    tint = PrimaryWhite,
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
                                        runCatching {
                                            targetWv?.clearCache(true)
                                            targetWv?.clearHistory()
                                            targetWv?.clearFormData()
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
                                            "Browser cache & cookies cleared",
                                            Toast.LENGTH_SHORT,
                                        ).show()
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
                                tint = PrimaryWhite,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                key(initialUrl, webViewGeneration) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            BackgroundAudioWebView(ctx).apply {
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
                                updateNavigationHost(initialUrl, stopWhenLeavingYouTube = false)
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
                                // Match the device WebView engine version & Client Hints (avoid stale hardcoded Chrome UAs)
                                val baseUa = WebSettings.getDefaultUserAgent(ctx)
                                settings.userAgentString = if (initialBrowserCfg.userAgentStripWv) {
                                    baseUa.replace("; wv", "")
                                } else {
                                    baseUa
                                }
                                setInitialScale(0)

                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)

                                addJavascriptInterface(
                                    XPlayWebJsBridge(
                                        appContext = appContext,
                                        scrollDirectionListener = { scrollingDown ->
                                            post { onScrollDirectionEvent(scrollingDown) }
                                        },
                                    ),
                                    "XPlayBridge",
                                )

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
                                        if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                            Log.e(
                                                WEB_LOG_TAG,
                                                "JS error [${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}] ${consoleMessage.message()}",
                                            )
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
                                            if (isYouTubeHost(webViewInstance.currentMainHost) && !WebMediaBridge.isInPipMode) {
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
                                        if (scheme == "http" || scheme == "https") {
                                            (view as? BackgroundAudioWebView)?.updateNavigationHost(
                                                url = target.toString(),
                                                stopWhenLeavingYouTube = true,
                                            )
                                            return false
                                        }
                                        if (scheme == "intent") {
                                            val fallback = runCatching {
                                                Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME)
                                                    .getStringExtra("browser_fallback_url")
                                            }.getOrNull()
                                            if (!fallback.isNullOrBlank() &&
                                                (fallback.startsWith("http://", true) || fallback.startsWith("https://", true)) &&
                                                !fallback.equals("about:blank", ignoreCase = true) &&
                                                handledIntentFallbacks.add(fallback)
                                            ) {
                                                view?.loadUrl(fallback)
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
                                        val wv = (view as? BackgroundAudioWebView) ?: webViewInstance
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
                                            return WebResourceResponse(
                                                "text/plain",
                                                "utf-8",
                                                204,
                                                "No Content",
                                                EMPTY_AD_CORS_HEADERS,
                                                ByteArrayInputStream(ByteArray(0)),
                                            )
                                        }
                                        return null
                                    }

                                    private fun syncPageStateAndInject(view: WebView?, url: String?, resetScroll: Boolean) {
                                        if (url.isNullOrBlank()) return
                                        val host = extractHost(url)
                                        (view as? BackgroundAudioWebView)?.updateNavigationHost(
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
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        syncPageStateAndInject(view, url, resetScroll = true)
                                    }

                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        isPageCommitted = true
                                        if (!url.isNullOrBlank()) {
                                            val host = extractHost(url)
                                            (view as? BackgroundAudioWebView)?.updateNavigationHost(
                                                url = url,
                                                stopWhenLeavingYouTube = false,
                                            )
                                            if (currentUrl != url) currentUrl = url
                                            val yt = isYouTubeHost(url)
                                            if (!yt || isMetaHost(host) || view == null) return
                                            injectYouTubeScripts(view, RemoteConfigManager.activeConfig.browser)
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        syncPageStateAndInject(view, url, resetScroll = true)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        isPageCommitted = true
                                        runCatching { CookieManager.getInstance().flush() }
                                        syncPageStateAndInject(view, url, resetScroll = false)
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            Log.e(
                                                WEB_LOG_TAG,
                                                "Main-frame error (${error?.errorCode}): ${error?.description} url=${request.url}",
                                            )
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?,
                                    ) {
                                        super.onReceivedHttpError(view, request, errorResponse)
                                        if (request?.isForMainFrame == true) {
                                            Log.e(
                                                WEB_LOG_TAG,
                                                "HTTP ${errorResponse?.statusCode} ${errorResponse?.reasonPhrase} url=${request.url}",
                                            )
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?,
                                    ) {
                                        Log.e(
                                            WEB_LOG_TAG,
                                            "SSL error ${error?.primaryError} url=${error?.url}",
                                        )
                                        // Never call handler.proceed() on SSL errors
                                        handler?.cancel()
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean {
                                        Log.e(
                                            WEB_LOG_TAG,
                                            "Renderer crashed didCrash=${detail?.didCrash()} priority=${detail?.rendererPriorityAtExit()} host=${webViewInstance.currentMainHost}",
                                        )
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
        }

        // Compact floating red Download pill (ONLY on playable video/post pages, tightened to minimize overlap)
        if (!isInPipMode && customVideoView == null && isDownloadable && downloadPillAlpha > 0.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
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
    }
}
