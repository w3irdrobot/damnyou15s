package io.github.w3irdrobot.damnyou15s.ui

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Instant

private const val TICK_MILLIS = 1_000L

/** The current time, once a second, for running clocks. */
fun ticker(clock: Clock): Flow<Instant> =
    flow {
        while (true) {
            emit(clock.instant())
            delay(TICK_MILLIS)
        }
    }
