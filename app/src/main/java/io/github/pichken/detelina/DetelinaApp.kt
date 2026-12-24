package io.github.pichken.detelina

import android.app.Application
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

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
