package io.github.w3irdrobot.damnyou15s.ui.movements

import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import io.github.w3irdrobot.damnyou15s.data.isSameMovementName

// A word is a run of letters or digits; anything else only separates.
private val WORD = Regex("[\\p{L}\\p{N}]+")

/** The order the picker's All movements and the tab's All movements list names in. */
internal val movementsByName = compareBy<MovementUsage> { it.movement.name.lowercase() }.thenBy { it.movement.id }

/** The order the picker's recents and matches list in: the latest use first, then the familiar ones. */
internal val movementsByUsage =
    compareByDescending<MovementUsage> { it.lastUsed }
        .thenByDescending { it.lastUnloggedEntryId }
        .thenByDescending { it.workoutCount }
        .then(movementsByName)

/** The order the tab's Logged section lists in: the last-done day its rows show first, then the familiar tie-breakers. */
internal val movementsByLastDone =
    compareByDescending<MovementUsage> { it.lastDoneAt }
        .thenByDescending { it.workoutCount }
        .then(movementsByName)

/**
 * Whether [name] answers the typed [query], as the picker searches: every
 * word of the query is the start of one of the name's words. A query of only
 * symbols has no words, so it finds only the exact name.
 */
internal fun matchesMovementQuery(
    name: String,
    query: String,
): Boolean {
    if (query.isBlank()) {
        return true
    }
    val words = WORD.findAll(query).map { it.value }.toList()
    if (words.isEmpty()) {
        return isSameMovementName(name, query)
    }
    return words.all { word -> WORD.findAll(name).any { it.value.startsWith(word, ignoreCase = true) } }
}

/** The Movements tab's list: the movements Alex has logged first, then every other one. */
data class MovementsListUiState(
    val logged: List<MovementUsage>,
    val all: List<MovementUsage>,
)

/**
 * The tab's two sections (frame TlNuC-mmiO): the movements with sets logged
 * first, in the order of the last-done days their rows show, then the rest
 * by name. A movement only added to a workout is not logged yet, so it
 * lists with the rest. A typed query keeps the sections and keeps only the
 * movements it matches.
 */
internal fun splitMovements(
    entries: List<MovementUsage>,
    query: String,
): MovementsListUiState {
    val matching = entries.filter { matchesMovementQuery(it.movement.name, query) }
    val logged = matching.filter { it.setCount > 0 }.sortedWith(movementsByLastDone)
    val all = (matching - logged.toSet()).sortedWith(movementsByName)
    return MovementsListUiState(logged, all)
}
