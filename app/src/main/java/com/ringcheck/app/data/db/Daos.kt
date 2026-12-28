package com.ringcheck.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class FeedCountRow(
    val feedId: String,
    val count: Int
)

@Dao
interface PhoneEntryDao {

    /**
     * Resolves an incoming phone number honoring strict priority:
     * User Tag (100) > Community Spam/Telemarketing (70) > Online Cache (60)
     * > Custom Feeds (50) > Official Directories (30) > Built-in Seed (10).
     */
    @Query(
        """
        SELECT * FROM phone_entries
        WHERE normalizedNumber IN (:keys)
        ORDER BY priority DESC, updatedAt DESC
        LIMIT 1
        """
    )
    suspend fun findByKeys(keys: List<String>): PhoneEntryEntity?

    @Query(
        """
        SELECT * FROM phone_entries
        WHERE (:category IS NULL OR category = :category)
          AND (
            :query = ''
            OR normalizedNumber LIKE '%' || :query || '%'
            OR rawNumber LIKE '%' || :query || '%'
            OR label LIKE '%' || :query || '%'
            OR note LIKE '%' || :query || '%'
          )
        ORDER BY priority DESC, updatedAt DESC
        LIMIT :limit
        """
    )
    fun observeFilteredLimited(
        query: String,
        category: String?,
        limit: Int = 100
    ): Flow<List<PhoneEntryEntity>>

    @Query("SELECT * FROM phone_entries ORDER BY priority DESC, updatedAt DESC")
    suspend fun getAll(): List<PhoneEntryEntity>

    @Query("SELECT * FROM phone_entries WHERE feedId = :feedId ORDER BY updatedAt DESC")
    suspend fun getByFeedId(feedId: String): List<PhoneEntryEntity>

    @Query("SELECT COUNT(DISTINCT normalizedNumber) FROM phone_entries")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM phone_entries")
    suspend fun count(): Int

    @Query("SELECT feedId, COUNT(*) AS count FROM phone_entries GROUP BY feedId")
    fun observeFeedCounts(): Flow<List<FeedCountRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PhoneEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<PhoneEntryEntity>)

    @Query("DELETE FROM phone_entries WHERE normalizedNumber = :normalizedNumber AND feedId = :feedId")
    suspend fun deleteByNumberAndFeed(normalizedNumber: String, feedId: String)

    @Query("DELETE FROM phone_entries WHERE feedId = :feedId")
    suspend fun deleteByFeedId(feedId: String)

    /**
     * Atomically replaces all records belonging to a specific feed in batches
     * so expired entries are removed while never touching other feeds or user tags.
     */
    @Transaction
    suspend fun replaceFeedEntries(feedId: String, entries: List<PhoneEntryEntity>) {
        deleteByFeedId(feedId)
        entries.chunked(1000).forEach { batch ->
            upsertAll(batch)
        }
    }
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
