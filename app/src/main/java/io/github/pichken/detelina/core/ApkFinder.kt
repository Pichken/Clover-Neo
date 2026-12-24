package io.github.pichken.detelina.core

import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * The APKs in a picked file: either an APK itself, or a zip with APKs like the ones from GitHub
 * Actions. Those are extracted to [directory]. Empty if there are none.
 */
@Throws(IOException::class)
fun findApks(picked: File, directory: File): List<File> = try {
    ZipFile(picked).use { zip ->
        if (zip.getEntry("AndroidManifest.xml") != null) {
            listOf(picked)
        } else {
            zip.entries().toList().filter { !it.isDirectory && it.name.endsWith(".apk", true) }.mapIndexed { index, entry ->
                // Not the name from the zip, that could point outside of the directory
                File(directory, "extracted-$index.apk").also { file ->
                    zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }
} catch (e: ZipException) {
    emptyList()
}
