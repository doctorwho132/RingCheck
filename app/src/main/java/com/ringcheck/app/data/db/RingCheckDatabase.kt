package com.ringcheck.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PhoneEntryEntity::class, CallLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class RingCheckDatabase : RoomDatabase() {
    abstract fun phoneEntryDao(): PhoneEntryDao
    abstract fun callLogDao(): CallLogDao

    companion object {
        @Volatile
        private var INSTANCE: RingCheckDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rebuild phone_entries with composite PK (normalizedNumber, feedId) and priority
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `phone_entries_v2` (
                        `normalizedNumber` TEXT NOT NULL,
                        `feedId` TEXT NOT NULL,
                        `rawNumber` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `riskLevel` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `reportCount` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedNumber`, `feedId`)
                    )
                    """.trimIndent()
                )

                // Preserve user custom tags & online cache from v1; drop old demo seed rows
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `phone_entries_v2` (
                        normalizedNumber, feedId, rawNumber, label, category, riskLevel,
                        source, priority, note, reportCount, updatedAt
                    )
                    SELECT
                        normalizedNumber,
                        CASE
                            WHEN source = 'USER_TAG' THEN 'user'
                            WHEN source = 'ONLINE_CACHE' THEN 'online-cache'
                            ELSE 'legacy-open-data'
                        END,
                        rawNumber, label, category, riskLevel, source,
                        CASE
                            WHEN source = 'USER_TAG' THEN 100
                            WHEN source = 'ONLINE_CACHE' THEN 60
                            ELSE 30
                        END,
                        note, reportCount, updatedAt
                    FROM `phone_entries`
                    WHERE source != 'SEED'
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE `phone_entries`")
                db.execSQL("ALTER TABLE `phone_entries_v2` RENAME TO `phone_entries`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_phone_entries_normalizedNumber` ON `phone_entries` (`normalizedNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_phone_entries_feedId` ON `phone_entries` (`feedId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_phone_entries_category` ON `phone_entries` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_phone_entries_riskLevel` ON `phone_entries` (`riskLevel`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_phone_entries_priority` ON `phone_entries` (`priority`)")

                // Rebuild call_logs without isSimulated column (and remove past simulated logs)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `call_logs_v2` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `phoneNumber` TEXT NOT NULL,
                        `normalizedNumber` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `riskLevel` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `regionInfo` TEXT NOT NULL,
                        `detailNote` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `call_logs_v2` (
                        id, phoneNumber, normalizedNumber, label, category, riskLevel,
                        source, regionInfo, detailNote, timestamp
                    )
                    SELECT
                        id, phoneNumber, normalizedNumber, label, category, riskLevel,
                        source, regionInfo, detailNote, timestamp
                    FROM `call_logs`
                    WHERE isSimulated = 0
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `call_logs`")
                db.execSQL("ALTER TABLE `call_logs_v2` RENAME TO `call_logs`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_logs_timestamp` ON `call_logs` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_logs_normalizedNumber` ON `call_logs` (`normalizedNumber`)")
            }
        }

        fun getInstance(context: Context): RingCheckDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RingCheckDatabase::class.java,
                    "ringcheck.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
