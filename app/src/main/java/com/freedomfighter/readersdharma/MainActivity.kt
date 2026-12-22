package com.freedomfighter.readersdharma

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.freedomfighter.readers.speech.share.ModelFiles
import com.freedomfighter.readersdharma.data.Backup
import com.freedomfighter.readersdharma.data.DharmaLink
import com.freedomfighter.readersdharma.data.Epub
import com.freedomfighter.readersdharma.data.Exports
import com.freedomfighter.readersdharma.data.PlayState
import com.freedomfighter.readersdharma.data.Prefs
import com.freedomfighter.readersdharma.data.SharedSelection
import com.freedomfighter.readersdharma.data.ShelfAccount
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.TalkCollection
import com.freedomfighter.readersdharma.data.Transcripts
import com.freedomfighter.readersdharma.data.autoDeletable
import com.freedomfighter.readersdharma.data.parseDharmaLink
import com.freedomfighter.readersdharma.net.CatalogSyncService
import com.freedomfighter.readersdharma.net.DownloadService
import com.freedomfighter.readersdharma.net.Net
import com.freedomfighter.readersdharma.net.Shelf
import com.freedomfighter.readersdharma.transcribe.Transcriber
import com.freedomfighter.readersdharma.ui.CollectionDetailScreen
import com.freedomfighter.readersdharma.ui.HomeScreen
import com.freedomfighter.readersdharma.ui.LocalColors
import com.freedomfighter.readersdharma.ui.MenuItem
import com.freedomfighter.readersdharma.ui.Nav
import com.freedomfighter.readersdharma.ui.NotesListScreen
import com.freedomfighter.readersdharma.ui.Notice
import com.freedomfighter.readersdharma.ui.PagedReadScreen
import com.freedomfighter.readersdharma.ui.PlayerScreen
import com.freedomfighter.readersdharma.ui.PointsScreen
import com.freedomfighter.readersdharma.ui.ReadScreen
import com.freedomfighter.readersdharma.ui.ReaderTheme
import com.freedomfighter.readersdharma.ui.RetreatScreen
import com.freedomfighter.readersdharma.ui.Screen
import com.freedomfighter.readersdharma.ui.SearchScreen
import com.freedomfighter.readersdharma.ui.SettingsScreen
import com.freedomfighter.readersdharma.ui.TeacherScreen
import com.freedomfighter.readersdharma.ui.TextMenu
import com.freedomfighter.readersdharma.ui.TextScreen
import com.freedomfighter.readersdharma.ui.ThemeDetailScreen
import com.freedomfighter.readersdharma.ui.ThemesBrowseScreen
import com.freedomfighter.readersdharma.ui.VenueScreen
import com.freedomfighter.readersdharma.ui.openBrowserUrl
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PlayerUi {
    var mediaId by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var waiting by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
}

class MainActivity : ComponentActivity() {
    val nav = Nav()
    val ui = PlayerUi()
    val app get() = application as App
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Talk? = null

    var exported by mutableStateOf<Pair<String, String>?>(null)
    var sharingSelection by mutableStateOf<Triple<String, String, List<Talk>>?>(null)
    var incomingSelection by mutableStateOf<SharedSelection?>(null)
    var clipboardSelectionChoice by mutableStateOf<SharedSelection?>(null)
    var modelRefreshTick by mutableIntStateOf(0)
    var importingLocalModel by mutableStateOf(false)

    private data class PendingExport(
        val name: String,
        val mime: String,
        val produceBytes: (() -> ByteArray)? = null,
        val sourceFile: File? = null,
    )

    private var pendingExport: PendingExport? = null
    private var pendingBatchExport: Pair<String?, List<Pair<Talk, File?>>>? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val writeBackup = registerForActivityResult(ActivityResultContracts.CreateDocument(Exports.BACKUP_MIME)) { uri ->
        if (uri == null) return@registerForActivityResult
        saveAndOffer(uri, Exports.BACKUP_NAME, Exports.BACKUP_MIME) {
            Backup.export(app.prefs.exportMap(), app.store).toByteArray(Charsets.UTF_8)
        }
    }

