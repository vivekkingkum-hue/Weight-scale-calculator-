package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "scalesnap_prefs")

data class UserPreferences(
    val activeProfileId: Long = 1L,
    val businessName: String = "Weight Scale Calculator",
    val includePhotosInPdf: Boolean = true,
    val lastCalcExpression: String = "",
    val lastCalcResult: String = "0",
    val lastCalcSource: String = ""
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val INCLUDE_PHOTOS_PDF = booleanPreferencesKey("include_photos_pdf")
        val LAST_CALC_EXPRESSION = stringPreferencesKey("last_calc_expression")
        val LAST_CALC_RESULT = stringPreferencesKey("last_calc_result")
        val LAST_CALC_SOURCE = stringPreferencesKey("last_calc_source")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            businessName = prefs[Keys.BUSINESS_NAME] ?: "Weight Scale Calculator",
            includePhotosInPdf = prefs[Keys.INCLUDE_PHOTOS_PDF] ?: true,
            lastCalcExpression = prefs[Keys.LAST_CALC_EXPRESSION] ?: "",
            lastCalcResult = prefs[Keys.LAST_CALC_RESULT] ?: "0",
            lastCalcSource = prefs[Keys.LAST_CALC_SOURCE] ?: ""
        )
    }

    suspend fun setActiveProfileId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    }

    suspend fun setBusinessName(name: String) {
        context.dataStore.edit { it[Keys.BUSINESS_NAME] = name.trim().ifEmpty { "Weight Scale Calculator" } }
    }

    suspend fun setIncludePhotosInPdf(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_PHOTOS_PDF] = include }
    }

    suspend fun saveCalculatorState(expression: String, result: String, source: String) {
        context.dataStore.edit {
            it[Keys.LAST_CALC_EXPRESSION] = expression
            it[Keys.LAST_CALC_RESULT] = result
            it[Keys.LAST_CALC_SOURCE] = source
        }
    }
}
