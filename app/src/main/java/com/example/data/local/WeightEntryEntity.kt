package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "weight_entries",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["photoHash"])
    ]
)
data class WeightEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateKey: String,
    val timestamp: Long,
    val rawOcrText: String,
    val originalValue: Double,
    val originalUnit: String,
    val weightKg: Double,
    val tareKg: Double = 0.0,
    val netWeightKg: Double,
    val decimalPlacesUsed: Int = 3,
    val profileId: Long = 1L,
    val photoPath: String? = null,
    val photoHash: String? = null,
    val note: String = "",
    val confidence: String = "MANUAL",
    val isDuplicateWarning: Boolean = false
)
