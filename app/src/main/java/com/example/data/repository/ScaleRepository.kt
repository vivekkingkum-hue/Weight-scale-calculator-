package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CalcTapeEntity
import com.example.data.local.ScaleProfileEntity
import com.example.data.local.UserPreferences
import com.example.data.local.WeightEntryEntity
import com.example.data.model.DecimalMode
import com.example.data.model.WeightFormat
import com.example.data.model.WeightUnit
import com.example.data.storage.PhotoStorage
import kotlinx.coroutines.flow.Flow

class ScaleRepository(
    private val database: AppDatabase,
    private val preferences: AppPreferences,
    val photoStorage: PhotoStorage
) {
    private val entryDao = database.weightEntryDao()
    private val profileDao = database.scaleProfileDao()
    private val tapeDao = database.calcTapeDao()

    val allEntries: Flow<List<WeightEntryEntity>> = entryDao.observeAllEntries()
    val distinctDates: Flow<List<String>> = entryDao.observeDistinctDates()
    val allProfiles: Flow<List<ScaleProfileEntity>> = profileDao.observeAllProfiles()
    val calcTape: Flow<List<CalcTapeEntity>> = tapeDao.observeRecentTape()
    val userPreferences: Flow<UserPreferences> = preferences.preferencesFlow

    fun entriesForDate(dateKey: String): Flow<List<WeightEntryEntity>> =
        entryDao.observeEntriesByDate(dateKey)

    suspend fun ensureDefaultProfiles() {
        AppDatabase.seedDefaultProfiles(profileDao)
    }

    suspend fun findDuplicatePhoto(hash: String): WeightEntryEntity? =
        entryDao.findByPhotoHash(hash)

    suspend fun insertEntry(entry: WeightEntryEntity): Long =
        entryDao.insert(entry)

    suspend fun updateEntry(entry: WeightEntryEntity) =
        entryDao.update(entry)

    suspend fun deleteEntry(entry: WeightEntryEntity) {
        entryDao.delete(entry)
        photoStorage.deletePhoto(entry.photoPath)
    }

    suspend fun deleteEntryById(id: Long) {
        val existing = entryDao.getEntryById(id) ?: return
        deleteEntry(existing)
    }

    suspend fun getProfileById(id: Long): ScaleProfileEntity? =
        profileDao.getProfileById(id)

    suspend fun saveProfile(profile: ScaleProfileEntity): Long =
        profileDao.insert(profile)

    suspend fun updateProfile(profile: ScaleProfileEntity) =
        profileDao.update(profile)

    suspend fun deleteProfile(profile: ScaleProfileEntity) {
        if (!profile.isDefault) {
            profileDao.delete(profile)
        }
    }

    /**
     * Learns user correction rules into the given ScaleProfile so future scans on the same
     * physical weighing machine become more accurate automatically.
     */
    suspend fun learnCorrectionForProfile(
        profileId: Long,
        decimalMode: DecimalMode? = null,
        unit: WeightUnit? = null,
        rawOcrText: String,
        correctedDigitsOnly: String
    ) {
        val profile = profileDao.getProfileById(profileId) ?: return
        val currentMap = profile.parsedReplacements().toMutableMap()

        val rawCompact = rawOcrText
            .replace(Regex("(?i)(kg|kgs|lb|lbs|gm|g)\\b"), "")
            .filter { it.isLetterOrDigit() }

        if (rawCompact.length == correctedDigitsOnly.length && rawCompact.isNotEmpty()) {
            for (i in rawCompact.indices) {
                val r = rawCompact[i]
                val c = correctedDigitsOnly[i]
                if (r != c && c.isDigit() && !r.isDigit()) {
                    currentMap[r] = c
                }
            }
        }

        val updated = profile.copy(
            decimalMode = decimalMode?.name ?: profile.decimalMode,
            defaultUnit = unit?.name ?: profile.defaultUnit,
            replacementRules = ScaleProfileEntity.encodeReplacements(currentMap),
            learnedSamples = profile.learnedSamples + 1
        )
        profileDao.update(updated)
    }

    suspend fun clearLearnedRules(profileId: Long) {
        val profile = profileDao.getProfileById(profileId) ?: return
        profileDao.update(profile.copy(replacementRules = "", learnedSamples = 0))
    }

    suspend fun setActiveProfileId(id: Long) = preferences.setActiveProfileId(id)

    suspend fun setBusinessName(name: String) = preferences.setBusinessName(name)

    suspend fun setIncludePhotosInPdf(include: Boolean) = preferences.setIncludePhotosInPdf(include)

    suspend fun setIncludeUpiQrInPdf(include: Boolean) = preferences.setIncludeUpiQrInPdf(include)

    suspend fun setUpiDetails(upiId: String, payeeName: String) =
        preferences.setUpiDetails(upiId, payeeName)

    suspend fun setSessionStartTimestamp(timestampMs: Long) =
        preferences.setSessionStartTimestamp(timestampMs)

    suspend fun setNowBatchDetails(customerName: String, ratePerKgText: String) =
        preferences.setNowBatchDetails(customerName, ratePerKgText)

    suspend fun clearNowBatch(timestampMs: Long) =
        preferences.clearNowBatch(timestampMs)

    suspend fun setCameraEnabled(enabled: Boolean) = preferences.setCameraEnabled(enabled)

    suspend fun saveCalculatorState(expression: String, result: String, source: String) =
        preferences.saveCalculatorState(expression, result, source)

    suspend fun addCalcTape(expression: String, result: String, sourceLabel: String) {
        tapeDao.insert(
            CalcTapeEntity(
                dateKey = WeightFormat.todayKey(),
                timestamp = System.currentTimeMillis(),
                expression = expression,
                result = result,
                sourceLabel = sourceLabel
            )
        )
    }

    suspend fun deleteCalcTapeItem(id: Long) = tapeDao.deleteById(id)

    suspend fun clearCalcTape() = tapeDao.clearAll()

    suspend fun getRecentTape(): List<CalcTapeEntity> = tapeDao.getRecentTape()

    suspend fun cleanupPhotosKeepNumbers(): Int {
        entryDao.clearAllPhotoPaths()
        return photoStorage.clearAllPhotos()
    }
}
