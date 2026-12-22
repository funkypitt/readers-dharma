package com.freedomfighter.readersdharma.data

import android.content.Context
import android.content.SharedPreferences
import com.freedomfighter.readersdharma.widget.LastWidgets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

enum class ThemeMode {
    DOUCEUR_SYSTEM, DOUCEUR_LIGHT, DOUCEUR_DARK,
    BODHI_LIGHT, BODHI_NIGHT,
    DARK, LIGHT,
}

enum class LookMode { AUTO, POLISHED, MINIMAL }
enum class FontChoice { SERIF, SANS, MONO }
enum class TextSize { SMALL, MEDIUM, LARGE }
enum class Align { LEFT, CENTER }

data class Settings(
    val theme: ThemeMode = ThemeMode.DOUCEUR_SYSTEM,
    val look: LookMode = LookMode.AUTO,
    val font: FontChoice = FontChoice.SANS,
    val textSize: TextSize = TextSize.MEDIUM,
    val align: Align = Align.LEFT,
    val haptics: Boolean = true,
    val speed: Float = 1f,
    val readerSp: Int = 0,
    val bookSerif: Boolean = true,
    val summaryOnTranscribe: Boolean = false,
    val wifiOnly: Boolean = false,
    val deleteWhenPlayed: Boolean = false,
    val hideShort: Boolean = false,
    val showTeacherPhotos: Boolean = true,
    val offlineOnly: Boolean = false,
    val uninterrupted: Boolean = false,
    val autoUpdateCatalog: Boolean = true,
    val langFilter: Int = 0,
    val typeFilter: String = "",
    val view: String = Prefs.VIEW_DISCOVER,
    val defaultView: String = Prefs.VIEW_DISCOVER,
    val shelfUrl: String = "",
    val shelfUsername: String = "",
    val shelfPassword: String = "",
    val shelfError: String = "",
)

// SharedPreferences holds its listeners weakly. Prefs is the listener itself, so it lives as long as the app does:
// a listener kept only in a private field is dropped by R8, then collected, and settings stop taking effect.
class Prefs(context: Context) : SharedPreferences.OnSharedPreferenceChangeListener {
    private val appContext: Context = context.applicationContext
    private val sp: SharedPreferences = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings

    init {
        sp.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        _settings.value = read()
        if (key == null || key == "theme") {
            runCatching { LastWidgets.refresh(appContext) }
        }
    }

    private fun read(): Settings {
        val defView = known(sp.getString("default_view", VIEW_DISCOVER))
        return Settings(
            theme = enumOr(sp.getString("theme", null), ThemeMode.DOUCEUR_SYSTEM),
            look = enumOr(sp.getString("look", null), LookMode.AUTO),
            font = enumOr(sp.getString("font", null), FontChoice.SANS),
            textSize = enumOr(sp.getString("text_size", null), TextSize.MEDIUM),
            align = enumOr(sp.getString("align", null), Align.LEFT),
            haptics = sp.getBoolean("haptics", true),
            speed = sp.getFloat("speed", 1f),
            readerSp = sp.getInt("reader_sp", 0),
            bookSerif = sp.getBoolean("book_serif", true),
            summaryOnTranscribe = sp.getBoolean("summary_on_transcribe", false),
            wifiOnly = sp.getBoolean("wifi_only", false),
            deleteWhenPlayed = sp.getBoolean("delete_when_played", false),
            hideShort = sp.getBoolean("hide_short", false),
            showTeacherPhotos = sp.getBoolean("show_teacher_photos", true),
            offlineOnly = sp.getBoolean("offline_only", false),
            uninterrupted = sp.getBoolean("uninterrupted", false),
            autoUpdateCatalog = sp.getBoolean("auto_update_catalog", true),
            langFilter = sp.getInt("lang_filter", 0),
            typeFilter = sp.getString("type_filter", "") ?: "",
            defaultView = defView,
            view = known(sp.getString("view", defView)),
            shelfUrl = sp.getString("shelf_url", "") ?: "",
            shelfUsername = sp.getString("shelf_username", "") ?: "",
            shelfPassword = Secret.decrypt(sp.getString("shelf_password", "") ?: ""),
            shelfError = sp.getString("shelf_error", "") ?: "",
        )
    }

    private fun known(name: String?): String = if (name in VIEWS) name!! else VIEW_DISCOVER

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

