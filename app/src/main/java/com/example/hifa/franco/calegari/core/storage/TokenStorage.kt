package com.example.hifa.franco.calegari.core.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.dataStore by preferencesDataStore(name = "hifa_prefs")

class TokenStorage(private val context: Context) {

    private object Keys {
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val THEME = stringPreferencesKey("theme_pref")
        val CURRENCY = stringPreferencesKey("currency_pref")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled_pref")
        val LAST_NOTIFIED_ID = intPreferencesKey("last_notified_id")
        val DEBUG_MODE = booleanPreferencesKey("debug_mode_pref")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var initialized: Boolean = false

    val tokenFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        val token = prefs[Keys.AUTH_TOKEN]
        cachedToken = token
        initialized = true
        token
    }

    val themeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME] ?: "system"
    }

    val currencyFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.CURRENCY] ?: "ARS"
    }

    val debugModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEBUG_MODE] ?: false
    }

    fun getTokenSync(): String? {
        if (!initialized) {
            cachedToken = runBlocking {
                context.dataStore.data.first()[Keys.AUTH_TOKEN]
            }
            initialized = true
        }
        return cachedToken
    }

    suspend fun saveToken(token: String) {
        cachedToken = token
        initialized = true
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTH_TOKEN] = token
        }
    }

    suspend fun clearToken() {
        cachedToken = null
        initialized = true
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.AUTH_TOKEN)
            prefs.remove(Keys.LAST_NOTIFIED_ID)
        }
    }

    suspend fun saveUserPreferences(
        theme: String,
        currency: String,
        notificationsEnabled: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME] = theme
            prefs[Keys.CURRENCY] = currency
            if (notificationsEnabled != null) {
                prefs[Keys.NOTIFICATIONS_ENABLED] = notificationsEnabled
            }
        }
    }

    suspend fun isNotificationsEnabled(): Boolean {
        return context.dataStore.data.first()[Keys.NOTIFICATIONS_ENABLED] ?: true
    }

    suspend fun getLastNotifiedId(): Int {
        return context.dataStore.data.first()[Keys.LAST_NOTIFIED_ID] ?: 0
    }

    suspend fun saveLastNotifiedId(id: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_NOTIFIED_ID] = id
        }
    }

    suspend fun setDebugMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DEBUG_MODE] = enabled
        }
    }

    suspend fun getSkippedUpdateTag(): String {
        return context.dataStore.data.first()[Keys.SKIPPED_UPDATE_TAG].orEmpty()
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        context.dataStore.edit { prefs ->
            if (tag.isBlank()) prefs.remove(Keys.SKIPPED_UPDATE_TAG)
            else prefs[Keys.SKIPPED_UPDATE_TAG] = tag
        }
    }

    suspend fun getLastNotifiedUpdateTag(): String {
        return context.dataStore.data.first()[Keys.LAST_NOTIFIED_UPDATE_TAG].orEmpty()
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.dataStore.edit { prefs ->
            if (tag.isBlank()) prefs.remove(Keys.LAST_NOTIFIED_UPDATE_TAG)
            else prefs[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag
        }
    }

    suspend fun getLastUpdateCheckMs(): Long {
        return context.dataStore.data.first()[Keys.LAST_UPDATE_CHECK_MS] ?: 0L
    }

    suspend fun setLastUpdateCheckMs(ms: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = ms
        }
    }
}
