package com.ironlog.app.data

import android.content.Context

/** Where the Sensei bridge lives: the laptop's Tailscale address and the shared token. */
class CoachSettings(context: Context) {

    private val prefs = context.getSharedPreferences("coach", Context.MODE_PRIVATE)

    var url: String
        get() = prefs.getString(KEY_URL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_URL, value.trim()).apply()

    var token: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_TOKEN, value.trim()).apply()

    val isConfigured: Boolean get() = url.isNotBlank() && token.isNotBlank()

    private companion object {
        const val KEY_URL = "url"
        const val KEY_TOKEN = "token"
    }
}
