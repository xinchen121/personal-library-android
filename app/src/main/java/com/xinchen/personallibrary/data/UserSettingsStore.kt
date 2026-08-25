package com.xinchen.personallibrary.data

import android.content.Context

object DisplayNamePolicy {
    const val DEFAULT = "新晨"
    const val MAX_LENGTH = 20

    fun normalize(value: String?): String = value.orEmpty()
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .take(MAX_LENGTH)
        .ifBlank { DEFAULT }
}

class UserSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("user_settings", Context.MODE_PRIVATE)

    fun getDisplayName(): String = DisplayNamePolicy.normalize(preferences.getString("display_name", DisplayNamePolicy.DEFAULT))

    fun saveDisplayName(value: String): String = DisplayNamePolicy.normalize(value).also { normalized ->
        preferences.edit().putString("display_name", normalized).apply()
    }
}
