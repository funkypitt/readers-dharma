package com.freedomfighter.readersdharma.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Lazy on-demand loader and permanent offline disk cache for Dharma Seed teacher portraits.
 *
 * Never runs at app launch: portraits are fetched only as individual teachers scroll into view
 * or are opened, center-cropped to 240x240, and cached under `files/teacher_photos/<id>.jpg`
 * (~10 KB each) so they remain available offline thereafter.
 */
object TeacherPhotos {
    private val memory = LruCache<Int, ImageBitmap>(200)
    private val failed = HashSet<Int>()
    private val gate = Semaphore(4)

    fun peek(teacherId: Int): ImageBitmap? =
        if (teacherId <= 0) null else synchronized(memory) { memory.get(teacherId) }

    private fun dir(context: Context): File =
        File(context.filesDir, "teacher_photos").apply { if (!exists()) mkdirs() }

    private fun diskFile(context: Context, teacherId: Int): File =
        File(dir(context), "$teacherId.jpg")

    suspend fun load(context: Context, teacherId: Int, photoField: String): ImageBitmap? {
        if (teacherId <= 0 || photoField.isBlank()) return null
        peek(teacherId)?.let { return it }

        return withContext(Dispatchers.IO) {
            peek(teacherId)?.let { return@withContext it }
            val cached = diskFile(context, teacherId)
            if (cached.isFile && cached.length() > 128L) {
                val bmp = runCatching { BitmapFactory.decodeFile(cached.absolutePath) }.getOrNull()
                if (bmp != null) {
                    val img = bmp.asImageBitmap()
                    synchronized(memory) { memory.put(teacherId, img) }
                    return@withContext img
                }
            }

            val app = context.applicationContext as? com.freedomfighter.readersdharma.App
            if (app?.prefs?.settings?.value?.offlineOnly == true) return@withContext null

            synchronized(failed) {
                if (teacherId in failed) return@withContext null
            }

            gate.withPermit {
                peek(teacherId)?.let { return@withPermit it }
                val url = "https://www.dharmaseed.org/api/1/teachers/$teacherId/$photoField/?maxW=240&maxH=240"
                val bytes = runCatching {
                    val conn = Net.open(url)
                    try {
                        if (conn.responseCode !in 200..299) null
                        else Net.body(conn).use { it.readBytes() }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()

                val raw = if (bytes != null && bytes.size > 128) {
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                } else null

                if (raw == null) {
                    synchronized(failed) { failed.add(teacherId) }
                    return@withPermit null
                }

                val square = centerSquare(raw, maxPx = 240)
                if (square !== raw) raw.recycle()

                runCatching {
                    val tmp = File(cached.parentFile, "$teacherId.jpg.tmp")
                    FileOutputStream(tmp).use { out ->
                        square.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    tmp.renameTo(cached)
                }

                val img = square.asImageBitmap()
                synchronized(memory) { memory.put(teacherId, img) }
                img
            }
        }
    }

    private fun centerSquare(src: Bitmap, maxPx: Int): Bitmap {
        val side = min(src.width, src.height)
        if (side <= 0) return src
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val cropped = if (x == 0 && y == 0 && src.width == src.height) src else Bitmap.createBitmap(src, x, y, side, side)
        return if (side > maxPx) {
            val scaled = Bitmap.createScaledBitmap(cropped, maxPx, maxPx, true)
            if (cropped !== src && scaled !== cropped) cropped.recycle()
            scaled
        } else cropped
    }
}
