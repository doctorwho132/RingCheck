package com.ringcheck.app.domain

/**
 * Analyzes and normalizes incoming phone numbers with Taiwan-specific area code,
 * carrier type, international prefix, and spoofed "+886" heuristic detection.
 */
object PhoneNumberAnalyzer {

    private val taiwanAreaCodes = linkedMapOf(
        "0836" to "台灣市話（馬祖）",
        "037" to "台灣市話（苗栗）",
        "049" to "台灣市話（南投）",
        "082" to "台灣市話（金門）",
        "089" to "台灣市話（台東）",
        "02" to "台灣市話（台北／新北／基隆）",
        "03" to "台灣市話（桃園／新竹／宜蘭／花蓮）",
        "04" to "台灣市話（台中／彰化）",
        "05" to "台灣市話（雲林／嘉義）",
        "06" to "台灣市話（台南／澎湖）",
        "07" to "台灣市話（高雄）",
        "08" to "台灣市話（屏東）"
    )

    private val countryCodes = linkedMapOf(
        "886" to "台灣（+886）",
        "852" to "香港（+852）",
        "853" to "澳門（+853）",
        "855" to "柬埔寨（+855）",
        "856" to "寮國（+856）",
        "880" to "孟加拉（+880）",
        "86" to "中國大陸（+86）",
        "81" to "日本（+81）",
        "82" to "韓國（+82）",
        "84" to "越南（+84）",
        "60" to "馬來西亞（+60）",
        "61" to "澳洲（+61）",
        "62" to "印尼（+62）",
        "63" to "菲律賓（+63）",
        "65" to "新加坡（+65）",
        "66" to "泰國（+66）",
        "95" to "緬甸（+95）",
        "44" to "英國（+44）",
        "1" to "美國／加拿大（+1）"
    )

    fun isHiddenNumber(rawNumber: String?, isRestrictedPresentation: Boolean = false): Boolean {
        if (isRestrictedPresentation) return true
        val trimmed = rawNumber?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase()
        return lower in setOf("unknown", "private", "restricted", "anonymous", "payphone", "-1", "-2", "-3")
    }

    /**
     * Strips formatting characters while preserving a single leading '+'.
     */
    fun cleanRaw(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }

    /**
     * Normalizes a number into a canonical local Taiwan format when possible
     * (e.g. "+886912345678" -> "0912345678", "+886223456789" -> "0223456789"),
     * keeping international numbers prefixed with '+'.
     */
    fun normalize(raw: String): String {
        val cleaned = cleanRaw(raw)
        if (cleaned.isEmpty()) return ""

        // Handle international dialing prefix 002 / 009 from Taiwan
        val normalizedPlus = when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("002") && cleaned.length > 6 -> "+${cleaned.drop(3)}"
            cleaned.startsWith("009") && cleaned.length > 6 -> "+${cleaned.drop(3)}"
            cleaned.startsWith("886") && cleaned.length >= 11 -> "+$cleaned"
            else -> cleaned
        }

