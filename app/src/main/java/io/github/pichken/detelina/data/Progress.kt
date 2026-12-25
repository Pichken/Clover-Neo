package io.github.pichken.detelina.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import java.util.concurrent.ConcurrentHashMap

/** How far files are loaded, from 0 to 1. Only for files that someone asked about with [of]. */
class Progress : Interceptor {
    private val files = ConcurrentHashMap<String, MutableStateFlow<Float>>()

    fun of(url: String): StateFlow<Float> = files.getOrPut(url) { MutableStateFlow(0f) }

    fun forget(url: String) {
        files.remove(url)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val progress = files[chain.request().url.toString()] ?: return response
        val body = response.body
        val total = body.contentLength()
        if (total <= 0) return response

        val counting = object : ForwardingSource(body.source()) {
            var done = 0L

            override fun read(sink: Buffer, byteCount: Long): Long {
                val count = super.read(sink, byteCount)
                if (count > 0) {
                    done += count
                    progress.value = (done.toFloat() / total).coerceAtMost(1f)
                }
                return count
            }
        }
        return response.newBuilder().body(counting.buffer().asResponseBody(body.contentType(), total)).build()
    }
}
