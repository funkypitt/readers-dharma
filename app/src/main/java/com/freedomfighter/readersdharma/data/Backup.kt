package com.freedomfighter.readersdharma.data

import org.json.JSONObject

object Backup {
    fun export(settings: Map<String, Any>, store: UserStore): String {
        val root = JSONObject()
        root.put("format", "readers-dharma-backup")
        root.put("version", 1)
        root.put("settings", JSONObject().apply {
            settings.forEach { (k, v) -> put(k, v) }
        })
        root.put("user", store.toJson(includeLocalPaths = false))
        return root.toString(2)
    }

    data class Restored(val settings: Map<String, Any?>, val user: JSONObject)

    fun parse(text: String): Restored? = runCatching {
        val root = JSONObject(text)
        if (root.optString("format") != "readers-dharma-backup" && !root.has("user")) return null
        val sObj = root.optJSONObject("settings") ?: JSONObject()
        val sMap = HashMap<String, Any?>()
        sObj.keys().forEach { k -> sMap[k] = sObj.opt(k) }
        val userObj = root.optJSONObject("user") ?: root
        Restored(sMap, userObj)
    }.getOrNull()
}
