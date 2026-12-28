package com.ringcheck.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PhoneEntryDao {

    @Query("SELECT * FROM phone_entries WHERE normalizedNumber IN (:keys) LIMIT 1")
    suspend fun findByKeys(keys: List<String>): PhoneEntryEntity?

    @Query("SELECT * FROM phone_entries ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PhoneEntryEntity>>

    @Query("SELECT * FROM phone_entries ORDER BY updatedAt DESC")
    suspend fun getAll(): List<PhoneEntryEntity>

    @Query(
        """
        SELECT * FROM phone_entries
        WHERE normalizedNumber LIKE '%' || :query || '%'
           OR rawNumber LIKE '%' || :query || '%'
           OR label LIKE '%' || :query || '%'
           OR note LIKE '%' || :query || '%'
        ORDER BY updatedAt DESC
        """
    )
    fun search(query: String): Flow<List<PhoneEntryEntity>>

    @Query("SELECT COUNT(*) FROM phone_entries")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM phone_entries")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PhoneEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<PhoneEntryEntity>)

    @Query("DELETE FROM phone_entries WHERE normalizedNumber = :normalizedNumber")
    suspend fun deleteByNumber(normalizedNumber: String)

    @Query("DELETE FROM phone_entries WHERE source = :source")
    suspend fun deleteBySource(source: String)
}

@Dao
interface CallLogDao {

    @Query("SELECT * FROM call_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<CallLogEntity>>

    @Query("SELECT COUNT(*) FROM call_logs")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM call_logs WHERE riskLevel IN ('HIGH', 'MEDIUM', 'CAUTION')")
    fun observeRiskCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: CallLogEntity): Long

    @Query(
        """
        UPDATE call_logs
        SET label = :label, category = :category, riskLevel = :riskLevel, source = :source, detailNote = :detailNote
        WHERE id = :id
        """
    )
    suspend fun updateLogClassification(
        id: Long,
        label: String,
        category: String,
        riskLevel: String,
        source: String,
        detailNote: String
    )

    @Query(
        """
        UPDATE call_logs
        SET label = :label, category = :category, riskLevel = :riskLevel, source = :source
        WHERE normalizedNumber = :normalizedNumber
        """
    )
    suspend fun updateLogsForNumber(
        normalizedNumber: String,
        label: String,
        category: String,
        riskLevel: String,
        source: String
    )

    @Query("DELETE FROM call_logs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_logs")
    suspend fun clearAll()
}
