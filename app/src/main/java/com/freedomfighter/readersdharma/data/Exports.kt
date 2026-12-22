package com.freedomfighter.readersdharma.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.freedomfighter.readersdharma.CutShort
import com.freedomfighter.readersdharma.HttpStatus
import com.freedomfighter.readersdharma.net.Net
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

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

    fun shareText(context: Context, subject: String, text: String, chooserTitle: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType(TXT_MIME)
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, text)
        runCatching {
            context.startActivity(Intent.createChooser(send, chooserTitle))
        }
    }

    fun cleanHumanFileName(raw: String, maxLen: Int = 110): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .take(maxLen)
            .ifBlank { "causerie" }

    object FolderExportLive {
        var running by mutableStateOf(false)
        var current by mutableIntStateOf(0)
        var total by mutableIntStateOf(0)
        var percent by mutableIntStateOf(0)
        var currentTitle by mutableStateOf("")
        private val cancelFlag = AtomicBoolean(false)

        fun start(count: Int) {
            cancelFlag.set(false)
            total = count
            current = 0
            percent = 0
            currentTitle = ""
            running = true
        }

        fun cancel() {
            cancelFlag.set(true)
        }

        fun isCancelled(): Boolean = cancelFlag.get()

        fun finish() {
            running = false
            current = 0
            total = 0
            percent = 0
            currentTitle = ""
        }
    }

    /**
     * Exports [items] (`Talk` + optional already-downloaded offline `File?`) into the chosen SAF [treeUri]:
     * - Talks already downloaded offline (`src != null`) are copied locally while preserving their
     *   offline file untouched inside the app's `Hors ligne` storage.
     * - Talks not yet downloaded (`src == null`) are streamed over HTTP directly into the target
     *   SAF folder without writing anything into the app's internal `files/audio` folder.
     */
    fun exportAudioBatchToTree(
        context: Context,
        treeUri: Uri,
        subfolderName: String?,
        items: List<Pair<Talk, File?>>,
    ): Triple<Int, String, Boolean> {
        if (items.isEmpty()) return Triple(0, "", false)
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
        val targetDocId = runCatching { DocumentsContract.getDocumentId(targetDocUri) }.getOrNull()
        val existingFiles = if (targetDocId != null) listChildFiles(context, treeUri, targetDocId) else emptyMap()

        val padWidth = if (items.size >= 100) 3 else 2
        var written = 0
        FolderExportLive.start(items.size)
        try {
            for ((idx, pair) in items.withIndex()) {
                if (FolderExportLive.isCancelled()) break
                val (talk, src) = pair
                FolderExportLive.current = idx + 1
                FolderExportLive.percent = 0
                FolderExportLive.currentTitle = talk.title

                val prefix = if (items.size > 1) "${(idx + 1).toString().padStart(padWidth, '0')} - " else ""
                val label = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
                val extFromLocal = src?.extension?.lowercase()?.takeIf { it in setOf("mp3", "m4a", "ogg", "opus", "wav") }
                val extFromUrl = talk.mediaUrl.substringBefore('?').substringAfterLast('.').lowercase()
                    .takeIf { it in setOf("mp3", "m4a", "ogg", "opus", "wav") }
                val ext = extFromLocal ?: extFromUrl ?: "mp3"
                val fileName = cleanHumanFileName(prefix + label, 115) + ".$ext"
                val mime = if (ext == "m4a") "audio/mp4" else MP3_MIME

                val prev = existingFiles[fileName.lowercase()]
                if (prev != null && prev.second > 16_384L) {
                    written++
                    continue
                } else if (prev != null) {
                    runCatching { DocumentsContract.deleteDocument(cr, prev.first) }
                }

                var createdDoc: Uri? = null
                val ok = runCatching {
                    val docUri = DocumentsContract.createDocument(cr, targetDocUri, mime, fileName)
                        ?: return@runCatching false
                    createdDoc = docUri
                    if (src != null && src.isFile) {
                        val total = src.length()
                        var done = 0L
                        val buf = ByteArray(256 * 1024)
                        src.inputStream().use { input ->
                            cr.openOutputStream(docUri, "wt")!!.use { out ->
                                while (true) {
                                    if (FolderExportLive.isCancelled()) throw CutShort()
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    done += n
                                    if (total > 0) {
                                        FolderExportLive.percent = (done * 100 / total).toInt().coerceIn(0, 100)
                                    }
                                }
                            }
                        }
                    } else {
                        val app = context.applicationContext as? com.freedomfighter.readersdharma.App
                        val st = app?.prefs?.settings?.value
                        if (st?.offlineOnly == true || (st?.wifiOnly == true && !Net.unmetered(context))) {
                            return@runCatching false
                        }
                        if (talk.mediaUrl.isBlank()) return@runCatching false
                        val conn = Net.open(talk.mediaUrl)
                        try {
                            if (conn.responseCode >= 400) throw HttpStatus(conn.responseCode)
                            val total = conn.contentLengthLong
                            var done = 0L
                            val buf = ByteArray(256 * 1024)
                            var lastPct = -1
                            Net.body(conn).use { input ->
                                cr.openOutputStream(docUri, "wt")!!.use { out ->
                                    while (true) {
                                        if (FolderExportLive.isCancelled()) throw CutShort()
                                        val n = input.read(buf)
                                        if (n < 0) break
                                        out.write(buf, 0, n)
                                        done += n
                                        val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                                        if (pct != lastPct) {
                                            lastPct = pct
                                            FolderExportLive.percent = pct
                                        }
                                    }
                                }
                            }
                            if (total > 0 && done < total) throw CutShort()
                        } finally {
                            runCatching { conn.disconnect() }
                        }
                    }
                    true
                }.getOrDefault(false)

                if (ok) {
                    written++
                } else {
                    createdDoc?.let { partial -> runCatching { DocumentsContract.deleteDocument(cr, partial) } }
                }
            }
            return Triple(written, shownFolder, FolderExportLive.isCancelled())
        } finally {
            FolderExportLive.finish()
        }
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

    private fun listChildFiles(context: Context, treeUri: Uri, parentDocId: String): Map<String, Pair<Uri, Long>> = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val out = HashMap<String, Pair<Uri, Long>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val dn = c.getString(1) ?: continue
                val mime = c.getString(2).orEmpty()
                val size = c.getLong(3)
                if (mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                    out[dn.lowercase()] = DocumentsContract.buildDocumentUriUsingTree(treeUri, id) to size
                }
            }
        }
        out
    }.getOrDefault(emptyMap())
}
