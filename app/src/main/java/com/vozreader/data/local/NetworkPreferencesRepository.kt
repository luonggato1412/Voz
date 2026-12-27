package com.vozreader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.networkPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voz_network_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

interface NetworkPreferencesRepository {
    val dohSettings: StateFlow<DohSettings>
    suspend fun setDohEnabled(enabled: Boolean)
    suspend fun setDohProvider(provider: DohProvider)
}

@Singleton
class DataStoreNetworkPreferencesRepository @Inject constructor(
    @ApplicationContext context: Context,
) : NetworkPreferencesRepository {

    private val dataStore = context.networkPreferencesDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val dohSettings: StateFlow<DohSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val enabled = prefs[KEY_DOH_ENABLED] ?: true
            val provider = DohProvider.fromKey(prefs[KEY_DOH_PROVIDER])
            DohSettings(enabled = enabled, provider = provider)
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = DohSettings(),
        )

    override suspend fun setDohEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DOH_ENABLED] = enabled
        }
    }

    override suspend fun setDohProvider(provider: DohProvider) {
        dataStore.edit { prefs ->
            prefs[KEY_DOH_PROVIDER] = provider.key
            prefs[KEY_DOH_ENABLED] = provider != DohProvider.SYSTEM
        }
    }

    private companion object {
        val KEY_DOH_ENABLED = booleanPreferencesKey("doh_enabled")
        val KEY_DOH_PROVIDER = stringPreferencesKey("doh_provider")
    }
}
