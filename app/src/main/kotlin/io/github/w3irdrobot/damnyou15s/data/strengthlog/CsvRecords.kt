package io.github.w3irdrobot.damnyou15s.data.strengthlog

import java.io.BufferedReader
import java.io.Reader

/** Reads positional fields, including empty fields and RFC 4180 quoted values. */
internal fun csvRecords(source: Reader): Sequence<List<String>> =
    sequence {
        val reader = source.buffered()
        var next = reader.read()
        while (next != -1) {
            val fields = mutableListOf<String>()
            do {
                val field = StringBuilder()
                next = if (next == '"'.code) reader.readQuotedField(field) else reader.readPlainField(next, field)
                fields.add(field.toString())
                val moreFields = next == ','.code
                if (moreFields) {
                    next = reader.read()
                }
            } while (moreFields)
            require(next == -1 || next == '\r'.code || next == '\n'.code) { "Expected a CSV separator" }
            if (next == '\r'.code) {
                require(reader.read() == '\n'.code) { "Expected LF after CR" }
            }
            yield(fields)
            if (next != -1) {
                next = reader.read()
            }
        }
    }

private fun BufferedReader.readPlainField(
    first: Int,
    field: StringBuilder,
): Int {
    var next = first
    while (next != -1 && next != ','.code && next != '\r'.code && next != '\n'.code) {
        require(next != '"'.code) { "Quote in an unquoted CSV field" }
        field.append(next.toChar())
        next = read()
    }
    return next
}

private fun BufferedReader.readQuotedField(field: StringBuilder): Int {
    while (true) {
        val next = read()
        require(next != -1) { "Unclosed CSV quote" }
        if (next == '"'.code) {
            val following = read()
            if (following != '"'.code) {
                return following
            }
        }
        field.append(next.toChar())
    }
}
