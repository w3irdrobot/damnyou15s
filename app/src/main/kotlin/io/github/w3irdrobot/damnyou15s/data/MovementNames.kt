package io.github.w3irdrobot.damnyou15s.data

private val NAME_WHITESPACE = Regex("[\\p{javaWhitespace}\\p{Zs}]+")

/** A name as stored: trimmed, each run of spaces made one. */
internal fun String.normalizedMovementName(): String = trim().replace(NAME_WHITESPACE, " ")

/**
 * Whether two names are the same movement's, ignoring case and spacing. Done
 * in Kotlin so every name follows the same whitespace and Unicode case rules.
 */
internal fun isSameMovementName(
    name: String,
    other: String,
): Boolean = name.normalizedMovementName().equals(other.normalizedMovementName(), ignoreCase = true)