    fun setTheme(m: ThemeMode) = sp.edit().putString("theme", m.name).apply()
    fun nextTheme() = setTheme(Palettes.next(_settings.value.theme))
    fun setLook(l: LookMode) = sp.edit().putString("look", l.name).apply()
    fun setFont(f: FontChoice) = sp.edit().putString("font", f.name).apply()
    fun setTextSize(t: TextSize) = sp.edit().putString("text_size", t.name).apply()
    fun setAlign(a: Align) = sp.edit().putString("align", a.name).apply()
    fun setHaptics(v: Boolean) = sp.edit().putBoolean("haptics", v).apply()
    fun setSpeed(v: Float) = sp.edit().putFloat("speed", v).apply()
    fun setReaderSp(v: Int) = sp.edit().putInt("reader_sp", v).apply()
    fun setBookSerif(v: Boolean) = sp.edit().putBoolean("book_serif", v).apply()
    fun setSummaryOnTranscribe(v: Boolean) = sp.edit().putBoolean("summary_on_transcribe", v).apply()
    fun setWifiOnly(v: Boolean) = sp.edit().putBoolean("wifi_only", v).apply()
    fun setDeleteWhenPlayed(v: Boolean) = sp.edit().putBoolean("delete_when_played", v).apply()
    fun setHideShort(v: Boolean) = sp.edit().putBoolean("hide_short", v).apply()
    fun setShowTeacherPhotos(v: Boolean) = sp.edit().putBoolean("show_teacher_photos", v).apply()
    fun setOfflineOnly(v: Boolean) = sp.edit().putBoolean("offline_only", v).apply()
    fun setUninterrupted(v: Boolean) = sp.edit().putBoolean("uninterrupted", v).apply()
    fun setAutoUpdateCatalog(v: Boolean) = sp.edit().putBoolean("auto_update_catalog", v).apply()
    fun setLangFilter(v: Int) = sp.edit().putInt("lang_filter", v).apply()
    fun setTypeFilter(v: String) = sp.edit().putString("type_filter", v).apply()
    fun setView(v: String) = sp.edit().putString("view", known(v)).apply()
    fun setDefaultView(v: String) = sp.edit().putString("default_view", known(v)).putString("view", known(v)).apply()

    fun setShelf(url: String, username: String, password: String) = sp.edit()
        .putString("shelf_url", url.trim())
        .putString("shelf_username", username.trim())
        .putString("shelf_password", if (password.isEmpty()) "" else runCatching { Secret.encrypt(password) }.getOrDefault(""))
        .putString("shelf_error", "")
        .apply()

    fun setShelfError(reason: String) {
        if (reason != _settings.value.shelfError) sp.edit().putString("shelf_error", reason).apply()
    }

    fun exportMap(): Map<String, Any> = _settings.value.let { s ->
        mapOf(
            "theme" to s.theme.name,
            "look" to s.look.name,
            "font" to s.font.name,
            "text_size" to s.textSize.name,
            "align" to s.align.name,
            "haptics" to s.haptics,
            "speed" to s.speed,
            "reader_sp" to s.readerSp,
            "book_serif" to s.bookSerif,
            "summary_on_transcribe" to s.summaryOnTranscribe,
            "wifi_only" to s.wifiOnly,
            "auto_update_catalog" to s.autoUpdateCatalog,
            "delete_when_played" to s.deleteWhenPlayed,
            "hide_short" to s.hideShort,
            "show_teacher_photos" to s.showTeacherPhotos,
            "offline_only" to s.offlineOnly,
            "uninterrupted" to s.uninterrupted,
            "lang_filter" to s.langFilter,
            "type_filter" to s.typeFilter,
            "default_view" to s.defaultView,
        )
    }

    fun importMap(m: Map<String, Any?>) {
        val e = sp.edit()
        (m["theme"] as? String)?.let { e.putString("theme", it) }
        (m["look"] as? String)?.let { e.putString("look", it) }
        (m["font"] as? String)?.let { e.putString("font", it) }
        (m["text_size"] as? String)?.let { e.putString("text_size", it) }
        (m["align"] as? String)?.let { e.putString("align", it) }
        (m["haptics"] as? Boolean)?.let { e.putBoolean("haptics", it) }
        (m["speed"] as? Number)?.let { e.putFloat("speed", it.toFloat()) }
        (m["reader_sp"] as? Number)?.let { e.putInt("reader_sp", it.toInt()) }
        (m["book_serif"] as? Boolean)?.let { e.putBoolean("book_serif", it) }
        (m["summary_on_transcribe"] as? Boolean)?.let { e.putBoolean("summary_on_transcribe", it) }
        (m["wifi_only"] as? Boolean)?.let { e.putBoolean("wifi_only", it) }
        (m["auto_update_catalog"] as? Boolean)?.let { e.putBoolean("auto_update_catalog", it) }
        (m["delete_when_played"] as? Boolean)?.let { e.putBoolean("delete_when_played", it) }
        (m["hide_short"] as? Boolean)?.let { e.putBoolean("hide_short", it) }
        (m["show_teacher_photos"] as? Boolean)?.let { e.putBoolean("show_teacher_photos", it) }
        (m["offline_only"] as? Boolean)?.let { e.putBoolean("offline_only", it) }
        (m["uninterrupted"] as? Boolean)?.let { e.putBoolean("uninterrupted", it) }
        (m["lang_filter"] as? Number)?.let { e.putInt("lang_filter", it.toInt()) }
        (m["type_filter"] as? String)?.let { e.putString("type_filter", it) }
        (m["default_view"] as? String)?.let { e.putString("default_view", known(it)) }
        e.apply()
    }

    companion object {
        const val VIEW_DISCOVER = "discover"
        const val VIEW_LATEST = "latest"
        const val VIEW_TEACHERS = "teachers"
        const val VIEW_RETREATS = "retreats"
        const val VIEW_FAVOURITES = "favourites"
        const val VIEW_COLLECTIONS = "collections"
        const val VIEW_DOWNLOADED = "downloaded"

        val VIEWS = listOf(
            VIEW_DISCOVER,
            VIEW_LATEST,
            VIEW_TEACHERS,
            VIEW_RETREATS,
            VIEW_FAVOURITES,
            VIEW_COLLECTIONS,
            VIEW_DOWNLOADED,
        )

        val SPEEDS = listOf(0.8f, 1f, 1.15f, 1.25f, 1.5f, 1.75f, 2f)

        fun deviceLanguage(): String = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "en"
    }
}
