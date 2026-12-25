package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WeightEntryDao {
    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC")
    fun observeAllEntries(): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entries WHERE dateKey = :dateKey ORDER BY timestamp DESC")
    fun observeEntriesByDate(dateKey: String): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entries WHERE dateKey >= :fromDateKey ORDER BY timestamp DESC")
    fun observeEntriesFromDate(fromDateKey: String): Flow<List<WeightEntryEntity>>

    @Query("SELECT DISTINCT dateKey FROM weight_entries ORDER BY dateKey DESC")
    fun observeDistinctDates(): Flow<List<String>>

    @Query("SELECT * FROM weight_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: Long): WeightEntryEntity?

    @Query("SELECT * FROM weight_entries WHERE photoHash = :hash LIMIT 1")
    suspend fun findByPhotoHash(hash: String): WeightEntryEntity?

    @Query("SELECT * FROM weight_entries WHERE photoPath IS NOT NULL")
    suspend fun getEntriesWithPhotos(): List<WeightEntryEntity>

    @Query("UPDATE weight_entries SET photoPath = NULL WHERE photoPath IS NOT NULL")
    suspend fun clearAllPhotoPaths()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: WeightEntryEntity): Long

    @Update
    suspend fun update(entry: WeightEntryEntity)

    @Delete
    suspend fun delete(entry: WeightEntryEntity)

    @Query("DELETE FROM weight_entries WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScaleProfileDao {
    @Query("SELECT * FROM scale_profiles ORDER BY isDefault DESC, id ASC")
    fun observeAllProfiles(): Flow<List<ScaleProfileEntity>>

    @Query("SELECT * FROM scale_profiles ORDER BY isDefault DESC, id ASC")
    suspend fun getAllProfiles(): List<ScaleProfileEntity>

    @Query("SELECT * FROM scale_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: Long): ScaleProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: ScaleProfileEntity): Long

    @Update
    suspend fun update(profile: ScaleProfileEntity)

    @Delete
    suspend fun delete(profile: ScaleProfileEntity)

    @Query("SELECT COUNT(*) FROM scale_profiles")
    suspend fun count(): Int
}

@Dao
interface CalcTapeDao {
    @Query("SELECT * FROM calc_tape ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentTape(): Flow<List<CalcTapeEntity>>

    @Query("SELECT * FROM calc_tape ORDER BY timestamp DESC LIMIT 20")
    suspend fun getRecentTape(): List<CalcTapeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: CalcTapeEntity): Long

    @Query("DELETE FROM calc_tape WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM calc_tape")
    suspend fun clearAll()
}
