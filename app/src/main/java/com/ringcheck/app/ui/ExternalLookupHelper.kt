package com.ringcheck.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel
import java.net.URLEncoder

/**
 * Launches external browser reverse-lookup queries (Google Search / Tellows Taiwan)
 * and pre-filled GitHub Issue submissions for the RingCheck community spam database.
 */
object ExternalLookupHelper {

    private const val GITHUB_ISSUES_NEW_URL = "https://github.com/doctorwho132/RingCheck/issues/new"

    fun openGoogleSearch(context: Context, rawNumber: String) {
        val clean = PhoneNumberAnalyzer.normalize(rawNumber).ifBlank { rawNumber.trim() }
        if (clean.isBlank() || clean == "HIDDEN") return
        val encoded = URLEncoder.encode("\"$clean\"", "UTF-8")
        openUrl(context, "https://www.google.com/search?q=$encoded")
    }

    fun openTellowsTaiwan(context: Context, rawNumber: String) {
        val clean = PhoneNumberAnalyzer.normalize(rawNumber).ifBlank { rawNumber.trim() }
        if (clean.isBlank() || clean == "HIDDEN") return
        val encoded = URLEncoder.encode(clean, "UTF-8")
        openUrl(context, "https://tw.tellows.net/num/$encoded")
    }

    fun openCommunityReport(
        context: Context,
        rawNumber: String,
        label: String = "",
        category: CallerCategory = CallerCategory.SCAM,
        riskLevel: RiskLevel = RiskLevel.HIGH,
        note: String = ""
    ) {
        val clean = PhoneNumberAnalyzer.normalize(rawNumber).ifBlank { rawNumber.trim() }
        if (clean.isBlank() || clean == "HIDDEN") return

        val title = URLEncoder.encode("[號碼回報] $clean ${label.ifBlank { category.displayName }}", "UTF-8")
        val bodyText = buildString {
            appendLine("請確認以下回報欄位（倉庫管理員加上 `approved` 標籤後將自動收錄至 `data/community-spam.json`）：")
            appendLine()
            appendLine("- phone: $clean")
            appendLine("- label: ${label.ifBlank { "請填寫顯示名稱（如：信貸推銷／假冒客服）" }}")
            appendLine("- category: ${category.name}")
            appendLine("- riskLevel: ${riskLevel.name}")
            appendLine("- note: ${note.ifBlank { "請簡述來電內容或情境" }}")
        }
        val body = URLEncoder.encode(bodyText, "UTF-8")
        openUrl(context, "$GITHUB_ISSUES_NEW_URL?title=$title&body=$body")
    }

    private fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // No browser installed
        }
    }
}
