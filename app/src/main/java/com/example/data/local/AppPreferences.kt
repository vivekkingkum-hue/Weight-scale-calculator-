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
    val includeUpiQrInPdf: Boolean = true,
    val upiId: String = "",
    val upiPayeeName: String = "",
    val sessionStartTimestamp: Long = 0L,
    val nowCustomerName: String = "",
    val nowRatePerKg: String = "",
    val cameraEnabled: Boolean = true,
    val lastCalcExpression: String = "",
    val lastCalcResult: String = "0",
    val lastCalcSource: String = ""
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val INCLUDE_PHOTOS_PDF = booleanPreferencesKey("include_photos_pdf")
        val INCLUDE_UPI_QR_PDF = booleanPreferencesKey("include_upi_qr_pdf")
        val UPI_ID = stringPreferencesKey("upi_id")
        val UPI_PAYEE_NAME = stringPreferencesKey("upi_payee_name")
        val SESSION_START_TS = longPreferencesKey("session_start_timestamp")
        val NOW_CUSTOMER_NAME = stringPreferencesKey("now_customer_name")
        val NOW_RATE_PER_KG = stringPreferencesKey("now_rate_per_kg")
        val CAMERA_ENABLED = booleanPreferencesKey("camera_enabled")
        val LAST_CALC_EXPRESSION = stringPreferencesKey("last_calc_expression")
        val LAST_CALC_RESULT = stringPreferencesKey("last_calc_result")
        val LAST_CALC_SOURCE = stringPreferencesKey("last_calc_source")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            businessName = prefs[Keys.BUSINESS_NAME] ?: "Weight Scale Calculator",
            includePhotosInPdf = prefs[Keys.INCLUDE_PHOTOS_PDF] ?: true,
            includeUpiQrInPdf = prefs[Keys.INCLUDE_UPI_QR_PDF] ?: true,
            upiId = prefs[Keys.UPI_ID] ?: "",
            upiPayeeName = prefs[Keys.UPI_PAYEE_NAME] ?: "",
            sessionStartTimestamp = prefs[Keys.SESSION_START_TS] ?: 0L,
            nowCustomerName = prefs[Keys.NOW_CUSTOMER_NAME] ?: "",
            nowRatePerKg = prefs[Keys.NOW_RATE_PER_KG] ?: "",
            cameraEnabled = prefs[Keys.CAMERA_ENABLED] ?: true,
            lastCalcExpression = prefs[Keys.LAST_CALC_EXPRESSION] ?: "",
            lastCalcResult = prefs[Keys.LAST_CALC_RESULT] ?: "0",
            lastCalcSource = prefs[Keys.LAST_CALC_SOURCE] ?: ""
        )
    }

    suspend fun setActiveProfileId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    }

    suspend fun setBusinessName(name: String) {
        context.dataStore.edit {
            it[Keys.BUSINESS_NAME] = name.trim().ifEmpty { "Weight Scale Calculator" }
        }
    }

    suspend fun setIncludePhotosInPdf(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_PHOTOS_PDF] = include }
    }

    suspend fun setIncludeUpiQrInPdf(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_UPI_QR_PDF] = include }
    }

    suspend fun setUpiDetails(upiId: String, payeeName: String) {
        context.dataStore.edit {
            it[Keys.UPI_ID] = upiId.trim()
            it[Keys.UPI_PAYEE_NAME] = payeeName.trim()
        }
    }

    suspend fun setSessionStartTimestamp(timestampMs: Long) {
        context.dataStore.edit { it[Keys.SESSION_START_TS] = timestampMs }
    }

    suspend fun setNowBatchDetails(customerName: String, ratePerKgText: String) {
        context.dataStore.edit {
            it[Keys.NOW_CUSTOMER_NAME] = customerName.trim()
            it[Keys.NOW_RATE_PER_KG] = ratePerKgText.trim()
        }
    }

    suspend fun clearNowBatch(timestampMs: Long) {
        context.dataStore.edit {
            it[Keys.SESSION_START_TS] = timestampMs
            it[Keys.NOW_CUSTOMER_NAME] = ""
            it[Keys.NOW_RATE_PER_KG] = ""
        }
    }

    suspend fun setCameraEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CAMERA_ENABLED] = enabled }
    }

    suspend fun saveCalculatorState(expression: String, result: String, source: String) {
        context.dataStore.edit {
            it[Keys.LAST_CALC_EXPRESSION] = expression
            it[Keys.LAST_CALC_RESULT] = result
            it[Keys.LAST_CALC_SOURCE] = source
        }
    }
}
