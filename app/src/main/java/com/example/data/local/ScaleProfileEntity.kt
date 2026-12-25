package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scale_profiles")
data class ScaleProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val presetType: String,
    val decimalMode: String,
    val defaultUnit: String,
    val contrastBoost: Float = 1.35f,
    /**
     * Pipe-separated key=value pairs of learned OCR character replacements,
     * e.g. "O=0|l=1|S=5|B=8" so zero extra JSON parsing library is needed.
     */
    val replacementRules: String = "",
    val learnedSamples: Int = 0,
    val isDefault: Boolean = false
) {
    fun parsedReplacements(): Map<Char, Char> {
        if (replacementRules.isBlank()) return emptyMap()
        return buildMap {
            replacementRules.split("|").forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx == 1 && pair.length == 3) {
                    put(pair[0], pair[2])
                }
            }
        }
    }

    companion object {
        fun encodeReplacements(map: Map<Char, Char>): String =
            map.entries.joinToString("|") { "${it.key}=${it.value}" }
    }
}
