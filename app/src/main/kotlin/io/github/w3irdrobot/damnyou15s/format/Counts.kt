package io.github.w3irdrobot.damnyou15s.format

import java.text.NumberFormat
import java.util.Locale

internal fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(value)

internal fun formatCounted(
    value: Int,
    singular: String,
    plural: String = "${singular}s",
): String {
    val noun = if (value == 1) singular else plural
    return "${formatCount(value)} $noun"
}
