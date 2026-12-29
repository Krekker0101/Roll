package com.example.roll.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ScoreEntry::class],
    version = 2,
    exportSchema = false,
)
abstract class RollDatabase : RoomDatabase() {
    abstract fun scoreDao(): ScoreDao

    companion object {
        private const val DB_NAME = "roll_leaderboard.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE high_scores ADD COLUMN maxCombo INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE high_scores ADD COLUMN comboBonusPoints INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_high_scores_maxCombo ON high_scores(maxCombo)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_high_scores_locationId_maxCombo ON high_scores(locationId, maxCombo)"
                )
            }
        }

        @Volatile
        private var instance: RollDatabase? = null

        fun getInstance(context: Context): RollDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RollDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
