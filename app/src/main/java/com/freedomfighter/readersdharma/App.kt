package com.freedomfighter.readersdharma

import android.app.Application
import com.freedomfighter.readersdharma.data.CatalogDb
import com.freedomfighter.readersdharma.data.Exports
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.UserStore
import com.freedomfighter.readersdharma.net.Shelf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var catalog: CatalogDb
        private set
    lateinit var store: UserStore
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        catalog = CatalogDb(this)
        store = UserStore(this)
        Exports.cleanUp(this)
        // Unpack the offline SQLite catalogue in the background; WebDAV delivery runs only if configured, online and allowed.
        scope.launch {
            runCatching { catalog.db() }
            Shelf.send(this@App)
        }
    }
}
