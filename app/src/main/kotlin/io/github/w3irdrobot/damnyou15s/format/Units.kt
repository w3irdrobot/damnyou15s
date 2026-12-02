package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.DistanceScale
import java.math.BigDecimal

/**
 * What weights are shown and typed in (D-004). Each unit's largest accepted
 * amount is a round number above any real lift.
 */
enum class WeightUnit(
    val label: String,
    internal val gramsPerUnit: BigDecimal,
    internal val maxAmount: BigDecimal,
) {
    LB(label = "lb", gramsPerUnit = BigDecimal("453.59237"), maxAmount = BigDecimal(2000)),
    KG(label = "kg", gramsPerUnit = BigDecimal(1000), maxAmount = BigDecimal(1000)),
}

/**
 * What a distance is shown and typed in. The distance setting is [MI] or
 * [KM]; a movement on the short scale shows the matching [FT] or [M] (D-023).
 */
enum class DistanceUnit(
    val label: String,
    /** For screen readers, which would read "m" as a letter. */
    val spokenName: String,
    internal val mmPerUnit: BigDecimal,
    val scale: DistanceScale,
) {
    MI(label = "mi", spokenName = "miles", mmPerUnit = BigDecimal(1_609_344), scale = DistanceScale.LONG),
    KM(label = "km", spokenName = "kilometers", mmPerUnit = BigDecimal(1_000_000), scale = DistanceScale.LONG),
    FT(label = "ft", spokenName = "feet", mmPerUnit = BigDecimal("304.8"), scale = DistanceScale.SHORT),
    M(label = "m", spokenName = "meters", mmPerUnit = BigDecimal(1000), scale = DistanceScale.SHORT),
    ;

    /** The unit of the same system at [scale]: mi and ft go together, km and m. */
    fun atScale(scale: DistanceScale): DistanceUnit {
        val isImperial = this == MI || this == FT
        return when (scale) {
            DistanceScale.LONG -> if (isImperial) MI else KM
            DistanceScale.SHORT -> if (isImperial) FT else M
        }
    }
}

/** The two unit settings, as every screen showing a weight or distance reads them. */
data class DisplayUnits(
    val weight: WeightUnit = WeightUnit.LB,
    /** [DistanceUnit.MI] or [DistanceUnit.KM] as set; [forScale] picks a movement's own. */
    val distance: DistanceUnit = DistanceUnit.MI,
) {
    /** The units a movement's sets show in, with its distance scale applied. */
    fun forScale(scale: DistanceScale?): DisplayUnits = copy(distance = distance.atScale(scale ?: DistanceScale.LONG))
}
