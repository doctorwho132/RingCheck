package com.ringcheck.app.data

import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel
import org.json.JSONArray
import org.json.JSONObject

/**
 * Parses both compact RingCheck JSON (`p`, `l`, `c`, `r`, `n`) and standard JSON/CSV
 * open-data feeds as well as user import/export files.
 */
object FeedParser {

    fun parseAuto(
        content: String,
        defaultSource: DataSourceType = DataSourceType.OPEN_DATA,
        feedId: String = PhoneEntryEntity.FEED_USER,
        priority: Int = PhoneEntryEntity.PRIORITY_CUSTOM_FEED,
        defaultCategory: CallerCategory? = null
    ): List<PhoneEntryEntity> {
        val trimmed = content.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseJson(trimmed, defaultSource, feedId, priority, defaultCategory)
        } else {
            parseCsv(trimmed, defaultSource, feedId, priority, defaultCategory)
        }
    }

    fun parseJson(
        jsonText: String,
        defaultSource: DataSourceType = DataSourceType.OPEN_DATA,
        feedId: String = PhoneEntryEntity.FEED_USER,
        priority: Int = PhoneEntryEntity.PRIORITY_CUSTOM_FEED,
        defaultCategory: CallerCategory? = null
    ): List<PhoneEntryEntity> {
        val trimmed = jsonText.trim().removePrefix("\uFEFF")
        val array: JSONArray = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                extractRecordsArray(root) ?: return emptyList()
            }
            else -> return emptyList()
        }

        val now = System.currentTimeMillis()
        val results = LinkedHashMap<String, PhoneEntryEntity>()

        for (i in 0 until array.length()) {
            val item = array.opt(i)
            when (item) {
                is JSONObject -> {
                    val entity = parseJsonObject(item, defaultSource, feedId, priority, defaultCategory, now)
                    if (entity != null) {
                        results[entity.normalizedNumber] = entity
                    }
                }
                is String -> {
                    val normalized = PhoneNumberAnalyzer.normalize(item)
                    if (normalized.length >= 3) {
                        val cat = defaultCategory ?: CallerCategory.SCAM
                        results[normalized] = PhoneEntryEntity(
                            normalizedNumber = normalized,
                            feedId = feedId,
                            rawNumber = item.trim(),
                            label = "公開通報號碼",
                            category = cat.name,
                            riskLevel = cat.defaultRisk.name,
                            source = defaultSource.name,
                            priority = priority,
                            note = "",
                            reportCount = 1,
                            updatedAt = now
                        )
                    }
                }
            }
        }
        return results.values.toList()
    }

    private fun extractRecordsArray(root: JSONObject): JSONArray? {
        val resultObj = root.optJSONObject("result")
        if (resultObj != null) {
            resultObj.optJSONArray("records")?.let { return it }
            resultObj.optJSONArray("data")?.let { return it }
        }
        for (key in listOf("records", "data", "items", "numbers", "entries", "list")) {
            root.optJSONArray(key)?.let { return it }
        }
        return null
    }

    private fun parseJsonObject(
        obj: JSONObject,
        defaultSource: DataSourceType,
        feedId: String,
        priority: Int,
        defaultCategory: CallerCategory?,
        now: Long
    ): PhoneEntryEntity? {
        val rawPhone = firstNonBlank(
            obj,
            "p", "phone", "number", "phoneNumber", "phone_number", "tel", "normalizedNumber", "rawNumber",
            "電話", "電話號碼", "詐騙電話", "通報電話", "號碼"
        ) ?: return null

        val normalized = PhoneNumberAnalyzer.normalize(rawPhone)
        if (normalized.length < 3) return null

        val label = firstNonBlank(
            obj,
            "l", "label", "name", "title", "tag", "description", "callerName",
            "機構名稱", "醫事機構名稱", "局名", "名稱", "標籤", "商家名稱", "類別", "詐騙類型", "說明"
        ) ?: "公開登錄號碼"

        val categoryStr = firstNonBlank(obj, "c", "category", "type", "分類", "類型")
        val category = when {
            categoryStr != null -> CallerCategory.fromString(categoryStr)
            defaultCategory != null -> defaultCategory
            else -> inferCategoryFromLabel(label)
        }

        val riskStr = firstNonBlank(obj, "r", "riskLevel", "risk", "level", "風險", "風險等級")
        val risk = if (riskStr != null) {
            RiskLevel.fromString(riskStr)
        } else {
            if (category == CallerCategory.UNKNOWN) RiskLevel.HIGH else category.defaultRisk
        }

        val note = firstNonBlank(obj, "n", "note", "detail", "remark", "reason", "地址", "機構地址", "備註", "內容") ?: ""
        val reports = obj.optInt("reportCount", obj.optInt("reports", obj.optInt("count", 1))).coerceAtLeast(1)

        return PhoneEntryEntity(
            normalizedNumber = normalized,
            feedId = feedId,
            rawNumber = rawPhone.trim(),
            label = label.trim(),
            category = category.name,
            riskLevel = risk.name,
            source = defaultSource.name,
            priority = priority,
            note = note.trim(),
            reportCount = reports,
            updatedAt = now
        )
    }

    fun parseCsv(
        csvText: String,
        defaultSource: DataSourceType = DataSourceType.OPEN_DATA,
        feedId: String = PhoneEntryEntity.FEED_USER,
        priority: Int = PhoneEntryEntity.PRIORITY_CUSTOM_FEED,
        defaultCategory: CallerCategory? = null
    ): List<PhoneEntryEntity> {
        val lines = csvText.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val firstCells = parseCsvLine(lines.first())
        val hasHeader = firstCells.any { cell ->
            val l = cell.lowercase()
            l in setOf(
                "phone", "number", "phonenumber", "label", "name", "category", "risk", "risklevel", "note",
                "電話", "號碼", "名稱", "標籤", "詐騙電話", "機構名稱", "醫事機構名稱"
            )
        }

        var phoneIdx = 0
        var labelIdx = 1
        var categoryIdx = 2
        var riskIdx = 3
        var noteIdx = 4

        val dataLines = if (hasHeader) {
            firstCells.forEachIndexed { idx, rawHeader ->
                val h = rawHeader.trim().lowercase()
                when {
                    h in setOf("phone", "number", "phonenumber", "phone_number", "tel", "電話", "電話號碼", "號碼", "詐騙電話") -> phoneIdx = idx
                    h in setOf("label", "name", "title", "tag", "名稱", "標籤", "商家名稱", "機構名稱", "醫事機構名稱", "說明") -> labelIdx = idx
                    h in setOf("category", "type", "分類", "類型") -> categoryIdx = idx
                    h in setOf("risk", "risklevel", "level", "風險", "風險等級") -> riskIdx = idx
                    h in setOf("note", "remark", "detail", "備註", "內容", "地址") -> noteIdx = idx
                }
            }
            lines.drop(1)
        } else {
            lines
        }

        val now = System.currentTimeMillis()
        val results = LinkedHashMap<String, PhoneEntryEntity>()

        for (line in dataLines) {
            val cells = parseCsvLine(line)
            val rawPhone = cells.getOrNull(phoneIdx)?.trim().orEmpty()
            val normalized = PhoneNumberAnalyzer.normalize(rawPhone)
            if (normalized.length < 3) continue

            val label = cells.getOrNull(labelIdx)?.trim().orEmpty().ifEmpty { "匯入號碼" }
            val categoryCell = cells.getOrNull(categoryIdx)?.trim()
            val category = when {
                !categoryCell.isNullOrEmpty() -> CallerCategory.fromString(categoryCell)
                defaultCategory != null -> defaultCategory
                else -> inferCategoryFromLabel(label)
            }
            val riskCell = cells.getOrNull(riskIdx)?.trim()
            val risk = if (!riskCell.isNullOrEmpty()) {
                RiskLevel.fromString(riskCell)
            } else {
                if (category == CallerCategory.UNKNOWN) RiskLevel.HIGH else category.defaultRisk
            }
            val note = cells.getOrNull(noteIdx)?.trim().orEmpty()

            results[normalized] = PhoneEntryEntity(
                normalizedNumber = normalized,
                feedId = feedId,
                rawNumber = rawPhone,
                label = label,
                category = category.name,
                riskLevel = risk.name,
                source = defaultSource.name,
                priority = priority,
                note = note,
                reportCount = 1,
                updatedAt = now
            )
        }
        return results.values.toList()
    }

    fun exportToJson(entries: List<PhoneEntryEntity>): String {
        val array = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
            obj.put("phone", e.rawNumber.ifBlank { e.normalizedNumber })
            obj.put("normalizedNumber", e.normalizedNumber)
            obj.put("label", e.label)
            obj.put("category", e.category)
            obj.put("riskLevel", e.riskLevel)
            obj.put("source", e.source)
            obj.put("feedId", e.feedId)
            obj.put("note", e.note)
            obj.put("reportCount", e.reportCount)
            array.put(obj)
        }
        return array.toString(2)
    }

    fun exportToCsv(entries: List<PhoneEntryEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("phone,label,category,riskLevel,note")
        for (e in entries) {
            sb.append(escapeCsv(e.rawNumber.ifBlank { e.normalizedNumber })).append(',')
            sb.append(escapeCsv(e.label)).append(',')
            sb.append(escapeCsv(e.category)).append(',')
            sb.append(escapeCsv(e.riskLevel)).append(',')
            sb.appendLine(escapeCsv(e.note))
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun firstNonBlank(obj: JSONObject, vararg keys: String): String? {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val value = obj.optString(k, "").trim()
                if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                    return value
                }
            }
        }
        return null
    }

    private fun inferCategoryFromLabel(label: String): CallerCategory {
        return when {
            label.contains("詐騙") || label.contains("釣魚") || label.contains("假冒") -> CallerCategory.SCAM
            label.contains("推銷") || label.contains("貸款") || label.contains("廣告") || label.contains("電銷") -> CallerCategory.TELEMARKETING
            label.contains("銀行") || label.contains("金融") || label.contains("證券") || label.contains("保險") -> CallerCategory.BANK
            label.contains("大學") || label.contains("學院") || label.contains("高中") || label.contains("高職") || label.contains("國中") || label.contains("國小") || label.contains("學校") -> CallerCategory.SCHOOL
            label.contains("醫院") || label.contains("診所") || label.contains("藥局") -> CallerCategory.MEDICAL
            label.contains("物流") || label.contains("宅急便") || label.contains("外送") -> CallerCategory.DELIVERY
            label.contains("警") || label.contains("郵局") || label.contains("政府") || label.contains("消防") || label.contains("專線") -> CallerCategory.GOVERNMENT
            else -> CallerCategory.SCAM
        }
    }
}
