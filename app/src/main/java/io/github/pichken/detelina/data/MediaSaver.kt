package io.github.pichken.detelina.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import io.github.pichken.detelina.core.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Saves a file to the gallery of the phone, in the Detelina album. */
suspend fun saveMedia(context: Context, client: OkHttpClient, media: Media) = withContext(Dispatchers.IO) {
    val type = when (media.ext) {
        ".jpg", ".jpeg" -> "image/jpeg"
        ".png" -> "image/png"
        ".gif" -> "image/gif"
        ".webp" -> "image/webp"
        ".webm" -> "video/webm"
        ".mp4" -> "video/mp4"
        else -> throw IOException("Nepoznat tip fajla")
    }
    val collection = if (media.isVideo) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }
    val directory = if (media.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES

    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, media.name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_"))
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/Detelina")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values) ?: throw IOException("Telefon nije napravio fajl")
    try {
        client.newCall(Request.Builder().url(media.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Server je vratio grešku ${response.code}")
            val out = resolver.openOutputStream(uri) ?: throw IOException("Fajl ne može da se upiše")
            out.use { response.body.byteStream().copyTo(it) }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}
