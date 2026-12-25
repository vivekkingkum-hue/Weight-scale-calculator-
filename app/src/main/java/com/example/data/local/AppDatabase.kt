package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        WeightEntryEntity::class,
        ScaleProfileEntity::class,
        CalcTapeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun weightEntryDao(): WeightEntryDao
    abstract fun scaleProfileDao(): ScaleProfileDao
    abstract fun calcTapeDao(): CalcTapeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                "scalesnap.db"
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaultProfiles(getInstance(context).scaleProfileDao())
                        }
                    }
                })
                .build()
        }

        suspend fun seedDefaultProfiles(dao: ScaleProfileDao) {
            if (dao.count() > 0) return
            val defaults = listOf(
                ScaleProfileEntity(
                    name = "Universal Scale (3 Dec)",
                    presetType = "AUTO",
                    decimalMode = "FIXED_3",
                    defaultUnit = "KG",
                    contrastBoost = 1.4f,
                    isDefault = true
                ),
                ScaleProfileEntity(
                    name = "Red / Orange LED",
                    presetType = "LED_RED",
                    decimalMode = "FIXED_3",
                    defaultUnit = "KG",
                    contrastBoost = 1.85f
                ),
                ScaleProfileEntity(
                    name = "Green / Blue LED",
                    presetType = "LED_GREEN",
                    decimalMode = "FIXED_3",
                    defaultUnit = "KG",
                    contrastBoost = 1.75f
                ),
                ScaleProfileEntity(
                    name = "LCD / Pocket Scale",
                    presetType = "LCD_DARK",
                    decimalMode = "FIXED_2",
                    defaultUnit = "KG",
                    contrastBoost = 1.55f
                ),
                ScaleProfileEntity(
                    name = "Printed Weight Slip",
                    presetType = "RECEIPT",
                    decimalMode = "AUTO_DOT",
                    defaultUnit = "KG",
                    contrastBoost = 1.3f
                )
            )
            defaults.forEach { dao.insert(it) }
        }
    }
}
