package com.freedomfighter.readersdharma.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

object Net {
    const val AGENT = "Readers-Dharma/1.4 (+https://gallaz.ch/apps)"

    fun online(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun open(url: String, range: Long = 0, hops: Int = 0): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", AGENT)
        c.setRequestProperty("Accept-Encoding", "gzip")
        if (range > 0) c.setRequestProperty("Range", "bytes=$range-")
        val code = c.responseCode
        if (code in 301..308 && hops < 5) {
            val next = c.getHeaderField("Location")
            if (!next.isNullOrBlank()) {
                val absolute = URL(URL(url), next).toString()
                c.disconnect()
                return open(absolute, range, hops + 1)
            }
        }
        return c
    }

    fun body(c: HttpURLConnection): InputStream =
        if (c.contentEncoding?.contains("gzip", true) == true) GZIPInputStream(c.inputStream) else c.inputStream

    fun unmetered(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
