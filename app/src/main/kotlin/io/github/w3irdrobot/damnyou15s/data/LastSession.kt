package io.github.w3irdrobot.damnyou15s.data

import java.time.Instant

/** A movement's sets from the most recent earlier workout that logged it, for the "Last time" line (D-027). */
data class LastSession(
    val startedAt: Instant,
    val sets: List<SetEntry>,
)
