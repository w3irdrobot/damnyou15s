package io.github.w3irdrobot.damnyou15s.ui.components

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.insert
import io.github.w3irdrobot.damnyou15s.format.ClockDigits

private const val CLOCK_SEPARATOR = ":"

/**
 * Shows a time field's typed digits as a clock, filling from the right:
 * 1 reads 0:01, 1 4 reads 0:14, and 1 4 5 reads 1:45, split as [ClockDigits]
 * reads them. The field holds only the digits, so the colons can never be
 * typed over or deleted. Anything other than digits is left as typed, and the
 * field says why it is invalid.
 */
val DigitsAsClock =
    OutputTransformation {
        val digits = asCharSequence().toString()
        val isDigitsOnly = digits.all { it.isDigit() }
        if (digits.isEmpty() || !isDigitsOnly) {
            return@OutputTransformation
        }
        val clock = ClockDigits.of(digits)
        if (clock.hours.isNotEmpty()) {
            insert(clock.hours.length, CLOCK_SEPARATOR)
        }
        if (clock.minutes.isNotEmpty()) {
            insert(length - clock.seconds.length, CLOCK_SEPARATOR)
        } else {
            insert(0, "0$CLOCK_SEPARATOR${clock.secondsPadding}")
        }
    }
