package io.github.w3irdrobot.damnyou15s.data.strengthlog

import io.github.w3irdrobot.damnyou15s.data.BodyWeight
import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import io.github.w3irdrobot.damnyou15s.data.MovementKind
import io.github.w3irdrobot.damnyou15s.data.SetValues
import io.github.w3irdrobot.damnyou15s.data.normalizedMovementName
import io.github.w3irdrobot.damnyou15s.format.DistanceUnit
import io.github.w3irdrobot.damnyou15s.format.WeightUnit
import io.github.w3irdrobot.damnyou15s.format.distanceToMm
import io.github.w3irdrobot.damnyou15s.format.requireFitsInGrams
import io.github.w3irdrobot.damnyou15s.format.weightToGrams
import java.io.Reader
import java.math.BigDecimal
import java.time.Instant

internal sealed interface StrengthLogFile {
    data class Workouts(
        val rows: List<WorkoutRow>,
    ) : StrengthLogFile

    data class Measurements(
        val entries: List<BodyWeight>,
    ) : StrengthLogFile
}

internal data class WorkoutTimes(
    val start: Instant,
    val end: Instant,
)

internal data class WorkoutKey(
    val title: String,
    val times: WorkoutTimes,
)

internal data class WorkoutRow(
    val workout: WorkoutKey,
    val exercise: String,
    val checked: Instant?,
    val metrics: ImportedMetrics,
)

internal sealed interface ImportedMetrics {
    val kind: MovementKind

    fun values(unit: WeightUnit): SetValues

    data class Reps(
        val weight: BigDecimal?,
        val reps: Int,
    ) : ImportedMetrics {
        override val kind = MovementKind.WEIGHT_REPS

        override fun values(unit: WeightUnit): SetValues.WeightReps {
            val grams = weight?.let { weightToGrams(it, unit) }
            return SetValues.WeightReps(grams?.takeIf { it > 0 }, reps)
        }
    }

    data class Distance(
        val millimeters: Int?,
        val seconds: Int?,
        val scale: DistanceScale,
    ) : ImportedMetrics {
        override val kind = MovementKind.DISTANCE

        override fun values(unit: WeightUnit) = SetValues.Distance(millimeters, seconds)
    }

    data class Time(
        val seconds: Int?,
    ) : ImportedMetrics {
        override val kind = MovementKind.TIME

        override fun values(unit: WeightUnit) = SetValues.Time(seconds)
    }
}

// Order is part of the format, including both columns called "calories".
private enum class WorkoutColumn(
    val header: String,
) {
    TITLE("workout"),
    START("start"),
    END("end"),
    EXERCISE("exercise"),
    SPECIAL_SET("specialset"),
    WEIGHT("weight"),
    BODYWEIGHT("bodyweight"),
    EXTRA_WEIGHT("extraWeight"),
    FEET("distanceFT"),
    MILES("distanceMI"),
    REPS("reps"),
    SET_CALORIES("calories"),
    TIME("time"),
    WARMUP("warmup"),
    MAX("max"),
    FAIL("fail"),
    CHECKED("checked"),
    SET_COMMENT("setComment"),
    WORKOUT_COMMENT("workoutComment"),
    FORM("form"),
    SLEEP("sleep"),
    WORKOUT_CALORIES("calories"),
    STRESS("stress"),
}

private val WORKOUT_HEADER = WorkoutColumn.entries.map(WorkoutColumn::header)
private val MEASUREMENT_HEADER = listOf("type", "timestamp", "value", "unit")
private val DURATION_PATTERN = Regex("([0-9]{2}):([0-5][0-9]):([0-5][0-9])")
private val TIMESTAMP_PATTERN = Regex("[0-9]{13}")
private val DECIMAL_PATTERN = Regex("[0-9]+(\\.[0-9]+)?")

internal fun readStrengthLog(source: Reader): StrengthLogFile {
    val records = csvRecords(source).iterator()
    require(records.hasNext()) { "Empty CSV" }
    val header = records.next()
    val rows =
        records.asSequence().map {
            require(it.size == header.size) { "Wrong StrengthLog column count" }
            it
        }
    return when (header) {
        WORKOUT_HEADER -> StrengthLogFile.Workouts(rows.map(::workoutRow).toList())
        MEASUREMENT_HEADER -> StrengthLogFile.Measurements(rows.mapNotNull(::bodyWeightRow).toList())
        else -> throw IllegalArgumentException("Unknown StrengthLog header")
    }
}

