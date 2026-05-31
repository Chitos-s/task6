package com.example.ramapp.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFERENCES_NAME = "ramapp_preferences"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = PREFERENCES_NAME)

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.dataStore

    companion object {
        val SHOW_ONLY_CACHED = booleanPreferencesKey("show_only_cached")
    }

    val showOnlyCachedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[SHOW_ONLY_CACHED] ?: false
    }

    suspend fun setShowOnlyCached(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[SHOW_ONLY_CACHED] = show
        }
    }
}
