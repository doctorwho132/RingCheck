package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryEntity
import org.json.JSONArray
import org.json.JSONObject

data class DataFeedSource(
    val id: String,
    val name: String,
    val description: String,
    val url: String,
    val enabled: Boolean,
    val priority: Int,
    val defaultCategory: String,
    val isBuiltIn: Boolean = true,
    val lastSyncTime: Long = 0L,
    val lastSyncCount: Int = 0,
    val lastSyncSuccess: Boolean? = null,
    val lastSyncMessage: String = "尚未同步"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("description", description)
        put("url", url)
        put("enabled", enabled)
        put("priority", priority)
        put("defaultCategory", defaultCategory)
        put("isBuiltIn", isBuiltIn)
        put("lastSyncTime", lastSyncTime)
        put("lastSyncCount", lastSyncCount)
        if (lastSyncSuccess != null) put("lastSyncSuccess", lastSyncSuccess)
        put("lastSyncMessage", lastSyncMessage)
    }

    companion object {
        private const val RAW_BASE = "https://raw.githubusercontent.com/doctorwho132/RingCheck/main/data"

        const val FEED_COMMUNITY_SPAM = "community-spam"
        const val FEED_BANKS = "banks"
        const val FEED_GOV_PUBLIC = "gov-public"
        const val FEED_MEDICAL = "medical"

        fun defaultBuiltInFeeds(): List<DataFeedSource> = listOf(
            DataFeedSource(
                id = FEED_COMMUNITY_SPAM,
                name = "社群反詐／電銷與常見客服",
                description = "託管於 RingCheck 倉庫，收錄常見客服、電銷與高風險回報號碼（優先度高）",
                url = "$RAW_BASE/community-spam.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_SPAM_FEED,
                defaultCategory = "SCAM",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_BANKS,
                name = "金管會全台銀行與金融機構",
                description = "銀行總行、各分行、保險與證券登記電話（每日自動更新，可防 +886 冒用）",
                url = "$RAW_BASE/banks.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "BANK",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_GOV_PUBLIC,
                name = "台灣郵局／警政／消防公部門",
                description = "中華郵政營業據點（郵務與儲匯）、警察分局聯繫窗口與消防應變單位",
                url = "$RAW_BASE/gov-public.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "GOVERNMENT",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_MEDICAL,
                name = "健保署全台醫療院所（醫院／診所／藥局）",
                description = "超過 3 萬筆全台健保特約醫療機構電話，預設關閉，可依需求手動開啟同步",
                url = "$RAW_BASE/medical.json",
                enabled = false,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "MEDICAL",
                isBuiltIn = true
            )
        )

        fun fromJson(obj: JSONObject): DataFeedSource {
            return DataFeedSource(
                id = obj.optString("id"),
                name = obj.optString("name"),
                description = obj.optString("description"),
                url = obj.optString("url"),
                enabled = obj.optBoolean("enabled", true),
                priority = obj.optInt("priority", PhoneEntryEntity.PRIORITY_CUSTOM_FEED),
                defaultCategory = obj.optString("defaultCategory", "SCAM"),
                isBuiltIn = obj.optBoolean("isBuiltIn", false),
                lastSyncTime = obj.optLong("lastSyncTime", 0L),
                lastSyncCount = obj.optInt("lastSyncCount", 0),
                lastSyncSuccess = if (obj.has("lastSyncSuccess") && !obj.isNull("lastSyncSuccess")) {
                    obj.optBoolean("lastSyncSuccess")
                } else {
                    null
                },
                lastSyncMessage = obj.optString("lastSyncMessage", "尚未同步")
            )
        }

        fun encodeList(feeds: List<DataFeedSource>): String {
            val arr = JSONArray()
            feeds.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun decodeList(json: String?): List<DataFeedSource>? {
            if (json.isNullOrBlank()) return null
            return try {
                val arr = JSONArray(json)
                val list = mutableListOf<DataFeedSource>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val item = fromJson(obj)
                    if (item.id.isNotBlank() && item.url.isNotBlank()) {
                        list.add(item)
                    }
                }
                list.ifEmpty { null }
            } catch (_: Exception) {
                null
            }
        }
    }
}
