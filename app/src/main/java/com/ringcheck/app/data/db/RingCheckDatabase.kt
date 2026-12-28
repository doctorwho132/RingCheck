package com.ringcheck.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PhoneEntryEntity::class, CallLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RingCheckDatabase : RoomDatabase() {
    abstract fun phoneEntryDao(): PhoneEntryDao
    abstract fun callLogDao(): CallLogDao

    companion object {
        @Volatile
        private var INSTANCE: RingCheckDatabase? = null

        fun getInstance(context: Context): RingCheckDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RingCheckDatabase::class.java,
                    "ringcheck.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
