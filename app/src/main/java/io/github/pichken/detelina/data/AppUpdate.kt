package io.github.pichken.detelina.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import io.github.pichken.detelina.core.findApks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class AppUpdate(val apk: File, val version: String)

/** The message is shown to the user. */
class BadUpdateException(message: String) : IOException(message)

/** Reads an APK, or a zip with one in it, and checks that it can replace the installed app. */
suspend fun readUpdate(context: Context, uri: Uri): AppUpdate = withContext(Dispatchers.IO) {
    // Without the previous update
    val directory = File(context.cacheDir, "update").apply {
        deleteRecursively()
        mkdirs()
    }
    val picked = File(directory, "picked.apk")
    try {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No file")
        input.use { from -> picked.outputStream().use { from.copyTo(it) } }
    } catch (e: SecurityException) {
        throw BadUpdateException("Fajl ne može da se pročita")
    }

    val manager = context.packageManager
    val current = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val found = findApks(picked, directory).mapNotNull { apk ->
        manager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)?.let { apk to it }
    }
    if (found.isEmpty()) throw BadUpdateException("U ovom fajlu nema APK-a")
    val (apk, info) = found.find { it.second.packageName == current.packageName }
        ?: throw BadUpdateException("Ovo nije Detelina, nego neka druga aplikacija")

    // Android refuses these too, but doesn't say why
    val key = signers(info)
    if (key.isNotEmpty() && key != signers(current)) throw BadUpdateException("APK je potpisan drugim ključem")
    if (PackageInfoCompat.getLongVersionCode(info) < PackageInfoCompat.getLongVersionCode(current)) {
        throw BadUpdateException("Ovo je starija verzija od instalirane")
    }
    AppUpdate(apk, info.versionName.orEmpty())
}

private fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners?.toSet().orEmpty()

fun installIntent(context: Context, update: AppUpdate): Intent =
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(context, "${context.packageName}.files", update.apk),
            "application/vnd.android.package-archive"
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