    private val writeSelectionDoc = registerForActivityResult(ActivityResultContracts.CreateDocument(Exports.BACKUP_MIME)) { uri ->
        val p = pendingExport ?: return@registerForActivityResult
        pendingExport = null
        if (uri == null) return@registerForActivityResult
        p.produceBytes?.let { saveAndOffer(uri, p.name, p.mime, it) }
    }

    private val readBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrDefault("")
            }
            val sel = SharedSelection.parseAny(raw)
            if (sel != null) {
                prepareIncomingSelection(sel)
                return@launch
            }
            val restored = Backup.parse(raw)
            if (restored == null) {
                toast(getString(R.string.settings_unreadable))
                return@launch
            }
            app.prefs.importMap(restored.settings)
            withContext(Dispatchers.IO) { app.store.mergeFromBackup(restored.user) }
            toast(getString(R.string.settings_imported))
        }
    }

    private val readSelectionDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrDefault("")
            }
            val sel = SharedSelection.parseAny(raw)
            if (sel != null) {
                prepareIncomingSelection(sel)
                return@launch
            }
            val restored = Backup.parse(raw)
            if (restored != null) {
                app.prefs.importMap(restored.settings)
                withContext(Dispatchers.IO) { app.store.mergeFromBackup(restored.user) }
                toast(getString(R.string.settings_imported))
                return@launch
            }
            toast(getString(R.string.selection_unreadable))
        }
    }

    private val readShelf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrDefault("")
            }
            val found = ShelfAccount.read(text)
            when {
                found == null -> toast(getString(R.string.shelf_not_credentials))
                found.url.isBlank() -> toast(getString(R.string.shelf_nothing))
                else -> {
                    app.prefs.setShelf(found.url, found.username, found.password)
                    toast(getString(R.string.shelf_imported))
                    Shelf.send(app, manual = true)
                }
            }
        }
    }

    private val readLocalModel = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        importingLocalModel = true
        lifecycleScope.launch {
            val displayName = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
            }
            val slot = withContext(Dispatchers.IO) {
                ModelFiles.importLocalUri(this@MainActivity, uri, displayName)
            }
            importingLocalModel = false
            modelRefreshTick++
            if (slot != null) {
                toast(getString(R.string.local_model_imported, slot))
            } else {
                toast(getString(R.string.local_model_unrecognised))
            }
        }
    }

    private val writeEpubDoc = registerForActivityResult(ActivityResultContracts.CreateDocument(Exports.EPUB_MIME)) { uri ->
        val p = pendingExport ?: return@registerForActivityResult
        pendingExport = null
        if (uri == null) return@registerForActivityResult
        p.produceBytes?.let { saveAndOffer(uri, p.name, p.mime, it) }
    }

    private val writeTxtDoc = registerForActivityResult(ActivityResultContracts.CreateDocument(Exports.TXT_MIME)) { uri ->
        val p = pendingExport ?: return@registerForActivityResult
        pendingExport = null
        if (uri == null) return@registerForActivityResult
        p.produceBytes?.let { saveAndOffer(uri, p.name, p.mime, it) }
    }

    private val writeMp3Doc = registerForActivityResult(ActivityResultContracts.CreateDocument(Exports.MP3_MIME)) { uri ->
        val p = pendingExport ?: return@registerForActivityResult
        pendingExport = null
        if (uri == null) return@registerForActivityResult
        val src = p.sourceFile ?: return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { Exports.saveFileCopy(this@MainActivity, uri, p.name, src) }
            if (ok) exported = p.name to p.mime else toast(getString(R.string.write_failed))
        }
    }

    private val writeMp3Folder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        val batch = pendingBatchExport ?: return@registerForActivityResult
        pendingBatchExport = null
        if (treeUri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        lifecycleScope.launch {
            val (written, folderShown, wasCancelled) = withContext(Dispatchers.IO) {
                Exports.exportAudioBatchToTree(this@MainActivity, treeUri, batch.first, batch.second)
            }
            when {
                written > 0 -> toast(resources.getQuantityString(R.plurals.exported_mp3_folder_done, written, written, folderShown))
                !wasCancelled -> toast(getString(R.string.write_failed))
            }
        }
    }

    private fun saveAndOffer(uri: Uri, name: String, mime: String, bytes: () -> ByteArray) = lifecycleScope.launch {
        val ok = withContext(Dispatchers.IO) { Exports.saveBytes(this@MainActivity, uri, name, bytes()) }
        if (ok) exported = name to mime else toast(getString(R.string.write_failed))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleIntent(intent)
        val activity = this
        setContent {
            val settings by app.prefs.settings.collectAsState()
            ReaderTheme(settings) {
                Bars()
                LaunchedEffect(Unit) {
                    while (true) {
                        controller?.let { c ->
                            ui.mediaId = c.currentMediaItem?.mediaId?.toIntOrNull() ?: 0
                            ui.playing = c.isPlaying
                            ui.waiting = c.playWhenReady && c.playbackState == Player.STATE_BUFFERING
                            ui.positionMs = c.currentPosition
                            ui.durationMs = c.duration.takeIf { it > 0 } ?: 0L
                        }
                        if (NowPlaying.lastError.isNotBlank()) {
                            val err = NowPlaying.lastError
                            NowPlaying.lastError = ""
                            toast(err)
                        }
                        delay(250)
                    }
                }
                LaunchedEffect(Unit) {
                    delay(2500)
                    CatalogSyncService.syncSilentlyIfDue(app)
                }
                LaunchedEffect(CatalogSyncService.Live.summary, CatalogSyncService.Live.error) {
                    if (CatalogSyncService.Live.summary.isNotBlank()) {
                        toast(CatalogSyncService.Live.summary)
                        CatalogSyncService.Live.summary = ""
                    }
                    if (CatalogSyncService.Live.error.isNotBlank()) {
                        toast(CatalogSyncService.Live.error)
                        CatalogSyncService.Live.error = ""
                    }
                }

                // keyed: one talk opened over another must not inherit what the first one had on the page
                when (val screen = nav.current) {
                    Screen.Home -> HomeScreen(nav, app, activity)
                    Screen.Search -> SearchScreen(nav, app, activity)
                    Screen.ThemesBrowse -> ThemesBrowseScreen(nav, app, activity)
                    is Screen.ThemeDetail -> key(screen) { ThemeDetailScreen(nav, app, activity, screen.themeKey, screen.customQuery, screen.customTitle) }
                    is Screen.TeacherDetail -> key(screen.teacherId) { TeacherScreen(nav, app, activity, screen.teacherId) }
                    is Screen.RetreatDetail -> key(screen.retreatId) { RetreatScreen(nav, app, activity, screen.retreatId) }
                    is Screen.VenueDetail -> key(screen.venueId) { VenueScreen(nav, app, activity, screen.venueId) }
                    is Screen.CollectionDetail -> key(screen.collectionId) { CollectionDetailScreen(nav, app, activity, screen.collectionId) }
                    Screen.NotesList -> NotesListScreen(nav, app, activity)
                    is Screen.Player -> key(screen.talkId) { PlayerScreen(nav, app, activity, screen.talkId) }
                    is Screen.Text -> key(screen.talkId) { TextScreen(nav, app, activity, screen.talkId) }
                    is Screen.PagedRead -> key(screen.talkId) { PagedReadScreen(nav, app, activity, screen.talkId) }
                    is Screen.Read -> key(screen.talkId) { ReadScreen(nav, app, activity, screen.talkId) }
                    is Screen.Points -> key(screen.talkId) { PointsScreen(nav, app, activity, screen.talkId) }
                    Screen.Settings -> SettingsScreen(nav, app, activity)
                }

                Notice(notice) { notice = "" }

                exported?.let { (name, mime) ->
                    val shareTitle = stringResource(R.string.share_export)
                    TextMenu(
                        stringResource(R.string.export_saved, name),
                        listOf(MenuItem(shareTitle) { Exports.share(activity, name, mime, shareTitle) }),
                        onDismiss = { exported = null },
                    )
                }

                sharingSelection?.let { (kind, rawName, talks) ->
                    val cleanName = rawName.ifBlank {
                        stringResource(if (kind == SharedSelection.KIND_FAVOURITES) R.string.shared_favourites_default else R.string.imported_collection_default)
                    }
                    val fileName = SharedSelection.fileName(kind, cleanName)
                    TextMenu(
                        "$cleanName · ${pluralStringResource(R.plurals.talks_n, talks.size, talks.size)}",
                        listOf(
                            MenuItem(
                                stringResource(R.string.share_selection_message),
                                secondary = stringResource(R.string.share_selection_message_sub),
                            ) {
                                shareSelectionAsMessage(kind, cleanName, talks)
                            },
                            MenuItem(
                                stringResource(R.string.share_selection_file),
                                secondary = fileName,
                            ) {
                                exportSelectionAsFile(kind, cleanName, talks)
                            },
                        ),
                        onDismiss = { sharingSelection = null },
                    )
                }

                clipboardSelectionChoice?.let { clipSel ->
                    val label = clipSel.name.ifBlank {
                        stringResource(if (clipSel.isFavourites) R.string.shared_favourites_default else R.string.imported_collection_default)
                    }
                    TextMenu(
                        stringResource(R.string.import_selection),
                        listOf(
                            MenuItem(
                                stringResource(R.string.import_from_clipboard),
                                secondary = "$label · ${pluralStringResource(R.plurals.talks_n, clipSel.talkIds.size, clipSel.talkIds.size)}",
                            ) {
                                prepareIncomingSelection(clipSel)
                            },
                            MenuItem(
                                stringResource(R.string.import_from_file),
                                secondary = ".json",
                            ) {
                                runCatching { readSelectionDoc.launch(arrayOf("*/*")) }
                            },
                        ),
                        onDismiss = { clipboardSelectionChoice = null },
                    )
                }

                incomingSelection?.let { sel ->
                    val colName = sel.name.ifBlank {
                        stringResource(if (sel.isFavourites) R.string.shared_favourites_default else R.string.imported_collection_default)
                    }
                    val cnt = sel.talkIds.size
                    TextMenu(
                        "$colName · ${pluralStringResource(R.plurals.talks_n, cnt, cnt)}",
                        listOf(
                            MenuItem(
                                stringResource(R.string.import_as_collection, colName),
                                inverted = true,
                            ) {
                                val created = app.store.importCollection(colName, sel.talkIds)
                                toast(resources.getQuantityString(R.plurals.imported_collection_done, cnt, colName, cnt))
                                nav.home()
                                app.prefs.setView(Prefs.VIEW_COLLECTIONS)
                                nav.push(Screen.CollectionDetail(created.id))
                            },
                            MenuItem(
                                stringResource(R.string.import_into_favourites),
                            ) {
                                app.store.importFavourites(sel.talkIds)
                                toast(resources.getQuantityString(R.plurals.imported_favourites_done, cnt, cnt))
                                nav.home()
                                app.prefs.setView(Prefs.VIEW_FAVOURITES)
                            },
                        ),
                        onDismiss = { incomingSelection = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val f = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        controllerFuture = f
        f.addListener({
            controller = runCatching { f.get() }.getOrNull()
            pendingPlay?.let {
                pendingPlay = null
                play(it)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onStop()
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val txt = intent.getStringExtra(Intent.EXTRA_TEXT)
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                when {
                    !txt.isNullOrBlank() -> openSharedText(txt)
                    stream != null -> openSharedUri(stream)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                val dataStr = intent.dataString
                when {
                    uri != null && (uri.scheme == "content" || uri.scheme == "file") -> openSharedUri(uri)
                    !dataStr.isNullOrBlank() -> openSharedText(dataStr, fromViewIntent = true)
                }
            }
            ACTION_OPEN_PLAYER -> {
                nav.home()
                val target = ui.mediaId.takeIf { it > 0 } ?: app.store.lastPlayedId()
                if (target != null) nav.push(Screen.Player(target))
            }
            else -> return
        }
        intent.action = null
    }

    private fun openSharedUri(uri: Uri) {
        lifecycleScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty() }.getOrDefault("")
            }
            val sel = SharedSelection.parseAny(raw)
            if (sel != null) {
                prepareIncomingSelection(sel)
            } else {
                toast(getString(R.string.selection_unreadable))
            }
        }
    }

    fun openSharedText(raw: String, fromViewIntent: Boolean = false) {
        val sel = SharedSelection.parseAny(raw)
        if (sel != null) {
            prepareIncomingSelection(sel)
            return
        }
        when (val link = parseDharmaLink(raw)) {
            is DharmaLink.TalkLink -> nav.push(Screen.Player(link.id))
            is DharmaLink.TeacherLink -> nav.push(Screen.TeacherDetail(link.id))
            is DharmaLink.RetreatLink -> nav.push(Screen.RetreatDetail(link.id))
            null -> {
                val q = raw.trim()
                if (q.isEmpty()) return
                if (fromViewIntent || q.matches(Regex("https?://\\S+", RegexOption.IGNORE_CASE))) {
                    openExternalUrl(q)
                } else {
                    nav.searchQuery = q
                    nav.push(Screen.Search)
                }
            }
        }
    }

    fun offerShareCollection(col: TalkCollection, talks: List<Talk>) {
        if (talks.isEmpty()) return
        sharingSelection = Triple(SharedSelection.KIND_COLLECTION, col.name, talks)
    }

    fun offerShareFavourites(talks: List<Talk>) {
        if (talks.isEmpty()) return
        sharingSelection = Triple(SharedSelection.KIND_FAVOURITES, getString(R.string.shared_favourites_default), talks)
    }

    private fun shareSelectionAsMessage(kind: String, name: String, talks: List<Talk>) {
        val cntLine = resources.getQuantityString(R.plurals.talks_n, talks.size, talks.size)
        val header = "$name ($cntLine · Dharma Seed)"
        val body = SharedSelection.exportMessage(
            headerLine = header,
            importLinePrefix = getString(R.string.shared_selection_import_line),
            kind = kind,
            name = name,
            talks = talks,
        )
        Exports.shareText(this, name, body, name)
    }

    private fun exportSelectionAsFile(kind: String, name: String, talks: List<Talk>) {
        val fileName = SharedSelection.fileName(kind, name)
        pendingExport = PendingExport(
            name = fileName,
            mime = Exports.BACKUP_MIME,
            produceBytes = { SharedSelection.exportJson(kind, name, talks).toByteArray(Charsets.UTF_8) },
        )
        runCatching { writeSelectionDoc.launch(fileName) }
    }

    fun beginImportSelection() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = runCatching {
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        }.getOrDefault("")
        val clipSel = SharedSelection.parseAny(clipText)
        if (clipSel != null) {
            clipboardSelectionChoice = clipSel
        } else {
            runCatching { readSelectionDoc.launch(arrayOf("*/*")) }
        }
    }

    private fun prepareIncomingSelection(raw: SharedSelection) {
        lifecycleScope.launch {
            val validIds = withContext(Dispatchers.IO) {
                val found = app.catalog.talksByIds(raw.talkIds)
                raw.talkIds.filter { it in found }
            }
            if (validIds.isEmpty()) {
                toast(getString(R.string.selection_unreadable))
            } else {
                incomingSelection = raw.copy(talkIds = validIds)
            }
        }
    }

    // ---- Catalogue sync (always manual) ----

    fun syncCatalog() {
        if (app.prefs.settings.value.offlineOnly) {
            toast(getString(R.string.offline_only_mode))
            return
        }
        CatalogSyncService.start(this)
    }
    fun cancelSyncCatalog() = CatalogSyncService.cancel(this)

    // ---- Exports & backups ----

    fun exportBackup() = runCatching { writeBackup.launch(Exports.BACKUP_NAME) }
    fun importBackup() = runCatching { readBackup.launch(arrayOf("*/*")) }
    fun importShelf() = runCatching { readShelf.launch(arrayOf("*/*")) }
    fun importLocalModelFile() {
        if (!importingLocalModel) runCatching { readLocalModel.launch(arrayOf("*/*")) }
    }

    fun exportEpub(talk: Talk, translated: Boolean) {
        val st = app.store.stateOf(talk.id)
        val idStr = talk.id.toString()
        val (lang, lines) = if (translated && st.translation.isNotBlank()) {
            st.translation to (Transcripts.loadTranslation(this, idStr, st.translation) ?: return)
        } else {
            Transcripts.load(this, idStr) ?: return
        }
        val base = Epub.fileName(listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" - "))
        val fileName = "readers-dharma-$base${if (translated) "-$lang" else ""}.epub"
        val sourceLine = listOf(talk.teacherName, talk.venueName, talk.recDate).filter { it.isNotBlank() }.joinToString(" · ")
        val title = if (translated) "${talk.title} · $lang" else talk.title
        pendingExport = PendingExport(fileName, Exports.EPUB_MIME, produceBytes = {
            Epub.build(idStr, title, talk.teacherName.ifBlank { "Dharma Seed" }, lang, sourceLine, Transcripts.asText(lines))
        })
        runCatching { writeEpubDoc.launch(fileName) }
    }

    fun exportTxt(talk: Talk, translated: Boolean) {
        val st = app.store.stateOf(talk.id)
        val idStr = talk.id.toString()
        val lines = if (translated && st.translation.isNotBlank()) {
            Transcripts.loadTranslation(this, idStr, st.translation)
        } else {
            Transcripts.load(this, idStr)?.second
        } ?: return
        val body = Transcripts.asText(lines)
        val points = if (!translated && st.hasPoints) Transcripts.loadPoints(this, idStr) else null
        val full = Transcriber.renderTxt(this, talk, body, points)
        val base = Epub.fileName(listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" - "))
        val fileName = "readers-dharma-$base${if (translated) "-${st.translation}" else ""}.txt"
        pendingExport = PendingExport(fileName, Exports.TXT_MIME, produceBytes = { full.toByteArray(Charsets.UTF_8) })
        runCatching { writeTxtDoc.launch(fileName) }
    }

    fun exportAudioCopy(talk: Talk) {
        val st = app.store.stateOf(talk.id)
        if (!st.downloaded) return
        val src = File(st.localPath)
        if (!src.isFile) return
        val label = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
        val ext = src.extension.ifBlank { "mp3" }
        val fileName = Exports.cleanHumanFileName("readers-dharma-$label", 115) + ".$ext"
        pendingExport = PendingExport(fileName, Exports.MP3_MIME, sourceFile = src)
        runCatching { writeMp3Doc.launch(fileName) }
    }

    fun shareAudioFile(talk: Talk) {
        val st = app.store.stateOf(talk.id)
        if (!st.downloaded) return
        val src = File(st.localPath)
        if (!src.isFile) return
        val label = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
        val ext = src.extension.ifBlank { "mp3" }
        val displayName = Exports.cleanHumanFileName(label, 115) + ".$ext"
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                Exports.cleanUp(this@MainActivity)
                src.copyTo(File(File(cacheDir, "exports").apply { mkdirs() }, displayName), overwrite = true)
            }
            Exports.share(this@MainActivity, displayName, Exports.MP3_MIME, talk.title)
        }
    }

    fun exportTalksFolder(subfolderName: String?, talks: List<Talk>) {
        if (Exports.FolderExportLive.running) {
            Exports.FolderExportLive.cancel()
            return
        }
        if (talks.isEmpty()) return
        val s = app.prefs.settings.value
        val allItems = talks.map { t ->
            val st = app.store.stateOf(t.id)
            val localFile = if (st.downloaded) File(st.localPath).takeIf { it.isFile } else null
            t to localFile
        }
        val items = if (s.offlineOnly) allItems.filter { it.second != null } else allItems
        if (items.isEmpty()) {
            toast(getString(R.string.offline_only_mode))
            return
        }
        if (items.any { it.second == null } && s.wifiOnly && !Net.unmetered(this)) {
            toast(getString(R.string.wifi_only_waiting))
            return
        }
        pendingBatchExport = subfolderName to items
        runCatching { writeMp3Folder.launch(null) }
    }

    fun shareTranscript(talk: Talk, translated: Boolean) {
        val st = app.store.stateOf(talk.id)
        val idStr = talk.id.toString()
        val lines = if (translated && st.translation.isNotBlank()) {
            Transcripts.loadTranslation(this, idStr, st.translation)
        } else {
            Transcripts.load(this, idStr)?.second
        } ?: return
        val text = Transcripts.asText(lines)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "${talk.teacherName} — ${talk.title}")
            .putExtra(Intent.EXTRA_TEXT, text.take(400_000))
        runCatching { startActivity(Intent.createChooser(send, talk.title)) }
    }

    fun shareTalkLink(talk: Talk) {
        val line = listOf(talk.teacherName, talk.title).filter { it.isNotBlank() }.joinToString(" — ")
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, line)
            .putExtra(Intent.EXTRA_TEXT, "$line\n${talk.webUrl}")
        send.clipData = ClipData.newPlainText(talk.title, talk.webUrl)
        runCatching { startActivity(Intent.createChooser(send, talk.title)) }
    }

    fun openExternalUrl(url: String) = openBrowserUrl(this, url)

    // ---- Downloads & Transcription ----

    fun download(talk: Talk) {
        val s = app.prefs.settings.value
        if (s.offlineOnly) {
            toast(getString(R.string.offline_only_mode))
            return
        }
        if (s.wifiOnly && !Net.unmetered(this)) {
            toast(getString(R.string.wifi_only_waiting))
            return
        }
        DownloadService.start(this, talk.id, force = false)
    }

    fun downloadMany(talks: List<Talk>) {
        val s = app.prefs.settings.value
        if (s.offlineOnly) {
            toast(getString(R.string.offline_only_mode))
            return
        }
        if (s.wifiOnly && !Net.unmetered(this)) {
            toast(getString(R.string.wifi_only_waiting))
            return
        }
        talks.forEach { t ->
            if (!app.store.stateOf(t.id).downloaded) {
                DownloadService.start(this, t.id, force = false)
            }
        }
    }
    fun cancelDownload(talk: Talk) = DownloadService.cancel(this, talk.id)

    fun deleteFile(talk: Talk) {
        if (ui.mediaId == talk.id) stopPlayback()
        app.store.deleteAudioFile(talk.id)
    }

    var transcribing by mutableStateOf<Talk?>(null)
        private set

    fun askTranscribe(talk: Talk) {
        transcribing = talk
    }

    fun closeTranscribeSheet() {
        transcribing = null
    }

    fun transcribe(talk: Talk, language: String, model: String, withSummary: Boolean = false, sure: Boolean = false) =
        TranscribeService.transcribe(this, talk.id, language, model, withSummary, sure)

    fun makePoints(talk: Talk, language: String = "") =
        TranscribeService.points(this, talk.id, language)

    fun translate(talk: Talk, target: String) =
        TranscribeService.translate(this, talk.id, target)

    fun cancelTranscription() = TranscribeService.cancel(this)

    // ---- Marks & Playback ----

    fun star(talkId: Int, starred: Boolean) = app.store.updateTalk(talkId) { it.copy(starred = starred) }

    fun saveNote(talkId: Int, note: String) = app.store.updateTalk(talkId) {
        it.copy(note = note.trim(), noteUpdated = System.currentTimeMillis())
    }

    fun markPlayed(talk: Talk, played: Boolean) {
        if (played && ui.mediaId == talk.id) stopPlayback()
        app.store.updateTalk(talk.id) {
            it.copy(state = if (played) PlayState.PLAYED else PlayState.NEW, positionMs = 0L)
        }
        if (played && app.prefs.settings.value.deleteWhenPlayed) {
            val st = app.store.stateOf(talk.id)
            if (st.downloaded && autoDeletable(st, app.store.isInAnyCollection(talk.id))) {
                app.store.deleteAudioFile(talk.id)
            }
        }
    }

    fun openTalk(talk: Talk) {
        nav.push(Screen.Player(talk.id))
    }

    fun play(talk: Talk, startAtMs: Long? = null) {
        val st = app.store.stateOf(talk.id)
        if (!st.downloaded && app.prefs.settings.value.offlineOnly) {
            toast(getString(R.string.offline_only_mode))
            return
        }
        val c = controller ?: run {
            pendingPlay = talk
            return
        }
        if (c.currentMediaItem?.mediaId == talk.id.toString() && c.playbackState != Player.STATE_IDLE && startAtMs == null) {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
            return
        }
        val dur = st.durationMs.takeIf { it > 0 } ?: talk.durationMs
        val start = startAtMs ?: if (dur > 0 && st.positionMs > dur - 3_000) 0L else st.positionMs
        c.setMediaItem(PlaybackService.mediaItem(talk), start)
        c.setPlaybackSpeed(app.prefs.settings.value.speed)
        c.prepare()
        c.play()
    }

    fun seekOrPlay(talk: Talk, ms: Long) {
        if (ui.mediaId == talk.id) seekTo(ms) else play(talk, startAtMs = ms)
    }

    fun toggle() {
        val c = controller ?: return
        when {
            c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING) -> c.pause()
            c.mediaItemCount == 0 -> app.store.lastPlayedId()?.let { id ->
                lifecycleScope.launch {
                    val t = withContext(Dispatchers.IO) { app.catalog.talk(id) }
                    if (t != null) play(t)
                }
            }
            c.playbackState == Player.STATE_ENDED -> {
                c.seekTo(0)
                c.play()
            }
            c.playbackState == Player.STATE_IDLE -> {
                c.prepare()
                c.play()
            }
            else -> c.play()
        }
    }

    fun seekBy(ms: Long) {
        val c = controller ?: return
        val max = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + ms).coerceIn(0, max))
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    fun setSpeed(f: Float) {
        app.prefs.setSpeed(f)
        controller?.setPlaybackSpeed(f)
    }

    fun stopPlayback() {
        controller?.sendCustomCommand(SessionCommand(PlaybackService.ACTION_STOP, Bundle.EMPTY), Bundle.EMPTY)
    }

    var notice by mutableStateOf("")
        private set
    private var noticeJob: Job? = null

    fun toast(text: String) {
        notice = text
        noticeJob?.cancel()
        noticeJob = lifecycleScope.launch {
            delay(2500L + text.length * 45L)
            notice = ""
        }
    }

    @Composable
    private fun Bars() {
        val view = LocalView.current
        val colors = LocalColors.current
        LaunchedEffect(colors.isDark) {
            val c = WindowInsetsControllerCompat(window, view)
            c.isAppearanceLightStatusBars = !colors.isDark
            c.isAppearanceLightNavigationBars = !colors.isDark
        }
    }

    companion object {
        const val ACTION_OPEN_PLAYER = "com.freedomfighter.readersdharma.OPEN_PLAYER"
    }
}