        if (normalizedPlus.startsWith("+886")) {
            val rest = normalizedPlus.drop(4)
            return when {
                rest.isEmpty() -> normalizedPlus
                rest.startsWith("0") -> rest // e.g. +88609... -> 09...
                rest.startsWith("9") && rest.length == 9 -> "0$rest"
                rest.length in 7..9 && !rest.startsWith("1") -> "0$rest"
                else -> rest
            }
        }
        return normalizedPlus
    }

    /**
     * Returns all candidate lookup keys (exact cleaned, canonical normalized, E.164 Taiwan variant)
     * so records stored in either local or +886 format match reliably.
     */
    fun buildLookupKeys(raw: String): List<String> {
        val cleaned = cleanRaw(raw)
        val normalized = normalize(raw)
        val keys = linkedSetOf<String>()
        if (cleaned.isNotEmpty()) keys.add(cleaned)
        if (normalized.isNotEmpty()) keys.add(normalized)
        if (normalized.startsWith("0") && normalized.length in 8..10) {
            keys.add("+886${normalized.drop(1)}")
        }
        return keys.toList()
    }

    fun analyze(rawNumber: String?, isRestrictedPresentation: Boolean = false): NumberAnalysis {
        if (isHiddenNumber(rawNumber, isRestrictedPresentation)) {
            return NumberAnalysis(
                rawNumber = rawNumber.orEmpty(),
                normalizedNumber = "HIDDEN",
                displayNumber = "未顯示號碼",
                lookupKeys = emptyList(),
                regionLabel = "隱藏來電顯示",
                numberTypeLabel = "私人／未顯示號碼",
                isHidden = true,
                heuristicWarning = "來電未顯示號碼，無法驗證來源，接聽請留意個資安全"
            )
        }

        val raw = rawNumber!!.trim()
        val cleaned = cleanRaw(raw)
        val normalized = normalize(raw)
        val lookupKeys = buildLookupKeys(raw)
        val display = formatForDisplay(cleaned, normalized)

        // Check Taiwan spoofed "+886" patterns (165 anti-fraud guideline):
        // 1. "+8860..." (domestic leading 0 shouldn't appear after +886)
        // 2. "+886" followed by landline or short official number (e.g. +8862..., +886165)
        val isPlus886 = cleaned.startsWith("+886") || cleaned.startsWith("002886") || cleaned.startsWith("009886")
        val after886 = when {
            cleaned.startsWith("+886") -> cleaned.drop(4)
            cleaned.startsWith("002886") || cleaned.startsWith("009886") -> cleaned.drop(6)
            else -> ""
        }

        if (isPlus886) {
            val isSpoofedZero = after886.startsWith("0")
            val isSpoofedLandlineOrShort = !after886.startsWith("9") && after886.isNotEmpty()
            if (isSpoofedZero || isSpoofedLandlineOrShort) {
                val region = detectTaiwanLocalRegion(normalized)
                return NumberAnalysis(
                    rawNumber = raw,
                    normalizedNumber = normalized,
                    displayNumber = display,
                    lookupKeys = lookupKeys,
                    regionLabel = "境外轉接・$region",
                    numberTypeLabel = "疑似境外變造 +886 號碼",
                    isInternational = true,
                    isSpoofedTaiwanFormat = true,
                    heuristicWarning = "偵測到異常 +886 境外來電格式（常見於假冒公家機關、銀行或網購客服詐騙），請務必提高警覺"
                )
            }
            // +8869xxxxxxxx mobile roaming / gateway
            return NumberAnalysis(
                rawNumber = raw,
                normalizedNumber = normalized,
                displayNumber = display,
                lookupKeys = lookupKeys,
                regionLabel = "台灣行動門號（經 +886 國際格式）",
                numberTypeLabel = "台灣行動電話（+886）",
                isInternational = true,
                isSpoofedTaiwanFormat = false,
                heuristicWarning = "此來電帶有 +886 國際冠碼，若對方自稱客服或檢警請透過官方管道查證"
            )
        }

        // Check non-Taiwan international numbers (+XX or 002/009)
        val intlDigits = when {
            cleaned.startsWith("+") -> cleaned.drop(1)
            cleaned.startsWith("002") && cleaned.length > 6 -> cleaned.drop(3)
            cleaned.startsWith("009") && cleaned.length > 6 -> cleaned.drop(3)
            else -> null
        }

        if (intlDigits != null && !intlDigits.startsWith("886")) {
            val matchedCountry = countryCodes.entries.firstOrNull { intlDigits.startsWith(it.key) }?.value
                ?: "境外國際號碼"
            return NumberAnalysis(
                rawNumber = raw,
                normalizedNumber = normalized,
                displayNumber = display,
                lookupKeys = lookupKeys,
                regionLabel = matchedCountry,
                numberTypeLabel = "境外國際來電",
                isInternational = true,
                heuristicWarning = "此為境外國際來電（$matchedCountry），若無海外親友或業務往來請謹慎接聽"
            )
        }

        // Domestic Taiwan analysis
        val (region, type) = detectTaiwanRegionAndType(normalized)
        return NumberAnalysis(
            rawNumber = raw,
            normalizedNumber = normalized,
            displayNumber = display,
            lookupKeys = lookupKeys,
            regionLabel = region,
            numberTypeLabel = type,
            isInternational = false
        )
    }

    private fun detectTaiwanLocalRegion(normalized: String): String {
        return detectTaiwanRegionAndType(normalized).first
    }

    private fun detectTaiwanRegionAndType(normalized: String): Pair<String, String> {
        return when {
            normalized.startsWith("09") && normalized.length == 10 ->
                "台灣行動電話" to "行動門號"
            normalized.startsWith("0800") || normalized.startsWith("0809") ->
                "台灣免付費專線" to "企業／客服免付費電話"
            normalized.startsWith("070") ->
                "台灣網路電話（070）" to "網路電話（VoIP）"
            normalized.startsWith("020") || normalized.startsWith("050") ->
                "台灣付費／企業專線" to "商業服務專線"
            normalized.length in 3..5 ->
                "台灣簡碼服務" to "官方／電信簡碼"
            else -> {
                val matched = taiwanAreaCodes.entries.firstOrNull { normalized.startsWith(it.key) }
                if (matched != null) {
                    matched.value to "市內電話"
                } else {
                    "台灣一般門號" to "未知類型"
                }
            }
        }
    }

    private fun formatForDisplay(cleaned: String, normalized: String): String {
        if (cleaned.startsWith("+")) return cleaned
        return when {
            normalized.startsWith("09") && normalized.length == 10 ->
                "${normalized.substring(0, 4)}-${normalized.substring(4, 7)}-${normalized.substring(7)}"
            normalized.startsWith("02") && normalized.length == 10 ->
                "02-${normalized.substring(2, 6)}-${normalized.substring(6)}"
            (normalized.startsWith("03") || normalized.startsWith("04") ||
                normalized.startsWith("05") || normalized.startsWith("06") ||
                normalized.startsWith("07") || normalized.startsWith("08")) && normalized.length in 9..10 ->
                "${normalized.substring(0, 2)}-${normalized.substring(2)}"
            else -> normalized.ifEmpty { cleaned }
        }
    }
}
