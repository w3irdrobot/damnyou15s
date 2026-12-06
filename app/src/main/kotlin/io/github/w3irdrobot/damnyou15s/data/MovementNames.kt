package io.github.w3irdrobot.damnyou15s.data

private val NAME_WHITESPACE = Regex("[\\p{javaWhitespace}\\p{Zs}]+")

/** A name as stored: trimmed, each run of spaces made one. */
internal fun String.normalizedMovementName(): String = trim().replace(NAME_WHITESPACE, " ")

/** The normalized key shared by movement name comparisons and indexed lookups. */
internal fun String.movementNameKey(): String {
    val normalized = normalizedMovementName()
    return buildString(normalized.length) {
        var index = 0
        while (index < normalized.length) {
            val codePoint = Character.codePointAt(normalized, index)
            // Use the simple case fold from equalsIgnoreCase, which keeps each code point whole.
            val folded = Character.toLowerCase(Character.toUpperCase(codePoint))
            appendCodePoint(folded)
            index += Character.charCount(codePoint)
        }
    }
}

/** Whether two names are the same movement's, ignoring case and spacing. */
internal fun isSameMovementName(
    name: String,
    other: String,
): Boolean = name.movementNameKey() == other.movementNameKey()
