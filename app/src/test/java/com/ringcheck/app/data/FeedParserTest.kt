package com.ringcheck.app.data

import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedParserTest {

    @Test
    fun parseMoiNestedOpenDataJson() {
        val payload = """
            {
              "success": true,
              "result": {
                "records": [
                  {
                    "詐騙電話": "0911-222-333",
                    "詐騙類型": "假投資群組詐騙",
                    "備註": "165 通報清單"
                  },
                  {
                    "phone": "+886221234567",
                    "label": "信貸推銷",
                    "category": "TELEMARKETING",
                    "riskLevel": "MEDIUM"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = FeedParser.parseAuto(payload, DataSourceType.OPEN_DATA)
        assertEquals(2, parsed.size)

        val first = parsed.first { it.normalizedNumber == "0911222333" }
        assertEquals("假投資群組詐騙", first.label)
        assertEquals(CallerCategory.SCAM.name, first.category)
        assertEquals(RiskLevel.HIGH.name, first.riskLevel)

        val second = parsed.first { it.normalizedNumber == "0221234567" }
        assertEquals(CallerCategory.TELEMARKETING.name, second.category)
        assertEquals(RiskLevel.MEDIUM.name, second.riskLevel)
    }

    @Test
    fun parseCsvAndRoundTripExport() {
        val csv = """
            電話,名稱,分類,風險,備註
            "0988-111-222","假冒網購客服","SCAM","HIGH","要求操作 ATM, 務必小心"
            "02-2745-8080","中國信託客服","BANK","SAFE","官方客服"
        """.trimIndent()

        val entries = FeedParser.parseCsv(csv, DataSourceType.USER_TAG)
        assertEquals(2, entries.size)
        assertEquals("要求操作 ATM, 務必小心", entries[0].note)

        val exportedJson = FeedParser.exportToJson(entries)
        val reparsedJson = FeedParser.parseJson(exportedJson, DataSourceType.USER_TAG)
        assertEquals(2, reparsedJson.size)

        val exportedCsv = FeedParser.exportToCsv(entries)
        val reparsedCsv = FeedParser.parseCsv(exportedCsv, DataSourceType.USER_TAG)
        assertEquals(2, reparsedCsv.size)
        assertTrue(reparsedCsv.any { it.normalizedNumber == "0988111222" && it.note == "要求操作 ATM, 務必小心" })
    }
}
