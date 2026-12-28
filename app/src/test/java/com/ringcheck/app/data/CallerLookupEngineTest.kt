package com.ringcheck.app.data

import com.ringcheck.app.data.db.FeedCountRow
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
        private val map = LinkedHashMap<Pair<String, String>, PhoneEntryEntity>().apply {
            initial.forEach { put(it.normalizedNumber to it.feedId, it) }
        }
        private val state = MutableStateFlow(map.values.toList())

        override suspend fun findByKeys(keys: List<String>): PhoneEntryEntity? {
            return map.values
                .filter { it.normalizedNumber in keys }
                .sortedWith(compareByDescending<PhoneEntryEntity> { it.priority }.thenByDescending { it.updatedAt })
                .firstOrNull()
        }

        override fun observeFilteredLimited(query: String, category: String?, limit: Int): Flow<List<PhoneEntryEntity>> {
            return state.map { list ->
                list.filter {
                    (category == null || it.category == category) &&
                        (query.isEmpty() || it.label.contains(query) || it.normalizedNumber.contains(query))
                }.sortedByDescending { it.priority }.take(limit)
            }
        }

        override suspend fun getAll(): List<PhoneEntryEntity> = map.values.toList()
        override suspend fun getByFeedId(feedId: String): List<PhoneEntryEntity> =
            map.values.filter { it.feedId == feedId }

        override fun observeCount(): Flow<Int> = state.map { list -> list.map { it.normalizedNumber }.toSet().size }
        override suspend fun count(): Int = map.size

        override fun observeFeedCounts(): Flow<List<FeedCountRow>> = state.map { list ->
            list.groupBy { it.feedId }.map { (fid, items) -> FeedCountRow(fid, items.size) }
        }

        override suspend fun upsert(entry: PhoneEntryEntity) {
            map[entry.normalizedNumber to entry.feedId] = entry
            state.value = map.values.toList()
        }

        override suspend fun upsertAll(entries: List<PhoneEntryEntity>) {
            entries.forEach { map[it.normalizedNumber to it.feedId] = it }
            state.value = map.values.toList()
        }

        override suspend fun deleteByNumberAndFeed(normalizedNumber: String, feedId: String) {
            map.remove(normalizedNumber to feedId)
            state.value = map.values.toList()
        }

        override suspend fun deleteByFeedId(feedId: String) {
            map.entries.removeIf { it.key.second == feedId }
            state.value = map.values.toList()
        }
    }

    @Test
    fun strictPriorityConflictResolutionAndFeedReplacement() = runTest {
        val dao = FakePhoneEntryDao()
        val official = PhoneEntryEntity(
            normalizedNumber = "0223493456",
            feedId = "banks",
            rawNumber = "02-23493456",
            label = "臺灣銀行",
            category = CallerCategory.BANK.name,
            riskLevel = RiskLevel.SAFE.name,
            source = DataSourceType.OPEN_DATA.name,
            priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED
        )
        val spamFeed = PhoneEntryEntity(
            normalizedNumber = "0223493456",
            feedId = "community-spam",
            rawNumber = "0223493456",
            label = "疑似冒用銀行推銷",
            category = CallerCategory.TELEMARKETING.name,
            riskLevel = RiskLevel.MEDIUM.name,
            source = DataSourceType.OPEN_DATA.name,
            priority = PhoneEntryEntity.PRIORITY_SPAM_FEED
        )
        val userTag = PhoneEntryEntity(
            normalizedNumber = "0223493456",
            feedId = PhoneEntryEntity.FEED_USER,
            rawNumber = "0223493456",
            label = "我的分行理專",
            category = CallerCategory.USER_TAG.name,
            riskLevel = RiskLevel.SAFE.name,
            source = DataSourceType.USER_TAG.name,
            priority = PhoneEntryEntity.PRIORITY_USER
        )

        dao.upsertAll(listOf(official, spamFeed))
        val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())

        // Spam feed (70) beats Official feed (30)
        val res1 = engine.lookupLocalImmediate("0223493456", AppSettings())
        assertEquals("疑似冒用銀行推銷", res1.label)

        // User tag (100) beats Spam feed (70) and Official feed (30)
        dao.upsert(userTag)
        val res2 = engine.lookupLocalImmediate("0223493456", AppSettings())
        assertEquals("我的分行理專", res2.label)

        // Replacing "banks" feed never touches user tag
        dao.replaceFeedEntries("banks", emptyList())
        val res3 = engine.lookupLocalImmediate("0223493456", AppSettings())
        assertEquals("我的分行理專", res3.label)
    }

    @Test
    fun spoofedPlus886ImpersonatingKnownSafeBankEscalatesToHighRisk() = runTest {
        val dao = FakePhoneEntryDao(SeedDataProvider.defaultEntries())
        val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())
        val settings = AppSettings(warnSuspiciousForeign = true)

        val domestic = engine.lookupLocalImmediate("0221821988", settings)
        assertEquals(RiskLevel.SAFE, domestic.riskLevel)
        assertTrue(domestic.label.contains("玉山銀行"))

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

            assertEquals(RiskLevel.UNKNOWN, emissions[0].riskLevel)
            assertTrue(emissions[0].isOnlineChecking)

            assertEquals(RiskLevel.HIGH, emissions[1].riskLevel)
            assertEquals("線上通報假客服", emissions[1].label)
            assertEquals(DataSourceType.ONLINE_API, emissions[1].source)
            assertFalse(emissions[1].isOnlineChecking)

            val cached = dao.findByKeys(listOf("0955111222"))
            assertEquals("線上通報假客服", cached?.label)
            assertEquals(PhoneEntryEntity.FEED_ONLINE_CACHE, cached?.feedId)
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

    @Test
    fun proactiveHighRiskPrefixesFlagVoipPremiumAndHighRiskForeign() = runTest {
        val dao = FakePhoneEntryDao()
        val engine = CallerLookupEngine(dao, HttpOnlineLookupClient())
        val aggressive = AppSettings(warnSuspiciousForeign = true, warnHighRiskPrefixes = true)
        val gentle = AppSettings(warnSuspiciousForeign = true, warnHighRiskPrefixes = false)

        // +855 Cambodia -> HIGH when aggressive, CAUTION when gentle
        assertEquals(RiskLevel.HIGH, engine.lookupLocalImmediate("+85512345678", aggressive).riskLevel)
        assertEquals(RiskLevel.CAUTION, engine.lookupLocalImmediate("+85512345678", gentle).riskLevel)

        // 070 VoIP -> CAUTION when aggressive, UNKNOWN when gentle
        val voip = engine.lookupLocalImmediate("07012345678", aggressive)
        assertEquals(RiskLevel.CAUTION, voip.riskLevel)
        assertTrue(voip.label.contains("070"))
        assertEquals(RiskLevel.UNKNOWN, engine.lookupLocalImmediate("07012345678", gentle).riskLevel)

        // 0204 premium rate -> CAUTION when aggressive
        val premium = engine.lookupLocalImmediate("0204123456", aggressive)
        assertEquals(RiskLevel.CAUTION, premium.riskLevel)
        assertTrue(premium.label.contains("020"))
    }

    @Test
    fun tellowsJsonParsingAndBuiltInFeedUpgradeMerge() {
        val client = HttpOnlineLookupClient()
        val tellowsHigh = client.parseResponseJson(
            """{"tellows":{"score":8,"comments":14,"searches":220,"location":"台北","callerNames":{"caller":["疑似貸款推銷"]}}}"""
        )
        assertEquals("疑似貸款推銷", tellowsHigh?.label)
        assertEquals(RiskLevel.HIGH, tellowsHigh?.riskLevel)
        assertEquals(14, tellowsHigh?.reportCount)

        // Simulate upgrading from v1.1 (4 feeds + 1 custom feed) to v1.2 (7 built-in feeds)
        val oldSaved = listOf(
            DataFeedSource.defaultBuiltInFeeds().first { it.id == DataFeedSource.FEED_BANKS }.copy(enabled = false, lastSyncCount = 4387),
            DataFeedSource(
                id = "custom-1",
                name = "我的自訂名單",
                description = "custom",
                url = "https://example.com/list.json",
                enabled = true,
                priority = 70,
                defaultCategory = "SCAM",
                isBuiltIn = false
            )
        )
        val merged = DataFeedSource.mergeWithBuiltIns(oldSaved)
        assertEquals(8, merged.size) // 7 built-ins + 1 custom
        assertFalse(merged.first { it.id == DataFeedSource.FEED_BANKS }.enabled)
        assertTrue(merged.any { it.id == DataFeedSource.FEED_SCHOOLS && it.enabled })
        assertTrue(merged.any { it.id == DataFeedSource.FEED_MERCHANTS && !it.enabled })
        assertTrue(merged.any { it.id == "custom-1" })
    }
}
