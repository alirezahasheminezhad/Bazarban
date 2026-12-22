package ir.bazarban.app.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class HistorySheetTest {
    @Test
    fun itemSheetAlignsSourceColumnsWithValues() {
        // شکل پاسخ /matrix؛ منبع b در ردیف دوم جواب نداده
        val json = Json.parseToJsonElement(
            """{"rows":[
              {"ts":"2026-01-01T00:00:00Z","avg":10,"conf":80,"n":2,"vals":{"b":11,"a":9}},
              {"ts":"2026-01-01T00:15:00Z","avg":9,"conf":50,"n":1,"vals":{"a":9,"b":null}}
            ]}""",
        ).jsonObject
        val sheet = itemSheetFromJson("usd", json)
        assertEquals(listOf("a", "b"), sheet.cols.takeLast(2).map { it.header })
        sheet.rows.forEach { assertEquals(sheet.cols.size, it.size) }
        assertEquals(listOf(9.0, 11.0), sheet.rows[0].takeLast(2))
        assertEquals(listOf(9.0, null), sheet.rows[1].takeLast(2))
    }
}
