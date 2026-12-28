package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryDao
import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Orchestrates fast (<5ms indexed) local database + proactive heuristic identification,
 * followed by optional parallel online API lookup with automatic caching.
 */
class CallerLookupEngine(
    private val phoneEntryDao: PhoneEntryDao,
    private val onlineLookup: OnlineNumberLookup
) {

    suspend fun lookupLocalImmediate(
        rawNumber: String?,
        settings: AppSettings,
        isRestrictedPresentation: Boolean = false
    ): LookupResult {
        val analysis = PhoneNumberAnalyzer.analyze(rawNumber, isRestrictedPresentation)

        if (analysis.isHidden) {
            return LookupResult(
                rawNumber = analysis.rawNumber,
                normalizedNumber = analysis.normalizedNumber,
                displayNumber = analysis.displayNumber,
                label = "未顯示號碼",
                category = CallerCategory.HIDDEN_NUMBER,
                riskLevel = RiskLevel.CAUTION,
                source = DataSourceType.HEURISTIC,
                regionInfo = analysis.regionLabel,
                detailNote = analysis.heuristicWarning.orEmpty()
            )
        }

        val dbMatch = if (analysis.lookupKeys.isNotEmpty()) {
            phoneEntryDao.findByKeys(analysis.lookupKeys)
        } else {
            null
        }

        if (dbMatch != null) {
            val dbCategory = CallerCategory.fromString(dbMatch.category)
            val dbRisk = RiskLevel.fromString(dbMatch.riskLevel)
            val dbSource = DataSourceType.fromString(dbMatch.source)

            if (settings.warnSuspiciousForeign && analysis.isSpoofedTaiwanFormat && dbRisk == RiskLevel.SAFE) {
                return LookupResult(
                    rawNumber = analysis.rawNumber,
                    normalizedNumber = analysis.normalizedNumber,
                    displayNumber = analysis.displayNumber,
                    label = "疑似冒用「${dbMatch.label}」",
                    category = CallerCategory.SUSPICIOUS_FOREIGN,
                    riskLevel = RiskLevel.HIGH,
                    source = DataSourceType.HEURISTIC,
                    regionInfo = analysis.regionLabel,
                    detailNote = "此號碼與「${dbMatch.label}」相同，但帶有異常 +886 境外變造格式，極可能為詐騙冒用！",
                    reportCount = dbMatch.reportCount
                )
            }

            val combinedNote = buildString {
                if (dbMatch.note.isNotBlank()) append(dbMatch.note)
                if (settings.warnSuspiciousForeign && analysis.isSpoofedTaiwanFormat && !dbMatch.note.contains("+886")) {
                    if (isNotEmpty()) append("\n")
                    append("⚠ 偵測到異常 +886 境外來電格式")
                }
            }

            return LookupResult(
                rawNumber = analysis.rawNumber,
                normalizedNumber = analysis.normalizedNumber,
                displayNumber = analysis.displayNumber,
                label = dbMatch.label,
                category = dbCategory,
                riskLevel = dbRisk,
                source = dbSource,
                regionInfo = analysis.regionLabel,
                detailNote = combinedNote,
                reportCount = dbMatch.reportCount
            )
        }

        val willCheckOnline = shouldQueryOnline(analysis.isHidden, settings)

        // 1. Spoofed +886 or international call heuristics
        if (settings.warnSuspiciousForeign && (analysis.isSpoofedTaiwanFormat || analysis.isInternational)) {
            val isElevatedHigh = analysis.isSpoofedTaiwanFormat ||
                (settings.warnHighRiskPrefixes && analysis.isHighRiskForeignCountry)
            val risk = if (isElevatedHigh) RiskLevel.HIGH else RiskLevel.CAUTION
            val label = when {
                analysis.isSpoofedTaiwanFormat -> "疑似境外變造 +886 來電"
                settings.warnHighRiskPrefixes && analysis.isHighRiskForeignCountry -> "高風險境外國際來電"
                else -> "境外國際來電"
            }
            return LookupResult(
                rawNumber = analysis.rawNumber,
                normalizedNumber = analysis.normalizedNumber,
                displayNumber = analysis.displayNumber,
                label = label,
                category = CallerCategory.SUSPICIOUS_FOREIGN,
                riskLevel = risk,
                source = DataSourceType.HEURISTIC,
                regionInfo = analysis.regionLabel,
                detailNote = analysis.heuristicWarning.orEmpty(),
                isOnlineChecking = willCheckOnline
            )
        }

        // 2. Proactive domestic high-risk prefix alerts (070 VoIP / 0203 & 0204 premium rate)
        if (settings.warnHighRiskPrefixes && (analysis.isVoip070 || analysis.isPremiumRate020)) {
            val label = if (analysis.isVoip070) {
                "070 網路電話（VoIP）提醒"
            } else {
                "高額付費語音專線（020）提醒"
            }
            return LookupResult(
                rawNumber = analysis.rawNumber,
                normalizedNumber = analysis.normalizedNumber,
                displayNumber = analysis.displayNumber,
                label = label,
                category = CallerCategory.TELEMARKETING,
                riskLevel = RiskLevel.CAUTION,
                source = DataSourceType.HEURISTIC,
                regionInfo = analysis.regionLabel,
                detailNote = analysis.heuristicWarning.orEmpty(),
                isOnlineChecking = willCheckOnline
            )
        }

        return LookupResult(
            rawNumber = analysis.rawNumber,
            normalizedNumber = analysis.normalizedNumber,
            displayNumber = analysis.displayNumber,
            label = "陌生號碼（目前無通報紀錄）",
            category = CallerCategory.UNKNOWN,
            riskLevel = RiskLevel.UNKNOWN,
            source = DataSourceType.HEURISTIC,
            regionInfo = "${analysis.regionLabel}・${analysis.numberTypeLabel}",
            detailNote = "資料庫尚無此號碼回報紀錄，可於紀錄或查號頁一鍵網頁反查",
            isOnlineChecking = willCheckOnline
        )
    }

    fun lookupFlow(
        rawNumber: String?,
        settings: AppSettings,
        isRestrictedPresentation: Boolean = false
    ): Flow<LookupResult> = flow {
        val localResult = lookupLocalImmediate(rawNumber, settings, isRestrictedPresentation)
        emit(localResult)

        if (!localResult.isOnlineChecking) return@flow

        val onlineResponse = onlineLookup.lookup(
            normalizedNumber = localResult.normalizedNumber,
            rawNumber = localResult.rawNumber,
            urlTemplate = settings.onlineApiUrlTemplate,
            headerName = settings.onlineApiHeaderName,
            headerValue = settings.onlineApiHeaderValue,
            timeoutMs = settings.onlineApiTimeoutMs
        )

        if (onlineResponse != null) {
            phoneEntryDao.upsert(
                PhoneEntryEntity(
                    normalizedNumber = localResult.normalizedNumber,
                    feedId = PhoneEntryEntity.FEED_ONLINE_CACHE,
                    rawNumber = localResult.rawNumber,
                    label = onlineResponse.label,
                    category = onlineResponse.category.name,
                    riskLevel = onlineResponse.riskLevel.name,
                    source = DataSourceType.ONLINE_CACHE.name,
                    priority = PhoneEntryEntity.PRIORITY_ONLINE_CACHE,
                    note = onlineResponse.note,
                    reportCount = onlineResponse.reportCount,
                    updatedAt = System.currentTimeMillis()
                )
            )
            emit(
                localResult.copy(
                    label = onlineResponse.label,
                    category = onlineResponse.category,
                    riskLevel = onlineResponse.riskLevel,
                    source = DataSourceType.ONLINE_API,
                    detailNote = onlineResponse.note,
                    reportCount = onlineResponse.reportCount,
                    isOnlineChecking = false
                )
            )
        } else {
            emit(localResult.copy(isOnlineChecking = false))
        }
    }

    private fun shouldQueryOnline(isHidden: Boolean, settings: AppSettings): Boolean {
        return !isHidden &&
            settings.onlineApiEnabled &&
            settings.onlineApiUrlTemplate.isNotBlank()
    }
}
