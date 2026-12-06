package io.github.w3irdrobot.damnyou15s.data.strengthlog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

// The workout export's columns, in order; it names calories twice, as the real file does.
private val WORKOUT_COLUMNS =
    (
        "workout,start,end,exercise,specialset,weight,bodyweight,extraWeight,distanceFT,distanceMI,reps," +
            "calories,time,warmup,max,fail,checked,setComment,workoutComment,form,sleep,calories,stress"
    ).split(",")

private const val MEASUREMENT_HEAD = "type,timestamp,value,unit"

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
        val shortRow = "$MEASUREMENT_HEAD\r\nwaist,1900000000000,34"
        val error = assertThrows(StrengthLogFileException::class.java) { readStrengthLog(shortRow.reader()) }

        assertEquals(2, error.row)
        assertEquals("Row 2: wrong number of columns", error.message)
    }

    @Test
    fun aRefusedRowIsNamedByItsRowNumberInTheFile() {
        val badRow =
            "$MEASUREMENT_HEAD\r\n" +
                "bodyweight,1900000000000,80,kg\r\n" +
                "bodyweight,19000000000,81,kg"

        val error = assertThrows(StrengthLogFileException::class.java) { readStrengthLog(badRow.reader()) }

        assertEquals(3, error.row)
        assertEquals("Row 3: expected epoch milliseconds", error.message)
    }

    @Test
    fun aNumberTooBigForItsStoredUnitIsRefusedWithItsRow() {
        val tooBig = "$MEASUREMENT_HEAD\r\nbodyweight,1765000000000,2147483.648,kg"

        val error = assertThrows(StrengthLogFileException::class.java) { readStrengthLog(tooBig.reader()) }

        assertEquals(2, error.row)
        assertEquals("Row 2: number out of range", error.message)
    }

    @Test
    fun invalidRepsIsRefusedWithAFixedReasonThatCopiesNothingFromTheFile() {
        val text =
            WORKOUT_COLUMNS.joinToString(",") + "\r\n" +
                rowWith(
                    "workout" to "Squat",
                    "start" to "1900000000000",
                    "end" to "1900003600000",
                    "exercise" to "Squat",
                    "weight" to "45",
                    // A quoted field, so the text can hold anything a damaged row might.
                    "reps" to "\"5\r\nand then some\"",
                )

        val error = assertThrows(StrengthLogFileException::class.java) { readStrengthLog(text.reader()) }

        assertEquals(2, error.row)
        assertEquals("Row 2: reps must be a whole number", error.message)
        assertFalse(error.message!!.contains("and then some"))
    }

    @Test
    fun anUnknownHeaderIsRefusedAsRowOne() {
        val error =
            assertThrows(StrengthLogFileException::class.java) { readStrengthLog("name,value\r\nfoo,2".reader()) }

        assertEquals(1, error.row)
        assertEquals("Row 1: unknown header", error.message)
    }

    @Test
    fun anEmptyFileHasNoRowToReport() {
        val error = assertThrows(IllegalArgumentException::class.java) { readStrengthLog("".reader()) }

        assertEquals("Empty file", error.message)
    }

    /** One workout row: [values] by column name, every other field empty. */
    private fun rowWith(vararg values: Pair<String, String>): String {
        val given = values.toMap()
        return WORKOUT_COLUMNS.joinToString(",") { given[it].orEmpty() }
    }
}
