package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel

/**
 * Provides an initial offline Taiwan seed dataset (official hotlines, banks, couriers,
 * plus clearly labeled demo scam/telemarketing entries for instant verification).
 */
object SeedDataProvider {

    fun defaultEntries(): List<PhoneEntryEntity> {
        val now = System.currentTimeMillis()
        val raw = listOf(
            // Official / Government / Public safety
            SeedRow("165", "內政部警政署 165 反詐騙專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "官方反詐騙諮詢專線", 999),
            SeedRow("110", "警政報案專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "緊急報案電話", 999),
            SeedRow("119", "消防救護專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "緊急救護火警專線", 999),
            SeedRow("1922", "疾管署防疫專線", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "衛生福利部疾病管制署", 300),
            SeedRow("1999", "市民熱線服務中心", CallerCategory.GOVERNMENT, RiskLevel.SAFE, "地方政府便民服務專線", 500),
            // Major Taiwan banks & telecoms
            SeedRow("0221821988", "玉山銀行客服中心", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服（請留意切勿依來電指示操作 ATM）", 420),
            SeedRow("0223831000", "國泰世華銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線", 380),
            SeedRow("0227458080", "中國信託銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線", 510),
            SeedRow("0226553355", "台新銀行客服中心", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線", 340),
            SeedRow("0287516665", "台北富邦銀行客服", CallerCategory.BANK, RiskLevel.SAFE, "銀行官方客服專線", 310),
            SeedRow("0800080123", "中華電信客服專線", CallerCategory.BUSINESS, RiskLevel.SAFE, "電信官方免付費客服", 600),
            // Delivery & logistics
            SeedRow("024128888", "黑貓宅急便客服", CallerCategory.DELIVERY, RiskLevel.SAFE, "宅配物流聯絡中心", 290),
            SeedRow("024128866", "新竹物流客服", CallerCategory.DELIVERY, RiskLevel.SAFE, "貨運物流客服中心", 210),
            // Clearly marked demo scam / telemarketing numbers for built-in testing
            SeedRow("0900000165", "疑似假投資群組詐騙（示範）", CallerCategory.SCAM, RiskLevel.HIGH, "多位用戶回報冒充股市老師邀約加入 LINE 群組", 87),
            SeedRow("0987654321", "疑似解除分期付款詐騙（示範）", CallerCategory.SCAM, RiskLevel.HIGH, "冒充網購平台客服聲稱重複扣款，要求操作網銀", 142),
            SeedRow("0221234567", "信用貸款與保險推銷（示範）", CallerCategory.TELEMARKETING, RiskLevel.MEDIUM, "常見金融信貸電銷話術，無需求可略過", 53),
            SeedRow("0277001234", "生技保健食品電話行銷（示範）", CallerCategory.TELEMARKETING, RiskLevel.MEDIUM, "推銷會員優惠方案與保健品", 29),
            SeedRow("0422009999", "疑似假冒檢警監管帳戶（示範）", CallerCategory.SCAM, RiskLevel.HIGH, "聲稱身分遭冒用涉洗錢案件，切勿提供個資或轉帳", 64)
        )

        return raw.map { row ->
            PhoneEntryEntity(
                normalizedNumber = PhoneNumberAnalyzer.normalize(row.number),
                rawNumber = row.number,
                label = row.label,
                category = row.category.name,
                riskLevel = row.risk.name,
                source = DataSourceType.SEED.name,
                note = row.note,
                reportCount = row.reports,
                updatedAt = now
            )
        }
    }

    private data class SeedRow(
        val number: String,
        val label: String,
        val category: CallerCategory,
        val risk: RiskLevel,
        val note: String,
        val reports: Int
    )
}
