package io.github.pichken.detelina

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.pichken.detelina.data.Api
import io.github.pichken.detelina.data.Store
import io.github.pichken.detelina.data.scheduleWatcher
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class DetelinaApp : Application(), SingletonImageLoader.Factory {
    val store by lazy { Store(this) }
    val api by lazy { Api(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val foreground = MutableStateFlow(false)

    val videoCache by lazy {
        SimpleCache(
            File(cacheDir, "video"), LeastRecentlyUsedCacheEvictor(300L * 1024 * 1024), StandaloneDatabaseProvider(this)
        )
    }

    /** Mobile data, or a Wi-Fi that is marked as limited. */
    val metered get() = getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** If the files next to the open one may be loaded already. */
    val mayLoadAhead get() = !store.aheadOnWifi.flow.value || !metered

    private val crashFile by lazy { File(filesDir, "crash.txt") }

    /** The error of the last crash, null if there was none. It is only returned once. */
    fun takeCrash(): String? = try {
        if (crashFile.exists()) crashFile.readText().also { crashFile.delete() } else null
    } catch (e: java.io.IOException) {
        null
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                crashFile.writeText("Detelina ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}\n${error.stackTraceToString()}")
            } catch (e: java.io.IOException) {
                // The normal handling of the crash is more important
            }
            previous?.uncaughtException(thread, error)
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            store.watched.flow.map { list -> list.any { !it.dead } }.distinctUntilChanged()
                .collect { scheduleWatcher(this@DetelinaApp, store.watched.value) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { api.client }))
                add(AnimatedImageDecoder.Factory())
            }
            .crossfade(150)
            .build()
}
