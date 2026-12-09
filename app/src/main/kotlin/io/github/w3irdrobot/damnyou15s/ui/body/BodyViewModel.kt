package io.github.w3irdrobot.damnyou15s.ui.body

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.BodyWeightRepository
import io.github.w3irdrobot.damnyou15s.data.PendingRestores
import io.github.w3irdrobot.damnyou15s.data.UnitSettings
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.formatDay
import io.github.w3irdrobot.damnyou15s.format.gramsToBodyWeightText
import io.github.w3irdrobot.damnyou15s.format.gramsToWeight
import io.github.w3irdrobot.damnyou15s.ui.components.ChartPoint
import io.github.w3irdrobot.damnyou15s.ui.components.UndoTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

data class BodyEntryRow(
    val id: Long,
    val measuredAt: Instant,
    val weightGrams: Int,
    /** "Mon, Nov 30" */
    val dateLabel: String,
    /** "184.6 lb", or "200 lb" for a whole weight, in the weight unit setting */
    val weightLabel: String,
)

sealed interface BodyUiState {
    data object Loading : BodyUiState

    /** What weights are shown and typed in; stored weights are always grams. */
    sealed interface Loaded : BodyUiState {
        val unit: WeightUnit
    }

    data class Empty(
        override val unit: WeightUnit,
    ) : Loaded

    /** Entries newest first; [chartPoints] are oldest first for the chart, in [unit]. */
    data class Content(
        override val unit: WeightUnit,
        val latestDateLabel: String,
        val latestWeight: String,
        val chartPoints: List<ChartPoint>,
        val entries: List<BodyEntryRow>,
    ) : Loaded
}

private const val STOP_TIMEOUT_MILLIS = 5_000L

class BodyViewModel(
    private val repository: BodyWeightRepository,
    unitSettings: UnitSettings,
    private val clock: Clock,
    pendingRestores: PendingRestores = PendingRestores(),
) : ViewModel() {
    val uiState: StateFlow<BodyUiState> =
        combine(repository.entries, unitSettings.units) { entries, units ->
            bodyUiState(entries, units.weight, clock.instant(), clock.zone)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BodyUiState.Loading)

    /** The pending undo for the last deleted entry; the screen shows it as a snackbar. */
    val undo = UndoTracker(viewModelScope, clock, pendingRestores)

    /** The instant a newly opened sheet stamps an entry with. */
    fun now(): Instant = clock.instant()

    /**
     * Writes on every call; the sheet's Save is one-shot per sheet instance.
     * A time after now, from a sheet left open or a date moved to today, is
     * stored as now: no entry is dated in the future.
     */
    fun add(
        weightGrams: Int,
        measuredAt: Instant,
    ) {
        val at = notAfterNow(measuredAt)
        viewModelScope.launch { repository.add(weightGrams, at) }
    }

    fun update(
        id: Long,
        weightGrams: Int,
        measuredAt: Instant,
    ) {
        val at = notAfterNow(measuredAt)
        viewModelScope.launch { repository.update(id, weightGrams, at) }
    }

    private fun notAfterNow(measuredAt: Instant): Instant = minOf(measuredAt, clock.instant())

    /** Deletes [entry] and holds it on offer so Undo can put it back as it was. */
    fun delete(entry: BodyEntryRow) {
        undo.track("Entry deleted") {
            repository.restore(
                BodyWeight(id = entry.id, measuredAt = entry.measuredAt, weightGrams = entry.weightGrams),
            )
        }
        viewModelScope.launch { repository.delete(entry.id) }
    }
}

/** The screen's state for [entries] (oldest first, as stored) shown in [unit], read at [now] in [zone]. */
internal fun bodyUiState(
    entries: List<BodyWeight>,
    unit: WeightUnit,
    now: Instant,
    zone: ZoneId,
): BodyUiState.Loaded {
    if (entries.isEmpty()) {
        return BodyUiState.Empty(unit)
    }
    val latest = entries.last()
    return BodyUiState.Content(
        unit = unit,
        latestDateLabel = formatDay(latest.measuredAt, now, zone),
        latestWeight = gramsToBodyWeightText(latest.weightGrams, unit),
        chartPoints = entries.map { ChartPoint(it.measuredAt, gramsToWeight(it.weightGrams, unit)) },
        entries =
            entries.asReversed().map { entry ->
                BodyEntryRow(
                    id = entry.id,
                    measuredAt = entry.measuredAt,
                    weightGrams = entry.weightGrams,
                    dateLabel = formatDay(entry.measuredAt, now, zone),
                    weightLabel = "${gramsToBodyWeightText(entry.weightGrams, unit)} ${unit.label}",
                )
            },
    )
}