private fun workoutRow(fields: List<String>): WorkoutRow {
    fun field(column: WorkoutColumn) = fields[column.ordinal]

    val title = field(WorkoutColumn.TITLE)
    val exercise = field(WorkoutColumn.EXERCISE).normalizedMovementName()
    require(title.isNotBlank() && exercise.isNotBlank()) { "Missing workout or exercise name" }

    val start = timestamp(field(WorkoutColumn.START))
    val end = timestamp(field(WorkoutColumn.END))
    require(end > start) { "Workout end must be after its start" }
    val checked = field(WorkoutColumn.CHECKED).takeIf(String::isNotEmpty)?.let(::timestamp)
    require(checked == null || checked in start..end) { "Set timestamp outside its workout" }

    val weight = amount(field(WorkoutColumn.WEIGHT))
    val bodyweight = amount(field(WorkoutColumn.BODYWEIGHT))
    val extraWeight = amount(field(WorkoutColumn.EXTRA_WEIGHT))
    val feet = amount(field(WorkoutColumn.FEET))
    val miles = amount(field(WorkoutColumn.MILES))
    val reps = field(WorkoutColumn.REPS).takeIf(String::isNotEmpty)?.let(String::toInt)
    val duration = field(WorkoutColumn.TIME).takeIf(String::isNotEmpty)?.let(::durationSeconds)
    val seconds = duration?.takeIf { it > 0 }

    // The set shape codes come from the StrengthLog export spec, section 1.5.
    val hasDistance = feet != null || miles != null
    val hasRepShape = reps != null && reps > 0 && !hasDistance && duration == null
    val hasBodyweightReps = hasRepShape && weight == null && bodyweight != null
    val hasNoRepsOrWeight = reps == null && weight == null
    val isW = hasRepShape && weight != null
    val isBw = hasBodyweightReps && extraWeight == null
    val isBwEw = hasBodyweightReps && extraWeight != null
    val isDft = hasNoRepsOrWeight && feet != null && miles == null
    val isDmiTC = hasNoRepsOrWeight && miles != null && feet == null
    val isT = hasNoRepsOrWeight && !hasDistance && duration != null
    val metrics =
        when {
            isW || isBw || isBwEw -> {
                val addedWeight = weight ?: extraWeight
                val weightToImport = addedWeight?.takeIf { it.signum() > 0 }
                // If it fits in grams when read as kg, it fits when read as lb too.
                weightToImport?.let { requireFitsInGrams(it, WeightUnit.KG) }
                ImportedMetrics.Reps(weightToImport, checkNotNull(reps))
            }

            isDft || isDmiTC -> {
                val unit = if (feet != null) DistanceUnit.FT else DistanceUnit.MI
                val distance = feet ?: checkNotNull(miles)
                val millimeters = distanceToMm(distance, unit).takeIf { it > 0 }
                ImportedMetrics.Distance(millimeters, seconds, unit.scale)
            }

            isT -> {
                ImportedMetrics.Time(seconds)
            }

            else -> {
                throw IllegalArgumentException("Unknown StrengthLog set shape")
            }
        }

    return WorkoutRow(WorkoutKey(title, WorkoutTimes(start, end)), exercise, checked, metrics)
}

private fun bodyWeightRow(fields: List<String>): BodyWeight? {
    val (type, measuredAt, magnitude, label) = fields
    if (type != "bodyweight") {
        return null
    }
    val unit = WeightUnit.entries.firstOrNull { it.label == label }
    requireNotNull(unit) { "Unknown body weight unit" }
    val amount = requireNotNull(amount(magnitude)) { "Missing body weight" }
    val grams = weightToGrams(amount, unit)
    require(grams > 0) { "Body weight must be positive" }
    return BodyWeight(measuredAt = timestamp(measuredAt), weightGrams = grams)
}

private fun timestamp(value: String): Instant {
    require(TIMESTAMP_PATTERN.matches(value)) { "Expected epoch milliseconds" }
    return Instant.ofEpochMilli(value.toLong())
}

private fun amount(value: String): BigDecimal? {
    if (value.isEmpty()) {
        return null
    }
    require(DECIMAL_PATTERN.matches(value)) { "Expected a nonnegative decimal" }
    return value.toBigDecimal()
}

private fun durationSeconds(value: String): Int {
    val time = requireNotNull(DURATION_PATTERN.matchEntire(value)) { "Expected HH:MM:SS" }
    val (hours, minutes, seconds) = time.destructured
    return (hours.toInt() * 60 + minutes.toInt()) * 60 + seconds.toInt()
}
