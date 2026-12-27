package com.vozreader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dedicated DataStore file (`datastore/voz_cookies.preferences_pb`) excluded from
 * Android cloud backup and device transfer in backup_rules.xml & data_extraction_rules.xml.
 */
private val Context.cookieDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voz_cookies",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface CookieStorage {
    suspend fun readEncryptedPayload(): String?
    suspend fun writeEncryptedPayload(payload: String)
    suspend fun clear()
}

@Singleton
class DataStoreCookieStorage @Inject constructor(
    @ApplicationContext context: Context,
) : CookieStorage {

    private val dataStore = context.cookieDataStore

    override suspend fun readEncryptedPayload(): String? {
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()[KEY_ENCRYPTED_COOKIES]
    }

    override suspend fun writeEncryptedPayload(payload: String) {
        dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_COOKIES] = payload
        }
    }

    override suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_COOKIES)
        }
    }

    private companion object {
        val KEY_ENCRYPTED_COOKIES = stringPreferencesKey("encrypted_cookies_payload")
    }
}
