package com.freedomfighter.readersdharma.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Every export is named after the app (`readers-dharma-…`), written where the user chooses,
 * and immediately offered to Android's share sheet (kDrive, Telegram, e-mail…).
 */
object Exports {
    const val BACKUP_NAME = "readers-dharma-backup.json"
    const val BACKUP_MIME = "application/json"
    const val EPUB_MIME = "application/epub+zip"
    const val TXT_MIME = "text/plain"
    const val MP3_MIME = "audio/mpeg"

    private fun dir(context: Context) = File(context.cacheDir, "exports")

    fun cleanUp(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    fun save(context: Context, uri: Uri, name: String, text: String): Boolean =
        saveBytes(context, uri, name, text.toByteArray(Charsets.UTF_8))

    fun saveBytes(context: Context, uri: Uri, name: String, bytes: ByteArray): Boolean {
        cleanUp(context)
        val written = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        }.isSuccess
        if (written) File(dir(context).apply { mkdirs() }, name).writeBytes(bytes)
        return written
    }

    fun saveFileCopy(context: Context, uri: Uri, name: String, source: File): Boolean {
        cleanUp(context)
        if (!source.isFile) return false
        val written = runCatching {
            source.inputStream().use { input ->
                context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> input.copyTo(out) }
            }
        }.isSuccess
        if (written) {
            runCatching { source.copyTo(File(dir(context).apply { mkdirs() }, name), overwrite = true) }
        }
        return written
    }

    fun share(context: Context, name: String, mime: String, chooserTitle: String) {
        val file = File(dir(context), name)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, context.packageName + ".exports", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        runCatching {
            context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
}
