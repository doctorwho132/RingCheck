package com.ringcheck.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "phone_entries",
    indices = [Index(value = ["category"]), Index(value = ["riskLevel"])]
)
data class PhoneEntryEntity(
    @PrimaryKey
    val normalizedNumber: String,
    val rawNumber: String,
    val label: String,
    val category: String,
    val riskLevel: String,
    val source: String,
    val note: String = "",
    val reportCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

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
    val timestamp: Long = System.currentTimeMillis(),
    val isSimulated: Boolean = false
)
