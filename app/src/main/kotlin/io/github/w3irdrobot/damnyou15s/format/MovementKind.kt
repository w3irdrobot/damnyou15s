package io.github.w3irdrobot.damnyou15s.format

import io.github.w3irdrobot.damnyou15s.data.MovementKind

internal fun movementKindLabel(kind: MovementKind): String =
    when (kind) {
        MovementKind.WEIGHT_REPS -> "Weight × reps"
        MovementKind.DISTANCE -> "Distance"
        MovementKind.TIME -> "Time"
    }
