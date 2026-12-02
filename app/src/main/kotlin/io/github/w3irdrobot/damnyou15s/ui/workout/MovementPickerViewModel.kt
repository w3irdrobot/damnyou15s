package io.github.w3irdrobot.damnyou15s.ui.workout

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.MovementUsage
import io.github.w3irdrobot.damnyou15s.data.WorkoutRepository
import io.github.w3irdrobot.damnyou15s.format.formatRecentDay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock

private const val RECENT_LIMIT = 8
private val WORD = Regex("[\\p{L}\\p{N}]+")
private val byName = compareBy<MovementUsage> { it.movement.name.lowercase() }.thenBy { it.movement.id }
private val byUsage =
    compareByDescending<MovementUsage> { it.lastUsed }
        .thenByDescending { it.lastUnloggedEntryId }
        .thenByDescending { it.workoutCount }
        .then(byName)

data class PickerResults(
    val query: String,
    val recent: List<MovementUsage>,
    val movements: List<MovementUsage>,
)

class MovementPickerViewModel(
    private val workoutId: Long,
    private val repository: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private var pickOrCreateJob: Job? = null
    val queryField = TextFieldState()
    private val mutableDuplicateName = MutableStateFlow(false)
    val duplicateName = mutableDuplicateName.asStateFlow()

    val results =
        combine(repository.movements, snapshotFlow { queryField.text.toString() }, ::rankMovements)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun recentDay(usage: MovementUsage): String? =
        usage.lastUsed?.let { formatRecentDay(it, clock.instant(), clock.zone) }

    fun pick(
        movementId: Long,
        onPicked: (Long) -> Unit,
    ) {
        if (pickOrCreateJob?.isActive == true) return
        pickOrCreateJob = viewModelScope.launch { onPicked(repository.addMovement(workoutId, movementId)) }
    }

    fun clearDuplicateName() {
        mutableDuplicateName.value = false
    }

    fun create(
        name: String,
        kind: MovementKind,
        onPicked: (Long) -> Unit,
    ) {
        if (pickOrCreateJob?.isActive == true || name.isBlank()) return
        pickOrCreateJob =
            viewModelScope.launch {
                val entryId = repository.createMovement(workoutId, name, kind)
                if (entryId == null) {
                    mutableDuplicateName.value = true
                } else {
                    onPicked(entryId)
                }
            }
    }
}

internal fun rankMovements(
    entries: List<MovementUsage>,
    query: String,
): PickerResults {
    if (query.isBlank()) {
        val recent = entries.filter { it.lastUsed != null }.sortedWith(byUsage).take(RECENT_LIMIT)
        return PickerResults(query, recent, (entries - recent.toSet()).sortedWith(byName))
    }
    val prefixes = WORD.findAll(query).map { it.value }.toList()
    if (prefixes.isEmpty()) return PickerResults(query, emptyList(), emptyList())

    val matches =
        entries.filter { entry ->
            val words = WORD.findAll(entry.movement.name).map { it.value }.toList()
            val matchesEveryPrefix =
                prefixes.all { prefix -> words.any { it.startsWith(prefix, ignoreCase = true) } }
            matchesEveryPrefix
        }
    return PickerResults(query, emptyList(), matches.sortedWith(byUsage))
}
