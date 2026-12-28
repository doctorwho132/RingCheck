package com.ringcheck.app.data

import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OnlineLookupResponse(
    val label: String,
    val category: CallerCategory,
    val riskLevel: RiskLevel,
    val note: String = "",
    val reportCount: Int = 1
)

interface OnlineNumberLookup {
    suspend fun lookup(
        normalizedNumber: String,
        rawNumber: String,
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ): OnlineLookupResponse?
}

/**
 * Pluggable HTTP online lookup client supporting URL placeholders `{number}` (normalized)
 * and `{raw}` (original incoming string), optional auth header, and strict timeout.
 */
class HttpOnlineLookupClient(
    private val baseClient: OkHttpClient = OkHttpClient()
) : OnlineNumberLookup {

    override suspend fun lookup(
        normalizedNumber: String,
        rawNumber: String,
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ): OnlineLookupResponse? = withContext(Dispatchers.IO) {
        val template = urlTemplate.trim()
        if (template.isEmpty()) return@withContext null

        val encodedNormalized = URLEncoder.encode(normalizedNumber, "UTF-8")
        val encodedRaw = URLEncoder.encode(rawNumber, "UTF-8")
        val resolvedUrl = template
            .replace("{number}", encodedNormalized)
            .replace("{raw}", encodedRaw)

        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()

        val requestBuilder = Request.Builder()
            .url(resolvedUrl)
            .get()
            .header("Accept", "application/json")

        if (headerName.isNotBlank() && headerValue.isNotBlank()) {
            requestBuilder.header(headerName.trim(), headerValue.trim())
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isEmpty()) return@withContext null
                parseResponseJson(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseResponseJson(body: String): OnlineLookupResponse? {
        val root = try {
            JSONObject(body)
        } catch (_: Exception) {
            return null
        }

        val obj = root.optJSONObject("data") ?: root.optJSONObject("result") ?: root
        if (obj.has("found") && !obj.optBoolean("found", true)) {
            return null
        }

        val label = listOf("label", "name", "callerName", "tag", "title")
            .firstNotNullOfOrNull { key ->
                obj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
            } ?: return null

        val categoryStr = listOf("category", "type")
            .firstNotNullOfOrNull { key ->
                obj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
            }
        val category = CallerCategory.fromString(categoryStr)

        val riskStr = listOf("riskLevel", "risk", "level")
            .firstNotNullOfOrNull { key ->
                obj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
            }
        val risk = if (riskStr != null) RiskLevel.fromString(riskStr) else category.defaultRisk

        val note = listOf("note", "description", "detail", "reason")
            .firstNotNullOfOrNull { key ->
                obj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
            } ?: ""

        val reports = obj.optInt("reportCount", obj.optInt("reports", 1)).coerceAtLeast(1)

        return OnlineLookupResponse(
            label = label,
            category = category,
            riskLevel = risk,
            note = note,
            reportCount = reports
        )
    }
}
