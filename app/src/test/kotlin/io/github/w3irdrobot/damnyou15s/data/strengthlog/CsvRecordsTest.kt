package io.github.w3irdrobot.damnyou15s.data.strengthlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvRecordsTest {
    @Test
    fun escapedQuoteCommaAndNewlineStayInsideTheirField() {
        val text = "a,\"HE SAID \"\"GO\"\"\r\nThen, rest\",\r\nb,\"\",c"
        assertEquals(
            listOf(listOf("a", "HE SAID \"GO\"\r\nThen, rest", ""), listOf("b", "", "c")),
            csvRecords(text.reader()).toList(),
        )
    }

    @Test
    fun quoteMustCloseBeforeTheNextSeparator() {
        assertThrows(IllegalArgumentException::class.java) { csvRecords("a,\"b\"c".reader()).toList() }
        assertThrows(IllegalArgumentException::class.java) { csvRecords("a,\"b".reader()).toList() }
    }

    @Test
    fun knownHeaderWithWrongColumnCountFailsEvenOnSkippedMeasurementTypes() {
        val shortRow = "type,timestamp,value,unit\r\nwaist,1900000000000,34"
        assertThrows(IllegalArgumentException::class.java) { readStrengthLog(shortRow.reader()) }
    }

    @Test
    fun unrecognizedHeaderFails() {
        assertThrows(IllegalArgumentException::class.java) { readStrengthLog("name,value\r\nfoo,2".reader()) }
    }
}
