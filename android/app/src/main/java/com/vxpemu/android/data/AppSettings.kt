package com.vxpemu.android.data

import android.content.Context

/** Persistent, English-language user preferences for the Android frontend. */
class AppSettings(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    var virtualKeypad: Boolean
        get() = preferences.getBoolean(KEY_VIRTUAL_KEYPAD, true)
        set(value) = preferences.edit().putBoolean(KEY_VIRTUAL_KEYPAD, value).apply()

    var persistence: Boolean
        get() = preferences.getBoolean(KEY_PERSISTENCE, true)
        set(value) = preferences.edit().putBoolean(KEY_PERSISTENCE, value).apply()

    var keepAwake: Boolean
        get() = preferences.getBoolean(KEY_KEEP_AWAKE, true)
        set(value) = preferences.edit().putBoolean(KEY_KEEP_AWAKE, value).apply()

    var screenProfile: String
        get() = preferences.getString(KEY_SCREEN_PROFILE, ScreenProfile.AUTO.id) ?: ScreenProfile.AUTO.id
        set(value) = preferences.edit().putString(KEY_SCREEN_PROFILE, value).apply()

    var folderUri: String?
        get() = preferences.getString(KEY_FOLDER_URI, null)
        set(value) {
            if (value == null) preferences.edit().remove(KEY_FOLDER_URI).apply()
            else preferences.edit().putString(KEY_FOLDER_URI, value).apply()
        }

    data class ScreenProfile(val id: String, val label: String, val width: Int?, val height: Int?) {
        val directory: String get() = if (width == null) "auto" else "${width}x${height}"

        companion object {
            val AUTO = ScreenProfile("auto", "Automatic (from file name)", null, null)
            val PROFILES = listOf(
                AUTO,
                ScreenProfile("240x320", "240 × 320 · classic", 240, 320),
                ScreenProfile("240x400", "240 × 400", 240, 400),
                ScreenProfile("320x480", "320 × 480", 320, 480),
                ScreenProfile("480x800", "480 × 800", 480, 800),
            )

            fun fromId(id: String): ScreenProfile = PROFILES.firstOrNull { it.id == id } ?: AUTO
        }
    }

    companion object {
        private const val PREFERENCES = "vxpemu_settings"
        private const val KEY_VIRTUAL_KEYPAD = "virtual_keypad"
        private const val KEY_PERSISTENCE = "guest_persistence"
        private const val KEY_KEEP_AWAKE = "keep_awake"
        private const val KEY_SCREEN_PROFILE = "screen_profile"
        private const val KEY_FOLDER_URI = "folder_uri"
    }
}
