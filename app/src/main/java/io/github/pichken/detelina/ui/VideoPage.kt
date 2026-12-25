package io.github.pichken.detelina.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import io.github.pichken.detelina.DetelinaApp
import io.github.pichken.detelina.R
import io.github.pichken.detelina.core.Media
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** The software decoders of Android first. Slower, but they play files that the chip refuses. */
@OptIn(UnstableApi::class)
private val softwareFirst = MediaCodecSelector { mimeType, secure, tunneling ->
    MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling).sortedByDescending { it.softwareOnly }
}

@OptIn(UnstableApi::class)
private fun videoSource(app: DetelinaApp) = CacheDataSource.Factory()
    .setCache(app.videoCache)
    .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(app.api.videoClient))
    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

/** Loads the first megabyte into the cache. Stops when it is cancelled, errors don't matter. */
@OptIn(UnstableApi::class)
suspend fun preloadVideo(app: DetelinaApp, media: Media, bytes: Long = 1024L * 1024) = withContext(Dispatchers.IO) {
    val part = DataSpec.Builder().setUri(media.url).setLength(bytes).build()
    val writer = CacheWriter(videoSource(app).createDataSource(), part, null, null)
    try {
        runInterruptible { writer.cache() }
    } catch (e: IOException) {
        // The player will tell if there is a real problem
    }
}

@OptIn(UnstableApi::class)
private fun createPlayer(context: Context, app: DetelinaApp, media: Media, software: Boolean): ExoPlayer {
    val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    if (software) renderers.setMediaCodecSelector(softwareFirst)
    return ExoPlayer.Builder(context, renderers)
        .setMediaSourceFactory(DefaultMediaSourceFactory(videoSource(app)))
        // Starts with a tenth of a second loaded, normally it waits for much more
        .setSeekBackIncrementMs(STEP_MS).setSeekForwardIncrementMs(STEP_MS)
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 30_000, 100, 1000).build())
        .build()
        .apply {
            setMediaItem(MediaItem.fromUri(media.url))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
}

/**
 * With [ready] the page has a player that is prepared, with [playing] it also plays. That is at most
 * for the page on the screen and the next one: phones have few video decoders, and videos fail with
 * "not supported" if all pages use one.
 */
@Composable
fun VideoPage(
    app: DetelinaApp, media: Media, ready: Boolean, playing: Boolean, muted: Boolean, bottom: Dp,
    onBars: (Boolean) -> Unit,
) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (ready) {
            ActiveVideo(app, media, playing, muted, bottom, onBars)
        } else if (!media.spoiler) {
            AsyncImage(media.thumbUrl, media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ActiveVideo(
    app: DetelinaApp, media: Media, playing: Boolean, muted: Boolean, bottom: Dp, onBars: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val foreground by app.foreground.collectAsState()
    val currentOnBars by rememberUpdatedState { visible: Boolean -> if (playing) onBars(visible) }
    var software by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<PlaybackException?>(null) }

    val player = remember(media.url, software, attempt) { createPlayer(context, app, media, software) }
    var started by remember(player) { mutableStateOf(false) }
    // The first frame is reported a bit before it is on the screen, so the picture stays below it for a moment
    var covered by remember(player) { mutableStateOf(false) }
    LaunchedEffect(player, started) {
        if (started) {
            delay(150)
            covered = true
        }
    }
    var buffering by remember(player) { mutableStateOf(true) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                started = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
            }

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
    LaunchedEffect(player, foreground, playing) { player.playWhenReady = foreground && playing }
    val shownAt = remember(player, playing) { SystemClock.elapsedRealtime() }
    LaunchedEffect(shownAt, started && !buffering) {
        if (playing && started && !buffering) Log.i("Detelina", "Video plays after ${SystemClock.elapsedRealtime() - shownAt} ms")
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    if (playing) KeepScreenOn()

    // What a gesture did, shown for a moment
    var hint by remember { mutableStateOf<String?>(null) }
    var hints by remember { mutableIntStateOf(0) }
    LaunchedEffect(hints) {
        if (hint != FAST) {
            delay(700)
            hint = null
        }
    }
    val gestures = remember {
        VideoGestures {
            hint = it
            hints++
        }
    }
    val bottomPx = with(LocalDensity.current) { bottom.roundToPx() }

    // Until the first frame, so that there is no black flash
    if (!covered && !media.spoiler) {
        AsyncImage(media.thumbUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }

    AndroidView(
        factory = { viewContext ->
            (LayoutInflater.from(viewContext).inflate(R.layout.player, null) as VideoView).apply {
                if (media.width > 0 && media.height > 0) expectedRatio = media.width.toFloat() / media.height
                gestures.attach(this)
                // See-through instead of black while there is no frame yet
                (videoSurfaceView as? TextureView)?.isOpaque = false
                // The pictures of the other files are below the controls
                findViewById<View>(androidx.media3.ui.R.id.exo_controller)?.setPadding(0, 0, 0, bottomPx)
                // Only a tap shows the controls, not the start of a video
                controllerAutoShow = false
                setShowNextButton(false)
                setShowPreviousButton(false)
                controllerShowTimeoutMs = 2500
                setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener { visibility -> currentOnBars(visibility == View.VISIBLE) }
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = {
            it.player = player
            if (!playing) it.hideController()
        },
        onRelease = { it.player = null },
    )

    if (playing && (buffering || !started) && error == null) {
        Box(Modifier.fillMaxSize().padding(bottom = bottom), Alignment.BottomCenter) { LoadingLine(null, Modifier) }
    }

    hint?.let {
        Text(
            it, Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x99000000)).padding(horizontal = 18.dp, vertical = 10.dp),
            color = Color.White, style = MaterialTheme.typography.titleMedium
        )
    }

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

private const val FAST = "2×"
private const val STEP_MS = 5000L

/** Double tap on the left or right to jump, hold to play twice as fast. A tap shows the controls. */
@OptIn(UnstableApi::class)
private class VideoGestures(private val onHint: (String?) -> Unit) {
    private var fast = false

    @SuppressLint("ClickableViewAccessibility")
    fun attach(view: PlayerView) {
        val detector = GestureDetector(view.context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            // At once, without waiting for a possible second tap
            override fun onSingleTapUp(e: MotionEvent) = view.performClick()

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val player = view.player ?: return false
                // Undoes what the first tap did to the controls
                view.performClick()
                val back = e.x < view.width / 2f
                val end = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                player.seekTo((player.currentPosition + if (back) -STEP_MS else STEP_MS).coerceIn(0, end))
                onHint(if (back) "−5 s" else "+5 s")
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                val player = view.player ?: return
                fast = true
                player.setPlaybackSpeed(2f)
                onHint(FAST)
            }
        })
        view.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            if (fast && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
                fast = false
                view.player?.setPlaybackSpeed(1f)
                onHint(null)
            }
            true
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
