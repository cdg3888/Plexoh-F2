package com.cdgapp.plexoh.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.favoriteSiteOrderDataStore by preferencesDataStore(name = "favorite_site_order")

/** Persists favorite ordering without changing Room schema or creation timestamps. */
@Singleton
class FavoriteSiteOrderStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val dataStore = context.favoriteSiteOrderDataStore

    val order: Flow<List<String>> = dataStore.data.map { preferences ->
        decodeOrder(preferences[ORDER])
    }

    suspend fun saveOrder(ids: List<String>) {
        dataStore.edit { preferences ->
            preferences[ORDER] = JSONArray(ids.filter { it.isNotBlank() }.distinct()).toString()
        }
    }

    suspend fun moveToFront(id: String) {
        if (id.isBlank()) return
        dataStore.edit { preferences ->
            val current = decodeOrder(preferences[ORDER])
            preferences[ORDER] = JSONArray((listOf(id) + current.filterNot { it == id }).distinct()).toString()
        }
    }

    suspend fun remove(id: String) {
        dataStore.edit { preferences ->
            preferences[ORDER] = JSONArray(decodeOrder(preferences[ORDER]).filterNot { it == id }).toString()
        }
    }

    private fun decodeOrder(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val id = array.optString(index).trim()
                    if (id.isNotBlank()) add(id)
                }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    private companion object {
        val ORDER = stringPreferencesKey("favorite_site_order_ids")
    }
}
