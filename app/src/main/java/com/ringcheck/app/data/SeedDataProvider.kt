package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel

/**
 * Provides clean built-in official Taiwan hotlines, major banks, telecoms, and couriers
 * so the app has verified baseline identification immediately on first launch (zero fake demo numbers).
 */
object SeedDataProvider {

    fun defaultEntries(): List<PhoneEntryEntity> {
        val now = System.currentTimeMillis()
        val raw = listOf(
            // Official / Government / Public safety
            SeedRow("165", "內政部警政署 165 反詐騙專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "官方反詐騙諮詢專線"),
            SeedRow("110", "警政報案專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "緊急報案電話"),
            SeedRow("119", "消防救護專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "緊急救護火警專線"),
            SeedRow("113", "衛福部 113 保護專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "24 小時保護服務專線"),
            SeedRow("1922", "疾管署防疫專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "衛生福利部疾病管制署"),
            SeedRow("1955", "勞動部 1955 諮詢專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "勞工諮詢申訴專線"),
            SeedRow("1966", "長照服務專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "衛福部長照服務專線"),
            SeedRow("1999", "市民熱線服務中心", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "地方政府便民服務專線"),
            // Major Taiwan banks
            SeedRow("0221821988", "玉山銀行客服中心", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服（切勿依來電指示操作 ATM）"),
            SeedRow("0223831000", "國泰世華銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線"),
            SeedRow("0227458080", "中國信託銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線"),
            SeedRow("0226553355", "台新銀行客服中心", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線"),
            SeedRow("0287516665", "台北富邦銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線"),
            SeedRow("0223493456", "臺灣銀行總行", CallerCategory.BANK, RiskLevel.SAFE, "官方銀行電話"),
            SeedRow("0800025168", "臺灣銀行客服專線", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方免付費客服"),
            SeedRow("0800700365", "中華郵政客服專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "中華郵政 24 小時顧客服務專線"),
            // Telecoms & logistics
            SeedRow("0800080123", "中華電信客服專線", CallerCategory.BUSINESS, RiskLevel.SAFE, "電信官方免付費客服"),
            SeedRow("0809000852", "台灣大哥大客服專線", CallerCategory.BUSINESS, RiskLevel.SAFE, "電信官方客服"),
            SeedRow("0800058885", "遠傳電信客服專線", CallerCategory.BUSINESS, RiskLevel.SAFE, "電信官方客服"),
            SeedRow("024128888", "黑貓宅急便客服", CallerCategory.DELIVERY, RiskLevel.SAFE, "宅配物流聯絡中心"),
            SeedRow("024128866", "新竹物流客服", CallerCategory.DELIVERY, RiskLevel.SAFE, "貨運物流客服中心")
        )

        return raw.map { row ->
            PhoneEntryEntity(
                normalizedNumber = PhoneNumberAnalyzer.normalize(row.number),
                feedId = PhoneEntryEntity.FEED_SEED,
                rawNumber = row.number,
                label = row.label,
                category = row.category.name,
                riskLevel = row.risk.name,
                source = DataSourceType.SEED.name,
                priority = PhoneEntryEntity.PRIORITY_SEED,
                note = row.note,
                reportCount = 1,
                updatedAt = now
            )
        }
    }

    private data class SeedRow(
        val number: String,
        val label: String,
        val category: CallerCategory,
        val risk: RiskLevel,
        val note: String
    )
}
