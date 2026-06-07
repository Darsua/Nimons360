package com.nimons360.app.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nimons360.app.domain.model.CustomPinCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nimons360_settings")

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private val LOCATION_SHARING_ENABLED = booleanPreferencesKey("location_sharing_enabled")
        private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val SELECTED_CUSTOM_PIN_ID = stringPreferencesKey("selected_custom_pin_id")
    }

    val isLocationSharingEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[LOCATION_SHARING_ENABLED] ?: true
    }

    val isNotificationsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[NOTIFICATIONS_ENABLED] ?: true
    }

    val selectedCustomPinId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[SELECTED_CUSTOM_PIN_ID] ?: CustomPinCatalog.DEFAULT_PIN_ID
    }

    suspend fun setLocationSharingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[LOCATION_SHARING_ENABLED] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSelectedCustomPinId(pinId: String) {
        context.dataStore.edit { it[SELECTED_CUSTOM_PIN_ID] = pinId }
    }
}
