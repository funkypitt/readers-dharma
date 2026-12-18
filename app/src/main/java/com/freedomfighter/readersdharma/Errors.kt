package com.freedomfighter.readersdharma

import android.content.Context
import androidx.annotation.StringRes
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class Shown(message: String) : IllegalStateException(message)
class HttpStatus(val code: Int) : java.io.IOException("HTTP $code")
class CutShort : IllegalStateException("download cut short")
class CannotCreate(val name: String) : IllegalStateException("cannot create $name")

object Errors {
    fun describe(ctx: Context, e: Throwable, @StringRes lead: Int): String =
        known(ctx, e) ?: ctx.getString(lead, e.message?.trim().orEmpty().ifBlank { e.javaClass.simpleName })

    fun known(ctx: Context, e: Throwable): String? {
        val m = e.message.orEmpty()
        return when {
            e is Shown -> m
            e is HttpStatus -> ctx.getString(R.string.error_server_http, e.code)
            e is CutShort -> ctx.getString(R.string.error_download_cut)
            e is CannotCreate -> ctx.getString(R.string.error_cannot_create, e.name)
            e is UnknownHostException || e is ConnectException || e is SocketTimeoutException -> ctx.getString(R.string.offline)
            DOWNLOAD_HTTP.find(m) != null -> ctx.getString(R.string.error_download_http, DOWNLOAD_HTTP.find(m)!!.groupValues[1].toInt())
            m == "download cut short" -> ctx.getString(R.string.error_download_cut)
            NO_SPACE.find(m) != null -> ctx.getString(R.string.error_no_space, NO_SPACE.find(m)!!.groupValues[1].toLong())
            m == "no audio track" -> ctx.getString(R.string.error_no_audio)
            else -> null
        }
    }

    private val DOWNLOAD_HTTP = Regex("^download: HTTP (\\d+)")
    private val NO_SPACE = Regex("^not enough space: (\\d+) MB needed")
}
