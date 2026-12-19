package com.freedomfighter.readersdharma.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import java.io.File

/**
 * Every single-file export is named after the app (`readers-dharma-…`), written where the user chooses,
 * and immediately offered to Android's share sheet (kDrive, Telegram, e-mail…).
 *
 * Batch MP3 folder export writes clean, human-readable numbered filenames (`01 - Teacher — Title.mp3`)
 * into a local SAF folder so Retreat Player and Retreat Timer import an entire retreat or collection
 * in order with full titles.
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

    fun shareDirectFile(context: Context, source: File, displayName: String, mime: String, chooserTitle: String) {
        if (!source.isFile) return
        cleanUp(context)
        val dst = File(dir(context).apply { mkdirs() }, displayName)
        if (runCatching { source.copyTo(dst, overwrite = true) }.isFailure) return
        share(context, displayName, mime, chooserTitle)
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

    fun cleanHumanFileName(raw: String, maxLen: Int = 110): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .take(maxLen)
            .ifBlank { "causerie" }

    /**
     * Copies [items] (`Talk` + downloaded local `File`) into the chosen SAF [treeUri].
     * Creates a dedicated subfolder named [subfolderName] inside [treeUri] unless the picked
     * folder already has that name, and numbers tracks (`01 - Teacher — Title.mp3`) when > 1.
     */
    fun exportAudioBatchToTree(
        context: Context,
        treeUri: Uri,
        subfolderName: String?,
        items: List<Pair<Talk, File>>,
    ): Pair<Int, String> {
        if (items.isEmpty()) return 0 to ""
        val cr = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val pickedName = queryDocDisplayName(context, rootDocUri)
        val cleanSub = subfolderName?.let { cleanHumanFileName(it, 70) }.orEmpty()

        var targetDocUri = rootDocUri
        var shownFolder = pickedName.ifBlank { cleanSub }
        if (cleanSub.isNotBlank() && !pickedName.equals(cleanSub, ignoreCase = true)) {
            val existingOrCreated = findChildDir(context, treeUri, treeDocId, cleanSub)
                ?: runCatching {
                    DocumentsContract.createDocument(cr, rootDocUri, DocumentsContract.Document.MIME_TYPE_DIR, cleanSub)
                }.getOrNull()
            if (existingOrCreated != null) {
                targetDocUri = existingOrCreated
                shownFolder = if (pickedName.isNotBlank()) "$pickedName/$cleanSub" else cleanSub
            }
        }

        val padWidth = if (items.size >= 100) 3 else 2
        var written = 0
        items.forEachIndexed { idx, (talk, src) ->
            if (!src.isFile) return@forEachIndexed
            val prefix = if (items.size > 1) "${(idx + 1).toString().padStart(padWidth, '0')} - " else ""
            val label = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
            val ext = src.extension.lowercase().takeIf { it in setOf("mp3", "m4a", "ogg", "opus", "wav") } ?: "mp3"
            val fileName = cleanHumanFileName(prefix + label, 115) + ".$ext"
            val mime = if (ext == "m4a") "audio/mp4" else MP3_MIME

            val ok = runCatching {
                val docUri = DocumentsContract.createDocument(cr, targetDocUri, mime, fileName) ?: return@runCatching false
                src.inputStream().use { input ->
                    cr.openOutputStream(docUri, "wt")!!.use { out -> input.copyTo(out) }
                }
                true
            }.getOrDefault(false)
            if (ok) written++
        }
        return written to shownFolder
    }

    private fun queryDocDisplayName(context: Context, docUri: Uri): String = runCatching {
        context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")

    private fun findChildDir(context: Context, treeUri: Uri, parentDocId: String, name: String): Uri? = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val dn = c.getString(1) ?: continue
                val mime = c.getString(2) ?: continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR && dn.equals(name, ignoreCase = true)) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
            null
        }
    }.getOrNull()
}
