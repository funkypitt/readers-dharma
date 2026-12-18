package com.freedomfighter.readersdharma.data

import org.json.JSONObject

data class ShelfAccount(val url: String, val username: String, val password: String) {
    companion object {
        fun read(text: String): ShelfAccount? {
            val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
            if (root.optString("format") != "readers-credentials") return null
            fun JSONObject.str(key: String) = if (has(key) && !isNull(key)) (opt(key) as? String).orEmpty() else ""
            for (name in listOf("readers-books", "magazine-reader")) {
                root.optJSONObject(name)?.let { s ->
                    if (s.str("url").isNotBlank()) return ShelfAccount(s.str("url"), s.str("username"), s.str("password"))
                }
            }
            for (name in listOf("readers-scanner", "readers-notes", "readers-recorder")) {
                root.optJSONObject(name)?.let { s ->
                    if (s.str("server").isNotBlank()) return ShelfAccount(s.str("server"), s.str("username"), s.str("password"))
                }
            }
            return ShelfAccount("", "", "")
        }
    }
}
