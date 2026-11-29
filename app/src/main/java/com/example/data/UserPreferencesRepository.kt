package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BoostTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "teznet_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_TIER = stringPreferencesKey("selected_tier")
    }

    val selectedTierFlow: Flow<BoostTier> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.SELECTED_TIER]
        BoostTier.entries.firstOrNull { it.name == raw } ?: BoostTier.FIVE_X
    }

    suspend fun saveSelectedTier(tier: BoostTier) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_TIER] = tier.name
        }
    }
}
