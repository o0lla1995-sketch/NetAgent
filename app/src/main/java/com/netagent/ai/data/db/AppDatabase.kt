package com.netagent.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MissionEntity::class, RunEntity::class, AttemptLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun missionDao(): MissionDao
    abstract fun runDao(): RunDao
    abstract fun logDao(): LogDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** v1 -> v2: the agent-programmed mission code + dev context columns. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE missions ADD COLUMN script TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE missions ADD COLUMN understanding TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE missions ADD COLUMN devReport TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE runs ADD COLUMN patches INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attempt_logs ADD COLUMN scriptError TEXT NOT NULL DEFAULT ''")
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "netagent.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
