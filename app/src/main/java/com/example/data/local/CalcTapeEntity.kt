package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calc_tape")
data class CalcTapeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateKey: String,
    val timestamp: Long,
    val expression: String,
    val result: String,
    val sourceLabel: String = "Manual"
)
