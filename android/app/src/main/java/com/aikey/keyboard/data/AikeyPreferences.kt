package com.aikey.keyboard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aikeyDataStore: DataStore<Preferences> by preferencesDataStore(name = "aikey_prefs")

enum class ThemeMode(val storageValue: String, val displayName: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: DARK
    }
}

enum class KeyboardHeight(val storageValue: String, val displayName: String, val keyHeightDp: Int) {
    COMPACT("compact", "Compact", 42),
    NORMAL("normal", "Normal", 48),
    TALL("tall", "Tall", 55);

    companion object {
        fun fromStorage(value: String?): KeyboardHeight =
            entries.firstOrNull { it.storageValue == value } ?: NORMAL
    }
}

data class AikeySettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autocorrect: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL,
    val backendUrl: String = ""
)

class AikeyPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val AUTOCORRECT = booleanPreferencesKey("autocorrect")
        val KEYBOARD_HEIGHT = stringPreferencesKey("keyboard_height")
        val BACKEND_URL = stringPreferencesKey("backend_url")
    }

    val settingsFlow: Flow<AikeySettings> = context.aikeyDataStore.data.map { prefs ->
        AikeySettings(
            themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            autocorrect = prefs[Keys.AUTOCORRECT] ?: true,
            keyboardHeight = KeyboardHeight.fromStorage(prefs[Keys.KEYBOARD_HEIGHT]),
            backendUrl = prefs[Keys.BACKEND_URL] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.aikeyDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageValue
        }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.aikeyDataStore.edit { prefs ->
            prefs[Keys.HAPTIC_FEEDBACK] = enabled
        }
    }

    suspend fun setAutocorrect(enabled: Boolean) {
        context.aikeyDataStore.edit { it[Keys.AUTOCORRECT] = enabled }
    }

    suspend fun setKeyboardHeight(height: KeyboardHeight) {
        context.aikeyDataStore.edit { prefs ->
            prefs[Keys.KEYBOARD_HEIGHT] = height.storageValue
        }
    }

    suspend fun setBackendUrl(url: String) {
        context.aikeyDataStore.edit { prefs ->
            prefs[Keys.BACKEND_URL] = url.trim().trimEnd('/')
        }
    }
}
