package com.freedomfighter.readersdharma

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.freedomfighter.readersdharma.data.PlayState
import com.freedomfighter.readersdharma.data.Talk
import com.freedomfighter.readersdharma.data.autoDeletable
import com.freedomfighter.readersdharma.widget.LastWidgets
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

object NowPlaying {
    @Volatile var id: Int = 0
    @Volatile var playing: Boolean = false
    @Volatile var positionMs: Long = 0L
    @Volatile var durationMs: Long = 0L
    @Volatile var at: Long = 0L
    @Volatile var lastError: String = ""
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeAfterCall: Boolean = false
    private val handler = Handler(Looper.getMainLooper())
    private val app get() = application as App

    private val saver = object : Runnable {
        override fun run() {
            savePosition()
            if (session?.player?.isPlaying == true) handler.postDelayed(this, 5_000)
        }
    }

    private fun claimAudioFocus() {
        if (focusRequest != null) return
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change ->
                val p = session?.player ?: return@setOnAudioFocusChangeListener
                val strictRetreat = app.prefs.settings.value.uninterrupted
                when (change) {
                    // Never pause or duck a talk / guided meditation for notification chimes!
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Unit
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        val inCall = am.mode == AudioManager.MODE_IN_CALL ||
                            am.mode == AudioManager.MODE_IN_COMMUNICATION ||
                            am.mode == AudioManager.MODE_RINGTONE
                        if (!strictRetreat || inCall) {
                            if (p.isPlaying) {
                                resumeAfterCall = true
                                p.pause()
                            }
                        }
                    }
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        if (!strictRetreat) {
                            resumeAfterCall = false
                            if (p.isPlaying) p.pause()
                            abandonAudioFocus()
                        }
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        if (resumeAfterCall) {
                            resumeAfterCall = false
                            p.play()
                        }
                    }
                }
            }
            .build()
        focusRequest = req
        am.requestAudioFocus(req)
    }

    private fun abandonAudioFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.abandonAudioFocusRequest(req) }
    }

    override fun onCreate() {
        super.onCreate()
        // Custom AudioFocus (handleAudioFocus = false) avoids ExoPlayer's default behaviour of
        // pausing CONTENT_TYPE_SPEECH on every notification chime, while C.WAKE_MODE_NETWORK holds
        // both CPU and Wi-Fi wake locks through screen-off and deep sleep.
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                false,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(5_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        player.setPlaybackSpeed(app.prefs.settings.value.speed)

        val back = SessionCommand(ACTION_BACK5, Bundle.EMPTY)
        val fwd = SessionCommand(ACTION_FWD10, Bundle.EMPTY)
        val stop = SessionCommand(ACTION_STOP, Bundle.EMPTY)
        val layout = ImmutableList.of(
            CommandButton.Builder().setDisplayName(getString(R.string.back5)).setIconResId(R.drawable.ic_replay_5).setSessionCommand(back).build(),
            CommandButton.Builder().setDisplayName(getString(R.string.fwd10)).setIconResId(R.drawable.ic_forward_10).setSessionCommand(fwd).build(),
            CommandButton.Builder().setDisplayName(getString(R.string.stop)).setIconResId(R.drawable.ic_stop).setSessionCommand(stop).build(),
        )

        session = MediaLibrarySession.Builder(this, player, SessionCallback(listOf(back, fwd, stop)))
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_PLAYER),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
            .setCustomLayout(layout)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().also { it.setSmallIcon(R.drawable.ic_note) }
        )

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                handler.removeCallbacks(saver)
                if (isPlaying) {
                    NowPlaying.lastError = ""
                    resumeAfterCall = false
                    claimAudioFocus()
                    handler.post(saver)
                } else {
                    savePosition()
                }
                changed()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val talkId = mediaItem?.mediaId?.toIntOrNull()
                if (talkId != null && talkId > 0) {
                    app.store.updateTalk(talkId) {
                        it.copy(
                            lastPlayed = System.currentTimeMillis(),
                            state = if (it.state == PlayState.NEW) PlayState.STARTED else it.state,
                        )
                    }
                }
                changed()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val p = session?.player
                val talkId = p?.currentMediaItem?.mediaId?.toIntOrNull()
                if (p != null && talkId != null && talkId > 0) {
                    if (playbackState == Player.STATE_READY && p.duration > 0) {
                        app.store.updateTalk(talkId) {
                            if (it.durationMs == p.duration) it else it.copy(durationMs = p.duration)
                        }
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        finished(talkId)
                    }
                }
                changed()
            }

            override fun onPlayerError(error: PlaybackException) {
                NowPlaying.lastError = getString(R.string.cant_open)
            }
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            savePosition()
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(saver)
        savePosition()
        abandonAudioFocus()
        session?.run { player.release(); release() }
        session = null
        NowPlaying.id = 0
        NowPlaying.playing = false
        LastWidgets.refresh(this)
        super.onDestroy()
    }

    private fun savePosition() {
        val p = session?.player ?: return
        val talkId = p.currentMediaItem?.mediaId?.toIntOrNull() ?: return
        if (talkId <= 0 || p.playbackState == Player.STATE_ENDED) return
        val pos = p.currentPosition
        val dur = p.duration
        app.store.updateTalk(talkId) {
            it.copy(
                positionMs = pos,
                durationMs = if (dur > 0) dur else it.durationMs,
                state = if (it.state == PlayState.NEW && pos > 0) PlayState.STARTED else it.state,
            )
        }
    }

    private fun finished(talkId: Int) {
        app.store.updateTalk(talkId) { it.copy(positionMs = 0, state = PlayState.PLAYED) }
        if (!app.prefs.settings.value.deleteWhenPlayed) return
        val st = app.store.stateOf(talkId)
        if (st.downloaded && autoDeletable(st, app.store.isInAnyCollection(talkId))) {
            app.store.deleteAudioFile(talkId)
        }
    }

    private fun changed() {
        val p = session?.player
        NowPlaying.id = p?.currentMediaItem?.mediaId?.toIntOrNull() ?: 0
        NowPlaying.playing = p?.isPlaying == true
        NowPlaying.positionMs = p?.currentPosition ?: 0L
        NowPlaying.durationMs = p?.duration?.takeIf { it > 0 } ?: 0L
        NowPlaying.at = System.currentTimeMillis()
        LastWidgets.refresh(this)
    }

    private fun stopPlayback() {
        savePosition()
        resumeAfterCall = false
        abandonAudioFocus()
        session?.player?.let { it.stop(); it.clearMediaItems() }
        changed()
        stopSelf()
    }

    private fun resolve(m: MediaItem): MediaItem {
        val id = m.mediaId.toIntOrNull() ?: return m
        val talk = runCatching { app.catalog.talk(id) }.getOrNull() ?: return m
        val st = app.store.stateOf(id)
        val uri = when {
            st.downloaded -> "file://${st.localPath}"
            app.prefs.settings.value.offlineOnly -> ""
            else -> talk.mediaUrl
        }
        return m.buildUpon()
            .setUri(Uri.parse(uri))
            .setMediaMetadata(metadata(talk))
            .build()
    }

    private fun metadata(t: Talk): MediaMetadata = MediaMetadata.Builder()
        .setTitle(t.title)
        .setArtist(t.teacherName.ifBlank { "Dharma Seed" })
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
        .build()

    private fun rootItem(id: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setIsBrowsable(true).setIsPlayable(false).build())
        .build()

    private inner class SessionCallback(private val commands: List<SessionCommand>) : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .apply { commands.forEach { add(it) } }
                .build()
            val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .remove(Player.COMMAND_SEEK_TO_NEXT)
                .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val id = if (params?.isRecent == true) ROOT_RECENT else ROOT_BROWSE
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem(id), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val lastId = app.store.lastPlayedId()
            val lastTalk = lastId?.let { runCatching { app.catalog.talk(it) }.getOrNull() }
            val items = if (lastTalk != null && (parentId == ROOT_RECENT || parentId == ROOT_BROWSE)) {
                ImmutableList.of(resolve(mediaItem(lastTalk)))
            } else {
                ImmutableList.of()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(items, params))
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_BACK5 -> session.player.seekBack()
                ACTION_FWD10 -> session.player.seekForward()
                ACTION_STOP -> stopPlayback()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            @Suppress("DEPRECATION")
            val key = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            if (key.action != KeyEvent.ACTION_DOWN) return false
            if (key.keyCode != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && key.keyCode != KeyEvent.KEYCODE_MEDIA_PLAY) return false
            val p = session.player
            when {
                p.mediaItemCount == 0 -> {
                    val lastId = app.store.lastPlayedId() ?: return false
                    val talk = runCatching { app.catalog.talk(lastId) }.getOrNull() ?: return false
                    val st = app.store.stateOf(lastId)
                    if (!st.downloaded && app.prefs.settings.value.offlineOnly) return false
                    val dur = st.durationMs.takeIf { it > 0 } ?: talk.durationMs
                    val start = if (dur > 0 && st.positionMs > dur - 3_000) 0L else st.positionMs
                    p.setMediaItem(resolve(mediaItem(talk)), start)
                    p.prepare()
                    p.play()
                }
                p.playbackState == Player.STATE_ENDED -> { p.seekTo(0); p.play() }
                p.playbackState == Player.STATE_IDLE -> { p.prepare(); p.play() }
                else -> return false
            }
            return true
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { resolve(it) }.toMutableList())

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val lastId = app.store.lastPlayedId()
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("nothing played yet"))
            val talk = runCatching { app.catalog.talk(lastId) }.getOrNull()
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("talk missing"))
            val st = app.store.stateOf(lastId)
            if (!st.downloaded && app.prefs.settings.value.offlineOnly) {
                return Futures.immediateFailedFuture(UnsupportedOperationException("offline only"))
            }
            val dur = st.durationMs.takeIf { it > 0 } ?: talk.durationMs
            val start = if (dur > 0 && st.positionMs > dur - 3_000) 0L else st.positionMs
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(listOf(resolve(mediaItem(talk))), 0, start))
        }
    }

    companion object {
        const val ACTION_STOP = "com.freedomfighter.readersdharma.STOP"
        const val ACTION_BACK5 = "com.freedomfighter.readersdharma.BACK5"
        const val ACTION_FWD10 = "com.freedomfighter.readersdharma.FWD10"
        private const val ROOT_BROWSE = "browse"
        private const val ROOT_RECENT = "recent"

        fun mediaItem(t: Talk): MediaItem = MediaItem.Builder()
            .setMediaId(t.id.toString())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.teacherName).build())
            .build()
    }
}
