package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryDao
import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.RiskLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class CallerLookupEngineTest {

    private class FakePhoneEntryDao(initial: List<PhoneEntryEntity> = emptyList()) : PhoneEntryDao {
        private val map = LinkedHashMap<String, PhoneEntryEntity>().apply {
            initial.forEach { put(it.normalizedNumber, it) }
        }
        private val state = MutableStateFlow(map.values.toList())

        override suspend fun findByKeys(keys: List<String>): PhoneEntryEntity? {
            return keys.firstNotNullOfOrNull { map[it] }
        }

        override fun observeAll(): Flow<List<PhoneEntryEntity>> = state
        override suspend fun getAll(): List<PhoneEntryEntity> = map.values.toList()
        override fun search(query: String): Flow<List<PhoneEntryEntity>> = state.map { list ->
            list.filter { it.label.contains(query) || it.normalizedNumber.contains(query) }
        }

        override fun observeCount(): Flow<Int> = state.map { it.size }
        override suspend fun count(): Int = map.size

        override suspend fun upsert(entry: PhoneEntryEntity) {
            map[entry.normalizedNumber] = entry
            state.value = map.values.toList()
        }

        override suspend fun upsertAll(entries: List<PhoneEntryEntity>) {
            entries.forEach { map[it.normalizedNumber] = it }
            state.value = map.values.toList()
        }

        override suspend fun deleteByNumber(normalizedNumber: String) {
            map.remove(normalizedNumber)
            state.value = map.values.toList()
        }

        override suspend fun deleteBySource(source: String) {
            map.entries.removeIf { it.value.source == source }
            state.value = map.values.toList()
        }
    }

    @Test
    fun spoofedPlus886ImpersonatingKnownSafeBankEscalatesToHighRisk() = runTest {
        val dao = FakePhoneEntryDao(SeedDataProvider.defaultEntries())
        val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())
        val settings = AppSettings(warnSuspiciousForeign = true)

        // Direct domestic call -> SAFE
        val domestic = engine.lookupLocalImmediate("0221821988", settings)
        assertEquals(RiskLevel.SAFE, domestic.riskLevel)
        assertTrue(domestic.label.contains("玉山銀行"))

        // Spoofed +886221821988 -> escalated to HIGH risk impersonation warning
        val spoofed = engine.lookupLocalImmediate("+886221821988", settings)
        assertEquals(RiskLevel.HIGH, spoofed.riskLevel)
        assertEquals(CallerCategory.SUSPICIOUS_FOREIGN, spoofed.category)
        assertTrue(spoofed.label.contains("冒用"))
    }

    @Test
    fun lookupFlowEmitsLocalFirstThenUpdatesAndCachesFromOnlineApi() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"label":"線上通報假客服","category":"SCAM","riskLevel":"HIGH","note":"社群即時回報"}""")
        )
        server.start()
        try {
            val dao = FakePhoneEntryDao()
            val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())
            val settings = AppSettings(
                onlineApiEnabled = true,
                onlineApiUrlTemplate = server.url("/lookup?phone={number}").toString(),
                onlineApiTimeoutMs = 2000L
            )

            val emissions = engine.lookupFlow("0955111222", settings).toList()
            assertEquals(2, emissions.size)

            // 1st emission: immediate local heuristic with online checking flag
            assertEquals(RiskLevel.UNKNOWN, emissions[0].riskLevel)
            assertTrue(emissions[0].isOnlineChecking)

            // 2nd emission: enriched result from online API
            assertEquals(RiskLevel.HIGH, emissions[1].riskLevel)
            assertEquals("線上通報假客服", emissions[1].label)
            assertEquals(DataSourceType.ONLINE_API, emissions[1].source)
            assertFalse(emissions[1].isOnlineChecking)

            // Cached into local DB for future offline hits
            val cached = dao.findByKeys(listOf("0955111222"))
            assertEquals("線上通報假客服", cached?.label)
            assertEquals(DataSourceType.ONLINE_CACHE.name, cached?.source)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun onlineTimeoutGracefullyClearsLoadingWithoutThrowing() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeadersDelay(1500, TimeUnit.MILLISECONDS)
                .setBody("""{"label":"Too Slow"}""")
        )
        server.start()
        try {
            val dao = FakePhoneEntryDao()
            val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())
            val settings = AppSettings(
                onlineApiEnabled = true,
                onlineApiUrlTemplate = server.url("/lookup?phone={number}").toString(),
                onlineApiTimeoutMs = 300L
            )

            val emissions = engine.lookupFlow("0955999888", settings).toList()
            assertEquals(2, emissions.size)
            assertTrue(emissions[0].isOnlineChecking)
            assertFalse(emissions[1].isOnlineChecking)
            assertEquals(RiskLevel.UNKNOWN, emissions[1].riskLevel)
        } finally {
            server.shutdown()
        }
    }
}
