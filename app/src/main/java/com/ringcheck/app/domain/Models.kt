package com.ringcheck.app.domain

enum class RiskLevel(val displayName: String, val priority: Int) {
    HIGH("高風險・疑似詐騙", 4),
    MEDIUM("推銷・廣告提醒", 3),
    CAUTION("異常・需留意", 2),
    SAFE("可信機構・商家", 1),
    UNKNOWN("未知陌生號碼", 0);

    companion object {
        fun fromString(value: String?): RiskLevel {
            if (value.isNullOrBlank()) return UNKNOWN
            return when (value.trim().uppercase()) {
                "HIGH", "SCAM", "FRAUD", "DANGER", "高風險", "詐騙" -> HIGH
                "MEDIUM", "SPAM", "AD", "TELEMARKETING", "推銷", "廣告" -> MEDIUM
                "CAUTION", "WARNING", "SUSPICIOUS", "警戒", "注意" -> CAUTION
                "SAFE", "VERIFIED", "TRUSTED", "低風險", "可信", "安全" -> SAFE
                else -> UNKNOWN
            }
        }
    }
}

enum class CallerCategory(val displayName: String, val defaultRisk: RiskLevel) {
    SCAM("疑似詐騙", RiskLevel.HIGH),
    TELEMARKETING("推銷廣告", RiskLevel.MEDIUM),
    SUSPICIOUS_FOREIGN("境外／變造警示", RiskLevel.CAUTION),
    HIDDEN_NUMBER("未顯示號碼", RiskLevel.CAUTION),
    BANK("銀行金融", RiskLevel.SAFE),
    GOVERNMENT("政府機關", RiskLevel.SAFE),
    SCHOOL("學校院校", RiskLevel.SAFE),
    MEDICAL("醫療院所", RiskLevel.SAFE),
    DELIVERY("物流外送", RiskLevel.SAFE),
    BUSINESS("商家客服", RiskLevel.SAFE),
    USER_TAG("自訂標記", RiskLevel.UNKNOWN),
    UNKNOWN("陌生號碼", RiskLevel.UNKNOWN);

    companion object {
        fun fromString(value: String?): CallerCategory {
            if (value.isNullOrBlank()) return UNKNOWN
            val v = value.trim().uppercase()
            return when {
                v.contains("SCAM") || v.contains("FRAUD") || v.contains("詐騙") || v.contains("釣魚") -> SCAM
                v.contains("TELE") || v.contains("SPAM") || v.contains("AD") || v.contains("推銷") || v.contains("貸款") || v.contains("廣告") -> TELEMARKETING
                v.contains("FOREIGN") || v.contains("SPOOF") || v.contains("境外") || v.contains("變造") -> SUSPICIOUS_FOREIGN
                v.contains("HIDDEN") || v.contains("PRIVATE") || v.contains("未顯示") -> HIDDEN_NUMBER
                v.contains("BANK") || v.contains("銀行") || v.contains("金融") || v.contains("證券") || v.contains("保險") -> BANK
                v.contains("SCHOOL") || v.contains("UNIV") || v.contains("EDU") || v.contains("大學") || v.contains("學院") || v.contains("高中") || v.contains("國中") || v.contains("國小") || v.contains("學校") -> SCHOOL
                v.contains("MED") || v.contains("HOSP") || v.contains("CLINIC") || v.contains("醫院") || v.contains("診所") || v.contains("藥局") || v.contains("醫療") -> MEDICAL
                v.contains("GOV") || v.contains("政府") || v.contains("警") || v.contains("郵") || v.contains("消防") || v.contains("機關") -> GOVERNMENT
                v.contains("DELIV") || v.contains("物流") || v.contains("外送") || v.contains("快遞") -> DELIVERY
                v.contains("BIZ") || v.contains("BUSINESS") || v.contains("MERCHANT") || v.contains("商家") || v.contains("餐飲") || v.contains("旅宿") || v.contains("客服") -> BUSINESS
                v.contains("USER") || v.contains("自訂") -> USER_TAG
                else -> UNKNOWN
            }
        }
    }
}

enum class DataSourceType(val displayName: String) {
    USER_TAG("本機自訂標記"),
    OPEN_DATA("公開開放資料庫"),
    SEED("內建官方資料庫"),
    ONLINE_API("線上 API 查詢"),
    ONLINE_CACHE("線上查詢快取"),
    HEURISTIC("號碼特徵分析");

    companion object {
        fun fromString(value: String?): DataSourceType {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: HEURISTIC
        }
    }
}

data class NumberAnalysis(
    val rawNumber: String,
    val normalizedNumber: String,
    val displayNumber: String,
    val lookupKeys: List<String>,
    val regionLabel: String,
    val numberTypeLabel: String,
    val isHidden: Boolean = false,
    val isInternational: Boolean = false,
    val isSpoofedTaiwanFormat: Boolean = false,
    val isHighRiskForeignCountry: Boolean = false,
    val isVoip070: Boolean = false,
    val isPremiumRate020: Boolean = false,
    val heuristicWarning: String? = null
)

data class LookupResult(
    val rawNumber: String,
    val normalizedNumber: String,
    val displayNumber: String,
    val label: String,
    val category: CallerCategory,
    val riskLevel: RiskLevel,
    val source: DataSourceType,
    val regionInfo: String,
    val detailNote: String = "",
    val reportCount: Int = 0,
    val isOnlineChecking: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
