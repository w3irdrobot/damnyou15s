package io.github.w3irdrobot.damnyou15s.ui.movements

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

class MovementsViewModel(
    private val repository: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private var createJob: Job? = null
    val queryField = TextFieldState()
    private val mutableDuplicateName = MutableStateFlow(false)
    val duplicateName = mutableDuplicateName.asStateFlow()

    /** The tab's two sections for the typed query (frame TlNuC-mmiO); null until the list loads. */
    val results =
        combine(
            repository.movements,
            snapshotFlow { queryField.text.toString() },
            ::splitMovements,
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** The last-done date a logged movement's row shows: the day of its latest finished session, not of a later empty add. */
    fun loggedDay(usage: MovementUsage): String? =
        usage.lastDoneAt?.let { formatRecentDay(it, clock.instant(), clock.zone) }

    fun clearDuplicateName() {
        mutableDuplicateName.value = false
    }

    /** Creates the movement without adding it to a workout; the sheet stays open on a duplicate. */
    fun create(
        name: String,
        kind: MovementKind,
        onCreated: () -> Unit,
    ) {
        if (createJob?.isActive == true || name.isBlank()) return
        createJob =
            viewModelScope.launch {
                if (repository.createMovement(name, kind) == null) {
                    mutableDuplicateName.value = true
                } else {
                    onCreated()
                }
            }
    }
}
