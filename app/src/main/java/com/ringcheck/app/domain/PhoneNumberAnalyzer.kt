package com.ringcheck.app.domain

/**
 * Analyzes and normalizes incoming phone numbers with Taiwan-specific area codes,
 * NCC mobile carrier prefix attribution, international prefixes, spoofed "+886"
 * detection, and proactive high-risk prefix heuristics (070 VoIP, 0203/0204 premium,
 * high-risk international scam center codes).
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

    private val taiwanMobilePrefixes = mapOf(
        "0910" to "中華電信", "0911" to "中華電信", "0912" to "中華電信", "0919" to "中華電信",
        "0921" to "中華電信", "0928" to "中華電信", "0932" to "中華電信", "0933" to "中華電信",
        "0934" to "中華電信", "0937" to "中華電信", "0963" to "中華電信", "0965" to "中華電信",
        "0972" to "中華電信", "0975" to "中華電信", "0978" to "中華電信", "0988" to "中華電信",
        "0905" to "中華電信",
        "0914" to "台灣大哥大", "0918" to "台灣大哥大", "0920" to "台灣大哥大", "0922" to "台灣大哥大",
        "0923" to "台灣大哥大", "0924" to "台灣大哥大", "0929" to "台灣大哥大", "0931" to "台灣大哥大",
        "0935" to "台灣大哥大", "0939" to "台灣大哥大", "0952" to "台灣大哥大", "0953" to "台灣大哥大",
        "0956" to "台灣大哥大", "0958" to "台灣大哥大", "0960" to "台灣大哥大", "0961" to "台灣大哥大",
        "0970" to "台灣大哥大", "0971" to "台灣大哥大", "0979" to "台灣大哥大", "0983" to "台灣大哥大",
        "0987" to "台灣大哥大", "0908" to "台灣大哥大（原台灣之星）", "0909" to "台灣大哥大",
        "0986" to "台灣大哥大（原台灣之星）", "0989" to "台灣大哥大（原台灣之星）",
        "0913" to "遠傳電信", "0915" to "遠傳電信", "0916" to "遠傳電信", "0917" to "遠傳電信",
        "0925" to "遠傳電信", "0926" to "遠傳電信", "0927" to "遠傳電信", "0930" to "遠傳電信",
        "0936" to "遠傳電信", "0938" to "遠傳電信", "0954" to "遠傳電信", "0955" to "遠傳電信",
        "0966" to "遠傳電信", "0968" to "遠傳電信（原亞太）", "0973" to "遠傳電信",
        "0976" to "遠傳電信", "0977" to "遠傳電信（原亞太）", "0980" to "遠傳電信（原亞太）",
        "0981" to "遠傳電信", "0982" to "遠傳電信（原亞太）", "0985" to "遠傳電信（原亞太）",
        "0903" to "遠傳電信", "0906" to "遠傳電信（原亞太）", "0907" to "遠傳電信"
    )

    private val highRiskForeignCodes = setOf("855", "95", "856", "63", "86", "852", "853")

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

    fun cleanRaw(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }

    fun normalize(raw: String): String {
        val cleaned = cleanRaw(raw)
        if (cleaned.isEmpty()) return ""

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
                rest.startsWith("0") -> rest
                rest.startsWith("9") && rest.length == 9 -> "0$rest"
                rest.length in 7..9 && !rest.startsWith("1") -> "0$rest"
                else -> rest
            }
        }
        return normalizedPlus
    }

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

    fun detectTaiwanMobileCarrier(normalized: String): String? {
        if (!normalized.startsWith("09") || normalized.length != 10) return null
        return taiwanMobilePrefixes[normalized.substring(0, 4)]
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
                val region = detectTaiwanRegionAndType(normalized).first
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
            val carrier = detectTaiwanMobileCarrier(normalized)
            val carrierSuffix = if (carrier != null) "・原核配 $carrier" else ""
            return NumberAnalysis(
                rawNumber = raw,
                normalizedNumber = normalized,
                displayNumber = display,
                lookupKeys = lookupKeys,
                regionLabel = "台灣行動門號（+886$carrierSuffix）",
                numberTypeLabel = "台灣行動電話（+886）",
                isInternational = true,
                isSpoofedTaiwanFormat = false,
                heuristicWarning = "此來電帶有 +886 國際冠碼，若對方自稱客服或檢警請透過官方管道查證"
            )
        }

        val intlDigits = when {
            cleaned.startsWith("+") -> cleaned.drop(1)
            cleaned.startsWith("002") && cleaned.length > 6 -> cleaned.drop(3)
            cleaned.startsWith("009") && cleaned.length > 6 -> cleaned.drop(3)
            else -> null
        }

        if (intlDigits != null && !intlDigits.startsWith("886")) {
            val matchedEntry = countryCodes.entries.firstOrNull { intlDigits.startsWith(it.key) }
            val matchedCountry = matchedEntry?.value ?: "境外國際號碼"
            val isHighRiskCountry = matchedEntry != null && matchedEntry.key in highRiskForeignCodes
            val warning = if (isHighRiskCountry) {
                "此為常見境外詐騙高風險國碼來電（$matchedCountry），若無當地親友或業務往來請務必小心防詐"
            } else {
                "此為境外國際來電（$matchedCountry），若無海外親友或業務往來請謹慎接聽"
            }
            return NumberAnalysis(
                rawNumber = raw,
                normalizedNumber = normalized,
                displayNumber = display,
                lookupKeys = lookupKeys,
                regionLabel = matchedCountry,
                numberTypeLabel = "境外國際來電",
                isInternational = true,
                isHighRiskForeignCountry = isHighRiskCountry,
                heuristicWarning = warning
            )
        }

        val (region, type) = detectTaiwanRegionAndType(normalized)
        val isVoip070 = normalized.startsWith("070") && normalized.length >= 9
        val isPremium020 = (normalized.startsWith("0203") || normalized.startsWith("0204")) && normalized.length >= 8
        val domesticWarning = when {
            isVoip070 -> "070 為網路電話（VoIP）號段，常見於電銷外撥、企業總機或詐騙冒充客服，請留意來電身分"
            isPremium020 -> "0203／0204 為高額付費語音服務專線，切勿任意回撥以免產生高額電信費用"
            else -> null
        }

        return NumberAnalysis(
            rawNumber = raw,
            normalizedNumber = normalized,
            displayNumber = display,
            lookupKeys = lookupKeys,
            regionLabel = region,
            numberTypeLabel = type,
            isInternational = false,
            isVoip070 = isVoip070,
            isPremiumRate020 = isPremium020,
            heuristicWarning = domesticWarning
        )
    }

    private fun detectTaiwanRegionAndType(normalized: String): Pair<String, String> {
        return when {
            normalized.startsWith("09") && normalized.length == 10 -> {
                val carrier = detectTaiwanMobileCarrier(normalized)
                if (carrier != null) {
                    "台灣行動電話（原核配：$carrier，可能攜碼）" to "行動門號"
                } else {
                    "台灣行動電話" to "行動門號"
                }
            }
            normalized.startsWith("0800") || normalized.startsWith("0809") ->
                "台灣免付費專線" to "企業／客服免付費電話"
            normalized.startsWith("070") ->
                "台灣網路電話（070）" to "網路電話（VoIP）"
            normalized.startsWith("0203") || normalized.startsWith("0204") ->
                "台灣付費語音專線（020）" to "高額付費語音"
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
