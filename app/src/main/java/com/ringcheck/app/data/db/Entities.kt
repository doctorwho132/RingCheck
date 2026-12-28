package com.ringcheck.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "phone_entries",
    primaryKeys = ["normalizedNumber", "feedId"],
    indices = [
        Index(value = ["normalizedNumber"]),
        Index(value = ["feedId"]),
        Index(value = ["category"]),
        Index(value = ["riskLevel"]),
        Index(value = ["priority"])
    ]
)
data class PhoneEntryEntity(
    val normalizedNumber: String,
    val feedId: String = FEED_SEED,
    val rawNumber: String,
    val label: String,
    val category: String,
    val riskLevel: String,
    val source: String,
    val priority: Int = PRIORITY_SEED,
    val note: String = "",
    val reportCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val FEED_USER = "user"
        const val FEED_ONLINE_CACHE = "online-cache"
        const val FEED_SEED = "seed"

        const val PRIORITY_USER = 100
        const val PRIORITY_SPAM_FEED = 70
        const val PRIORITY_ONLINE_CACHE = 60
        const val PRIORITY_CUSTOM_FEED = 50
        const val PRIORITY_OFFICIAL_FEED = 30
        const val PRIORITY_SEED = 10
    }
}

@Entity(
    tableName = "call_logs",
    indices = [Index(value = ["timestamp"]), Index(value = ["normalizedNumber"])]
)
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val phoneNumber: String,
    val normalizedNumber: String,
    val label: String,
    val category: String,
    val riskLevel: String,
    val source: String,
    val regionInfo: String,
    val detailNote: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
