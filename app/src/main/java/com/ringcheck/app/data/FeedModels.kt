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
        const val FEED_TELEMARKETING_CS = "telemarketing-cs"
        const val FEED_BANKS = "banks"
        const val FEED_GOV_PUBLIC = "gov-public"
        const val FEED_SCHOOLS = "schools"
        const val FEED_MERCHANTS = "merchants"
        const val FEED_MEDICAL = "medical"

        const val PRIORITY_TELEMARKETING_CS = 65

        fun defaultBuiltInFeeds(): List<DataFeedSource> = listOf(
            DataFeedSource(
                id = FEED_COMMUNITY_SPAM,
                name = "社群反詐與騷擾黑名單",
                description = "高優先反詐與騷擾清單，支援在 App 內一鍵投稿至 GitHub 審核收錄",
                url = "$RAW_BASE/community-spam.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_SPAM_FEED,
                defaultCategory = "SCAM",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_TELEMARKETING_CS,
                name = "銀行／電信／電商官方電銷與客服專線",
                description = "整合 NCCC 信用卡授權專線、各大銀行客服與常見信貸保險外撥、三大電信、電商與物流客服",
                url = "$RAW_BASE/telemarketing-cs.json",
                enabled = true,
                priority = PRIORITY_TELEMARKETING_CS,
                defaultCategory = "BUSINESS",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_BANKS,
                name = "金管會全台銀行與金融機構",
                description = "銀行總行、各分行、保險與證券登記電話（4,300+ 筆，可防 +886 冒用）",
                url = "$RAW_BASE/banks.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "BANK",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_GOV_PUBLIC,
                name = "台灣郵局／警政／消防公部門",
                description = "中華郵政營業據點（郵務與儲匯）、警察分局聯繫窗口與消防應變單位（1,500+ 筆）",
                url = "$RAW_BASE/gov-public.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "GOVERNMENT",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_SCHOOLS,
                name = "教育部全台各級學校院校",
                description = "涵蓋全台大專校院、高中職、國中與國小官方聯絡電話（4,000+ 所學校）",
                url = "$RAW_BASE/schools.json",
                enabled = true,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "SCHOOL",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_MERCHANTS,
                name = "觀光署全台餐飲與旅宿商家",
                description = "約 20,000 筆全台餐廳、旅館與民宿聯絡電話，預設關閉，可依需求開啟",
                url = "$RAW_BASE/merchants.json",
                enabled = false,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "BUSINESS",
                isBuiltIn = true
            ),
            DataFeedSource(
                id = FEED_MEDICAL,
                name = "健保署全台醫療院所（醫院／診所／藥局）",
                description = "超過 33,000 筆全台健保特約醫療機構電話，預設關閉，可依需求手動開啟",
                url = "$RAW_BASE/medical.json",
                enabled = false,
                priority = PhoneEntryEntity.PRIORITY_OFFICIAL_FEED,
                defaultCategory = "MEDICAL",
                isBuiltIn = true
            )
        )

        /**
         * Merges newly introduced built-in feeds into a saved user feed list while
         * preserving existing toggle states, sync status, and custom user feeds.
         */
        fun mergeWithBuiltIns(saved: List<DataFeedSource>): List<DataFeedSource> {
            val savedById = saved.associateBy { it.id }
            val defaults = defaultBuiltInFeeds()
            val merged = mutableListOf<DataFeedSource>()

            for (def in defaults) {
                val existing = savedById[def.id]
                if (existing != null) {
                    merged.add(
                        def.copy(
                            enabled = existing.enabled,
                            lastSyncTime = existing.lastSyncTime,
                            lastSyncCount = existing.lastSyncCount,
                            lastSyncSuccess = existing.lastSyncSuccess,
                            lastSyncMessage = existing.lastSyncMessage
                        )
                    )
                } else {
                    merged.add(def)
                }
            }

            // Preserve all custom feeds added by the user
            saved.filter { !it.isBuiltIn }.forEach { merged.add(it) }
            return merged
        }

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
