package com.rollinkxx.allhands.data.secure

import android.content.SharedPreferences
import androidx.core.content.edit

/** Minimal string key-value store so the storage logic can be tested off-device. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun clear()
}

class SharedPreferencesKeyValueStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(key: String, value: String) {
        preferences.edit { putString(key, value) }
    }

    override fun remove(key: String) {
        preferences.edit { remove(key) }
    }

    override fun clear() {
        preferences.edit { clear() }
    }
}
