package com.auralis.music.data.repository

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SearchHistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("auralis_search_history", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<String>> = _history.asStateFlow()

    private fun loadHistory(): List<String> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<String>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHistory(items: List<String>) {
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(items)).apply()
        _history.value = items
    }

    fun addQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val updated = (listOf(trimmed) + _history.value.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_ITEMS)
        saveHistory(updated)
    }

    fun removeQuery(query: String) {
        val updated = _history.value.filterNot { it.equals(query, ignoreCase = true) }
        saveHistory(updated)
    }

    fun clearAll() {
        saveHistory(emptyList())
    }

    companion object {
        private const val KEY_HISTORY = "queries_json"
        private const val MAX_ITEMS = 15
    }
}
