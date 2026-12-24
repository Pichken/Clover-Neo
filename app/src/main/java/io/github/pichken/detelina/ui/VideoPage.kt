package io.github.pichken.detelina.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import io.github.pichken.detelina.DetelinaApp
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Media
import io.github.pichken.detelina.data.USER_AGENT

/** The software decoders of Android first. Slower, but they play files that the chip refuses. */
@OptIn(UnstableApi::class)
private val softwareFirst = MediaCodecSelector { mimeType, secure, tunneling ->
    MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling).sortedByDescending { it.softwareOnly }
}

@OptIn(UnstableApi::class)
private fun createPlayer(context: Context, app: DetelinaApp, media: Media, software: Boolean): ExoPlayer {
    val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    if (software) renderers.setMediaCodecSelector(softwareFirst)
    val source = CacheDataSource.Factory()
        .setCache(app.videoCache)
        .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    return ExoPlayer.Builder(context, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(source))
        .build()
        .apply {
            setMediaItem(MediaItem.fromUri(media.url))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
}

/**
 * Only the visible page has a player. Phones have few video decoders, and videos fail with "not
 * supported" if the pages next to it use them all.
 */
@Composable
fun VideoPage(app: DetelinaApp, media: Media, active: Boolean, muted: Boolean, onBars: (Boolean) -> Unit) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (active) {
            ActiveVideo(app, media, muted, onBars)
        } else if (!media.spoiler) {
            AsyncImage(media.thumbUrl, media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ActiveVideo(app: DetelinaApp, media: Media, muted: Boolean, onBars: (Boolean) -> Unit) {
    val context = LocalContext.current
    val foreground by app.foreground.collectAsState()
    val currentOnBars by rememberUpdatedState(onBars)
    var software by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<PlaybackException?>(null) }

    val player = remember(media.url, software, attempt) { createPlayer(context, app, media, software) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(exception: PlaybackException) {
                val network = exception.errorCode in 2000..2999
                // A decoder that gives up is tried again in software, without bothering the user
                if (!network && !software) software = true else error = exception
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, foreground) { player.playWhenReady = foreground }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    KeepScreenOn()

    AndroidView(
        factory = { viewContext ->
            (LayoutInflater.from(viewContext).inflate(R.layout.player, null) as PlayerView).apply {
                setShowNextButton(false)
                setShowPreviousButton(false)
                controllerShowTimeoutMs = 2500
                setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener { visibility -> currentOnBars(visibility == View.VISIBLE) }
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { it.player = player },
        onRelease = { it.player = null },
    )

    error?.let {
        val network = it.errorCode in 2000..2999
        Failed(
            if (network) "Video nije učitan, proveri internet" else "Telefon ne može da pusti ovaj video",
            extra = { OpenElsewhere(media.url) },
        ) {
            error = null
            software = false
            attempt++
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
