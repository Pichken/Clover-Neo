package io.github.pichken.detelina.data

import android.content.Context
import io.github.pichken.detelina.core.Board
import io.github.pichken.detelina.core.FourChan
import io.github.pichken.detelina.core.Post
import io.github.pichken.detelina.core.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** What to show the user for a failed request. */
fun IOException.readable(): String = when (this) {
    is UnknownHostException, is ConnectException -> "Nema interneta"
    is SocketTimeoutException -> "Server ne odgovara"
    else -> message ?: "Nešto nije u redu sa vezom"
}

class NotFoundException : IOException("Ne postoji više")

const val USER_AGENT = "Detelina/0.1 (Android)"

class Api(context: Context) {
    val site: Site = FourChan

    val progress = Progress()

    /** Also used for images. The cache does the If-Modified-Since requests that the API asks for. */
    val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 30L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .addInterceptor(progress)
        .build()

    /** Shares the open connections with [client]. Videos have a cache of their own. */
    val videoClient: OkHttpClient by lazy { client.newBuilder().cache(null).build() }

    private val lock = Mutex()
    private var lastRequest = 0L

    suspend fun boards(): List<Board> = get(site.boardsUrl(), fresh = false) { site.parseBoards(it) }

    suspend fun catalog(board: String): List<Post> =
        get(site.catalogUrl(board), fresh = true) { site.parseCatalog(board, it) }

    /** @throws NotFoundException if the thread is deleted */
    suspend fun thread(board: String, no: Long): List<Post> =
        get(site.threadUrl(board, no), fresh = true) { site.parseThread(board, it) }

    private suspend fun <T> get(url: String, fresh: Boolean, parse: (String) -> T): T {
        // The API allows one request per second
        lock.withLock {
            val wait = lastRequest + 1000 - System.currentTimeMillis()
            if (wait in 1..1000) delay(wait)
            lastRequest = System.currentTimeMillis()
        }
        return withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url)
            if (fresh) request.cacheControl(CacheControl.Builder().noCache().build())
            client.newCall(request.build()).execute().use { response ->
                if (response.code == 404) throw NotFoundException()
                if (!response.isSuccessful) throw IOException("Server je vratio grešku ${response.code}")
                val text = response.body.string()
                try {
                    parse(text)
                } catch (e: org.json.JSONException) {
                    throw IOException("Server je poslao nešto neočekivano", e)
                }
            }
        }
    }
}
