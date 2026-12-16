package io.freeflix.tv.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import io.freeflix.tv.data.api.YOUTUBE_ID_REGEX
import kotlinx.coroutines.delay

actual val supportsInlineTrailerAutoplay: Boolean = true

actual fun openExternalTrailer(youtubeId: String): Boolean = false

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
actual fun TrailerBackdropPlayer(
    youtubeIds: List<String>,
    active: Boolean,
    muted: Boolean,
    dwellMs: Long,
    onPlayingChanged: (Boolean) -> Unit,
    onAutoMuted: () -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    val latestOnPlayingChanged = rememberUpdatedState(onPlayingChanged)
    val latestOnAutoMuted = rememberUpdatedState(onAutoMuted)
    val latestMuted = rememberUpdatedState(muted)

    var appInForeground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true
        )
    }
    val validYoutubeIds = remember(youtubeIds) {
        youtubeIds.map { it.trim() }.filter { YOUTUBE_ID_REGEX.matches(it) }
    }
    var currentIndex by remember(validYoutubeIds) { mutableIntStateOf(0) }
    var dwellElapsed by remember(active, appInForeground, validYoutubeIds) { mutableStateOf(false) }
    var isPlaying by remember(active, appInForeground, validYoutubeIds, currentIndex) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> {
                    appInForeground = false
                    isPlaying = false
                    latestOnPlayingChanged.value(false)
                }
                Lifecycle.Event.ON_RESUME -> {
                    appInForeground = true
                }
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            latestOnPlayingChanged.value(false)
        }
    }

    LaunchedEffect(active, appInForeground, validYoutubeIds) {
        if (active && appInForeground && validYoutubeIds.isNotEmpty()) {
            dwellElapsed = false
            delay(dwellMs)
            dwellElapsed = true
        } else {
            dwellElapsed = false
            isPlaying = false
            latestOnPlayingChanged.value(false)
        }
    }

    val currentYoutubeId = validYoutubeIds.getOrNull(currentIndex)
    val showVideo = active && appInForeground && dwellElapsed && currentYoutubeId != null
    val videoAlpha by animateFloatAsState(
        targetValue = if (showVideo && isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 550)
    )

    Box(modifier = modifier) {
        val activeYtId = currentYoutubeId
        if (active && appInForeground && dwellElapsed && activeYtId != null) {
            key(activeYtId) {
                val mainHandler = remember { Handler(Looper.getMainLooper()) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                LaunchedEffect(muted, webViewRef) {
                    webViewRef?.evaluateJavascript(
                        "window.setVelvetMuted && window.setVelvetMuted($muted);",
                        null
                    )
                }

                DisposableEffect(webViewRef) {
                    val wv = webViewRef
                    onDispose {
                        latestOnPlayingChanged.value(false)
                        wv?.let(::destroyTrailerWebView)
                    }
                }

                val initialMuteParam = if (latestMuted.value) 1 else 0
                val initialMuteJs = if (latestMuted.value) "true" else "false"
                val html = remember(activeYtId) {
                    """
                    <!DOCTYPE html>
                    <html>
                    <head>
                      <meta name="viewport" content="width=device-width, initial-scale=1.0">
                      <style>
                        html, body {
                          margin: 0; padding: 0; width: 100%; height: 100%;
                          overflow: hidden; background: transparent;
                        }
                        #wrap {
                          position: fixed; inset: 0; width: 100%; height: 100%;
                          overflow: hidden; pointer-events: none;
                        }
                        #ytplayer {
                          width: 100%; height: 100%; border: 0;
                          transform: scale(1.24);
                          transform-origin: center center;
                          pointer-events: none;
                        }
                      </style>
                    </head>
                    <body>
                      <div id="wrap">
                        <iframe id="ytplayer"
                          src="https://www.youtube.com/embed/$activeYtId?autoplay=1&mute=$initialMuteParam&controls=0&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3&disablekb=1&fs=0&loop=1&playlist=$activeYtId&enablejsapi=1&origin=https%3A%2F%2Fio.freeflix.tv"
                          referrerpolicy="strict-origin-when-cross-origin"
                          allow="autoplay; encrypted-media"
                          frameborder="0"></iframe>
                      </div>
                      <script>
                        var velvetPlayer = null;
                        var velvetMuted = $initialMuteJs;
                        var velvetStartedPlaying = false;
                        window.setVelvetMuted = function(m) {
                          velvetMuted = !!m;
                          try {
                            if (velvetPlayer) {
                              if (velvetMuted) velvetPlayer.mute();
                              else velvetPlayer.unMute();
                            }
                          } catch (e) {}
                        };
                        window.velvetStop = function() {
                          try {
                            if (velvetPlayer) {
                              if (velvetPlayer.mute) velvetPlayer.mute();
                              if (velvetPlayer.stopVideo) velvetPlayer.stopVideo();
                            }
                          } catch (e) {}
                          try {
                            var wrap = document.getElementById('wrap');
                            if (wrap) wrap.innerHTML = '';
                          } catch (e) {}
                        };
                        function onYouTubeIframeAPIReady() {
                          velvetPlayer = new YT.Player('ytplayer', {
                            events: {
                              onReady: function(ev) {
                                try {
                                  if (velvetMuted) ev.target.mute(); else ev.target.unMute();
                                  ev.target.playVideo();
                                } catch (e) {}
                                setTimeout(function() {
                                  try {
                                    if (!velvetStartedPlaying && velvetPlayer && velvetPlayer.getPlayerState && velvetPlayer.getPlayerState() !== 1) {
                                      velvetMuted = true;
                                      velvetPlayer.mute();
                                      velvetPlayer.playVideo();
                                      VelvetTrailerBridge.onAutoMuted();
                                    }
                                  } catch (e) {}
                                }, 2400);
                              },
                              onStateChange: function(ev) {
                                if (ev.data === 1) {
                                  velvetStartedPlaying = true;
                                  setTimeout(function() {
                                    try { VelvetTrailerBridge.onPlaying(); } catch (e) {}
                                  }, 350);
                                } else if (ev.data === 0) {
                                  try {
                                    ev.target.seekTo(0);
                                    ev.target.playVideo();
                                  } catch (e) {}
                                }
                              },
                              onError: function(ev) {
                                try { VelvetTrailerBridge.onError(ev.data || -1); } catch (e) {}
                              }
                            }
                          });
                        }
                        var tag = document.createElement('script');
                        tag.src = 'https://www.youtube.com/iframe_api';
                        document.head.appendChild(tag);
                      </script>
                    </body>
                    </html>
                    """.trimIndent()
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            setOnTouchListener { _, _ -> true }
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            alpha = 0f

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true

                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()

                            val bridge = object {
                                @JavascriptInterface
                                fun onPlaying() {
                                    mainHandler.post {
                                        if (appInForeground) {
                                            isPlaying = true
                                            latestOnPlayingChanged.value(true)
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onAutoMuted() {
                                    mainHandler.post {
                                        latestOnAutoMuted.value()
                                    }
                                }

                                @JavascriptInterface
                                fun onError(@Suppress("UNUSED_PARAMETER") code: Int) {
                                    mainHandler.post {
                                        isPlaying = false
                                        latestOnPlayingChanged.value(false)
                                        if (currentIndex + 1 < validYoutubeIds.size) {
                                            currentIndex++
                                        }
                                    }
                                }
                            }
                            addJavascriptInterface(bridge, "VelvetTrailerBridge")
                            loadDataWithBaseURL("https://io.freeflix.tv/", html, "text/html", "UTF-8", null)
                            webViewRef = this
                        }
                    },
                    update = { view ->
                        view.alpha = videoAlpha
                    },
                    onRelease = { view ->
                        destroyTrailerWebView(view)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun destroyTrailerWebView(wv: WebView) {
    runCatching {
        wv.evaluateJavascript("window.velvetStop && window.velvetStop();", null)
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.onPause()
        wv.removeJavascriptInterface("VelvetTrailerBridge")
        wv.removeAllViews()
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.destroy()
    }
}

internal tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findLifecycleOwner()
    else -> null
}
