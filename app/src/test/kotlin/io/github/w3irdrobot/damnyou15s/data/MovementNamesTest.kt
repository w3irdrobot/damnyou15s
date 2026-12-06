package io.github.w3irdrobot.damnyou15s.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementNamesTest {
    @Test
    fun keyTrimsAndCollapsesSpacesAndIgnoresCase() {
        val name = " \tLaT   PuLLDoWN  \n"
        assertEquals("lat pulldown", name.movementNameKey())
        assertTrue(isSameMovementName(name, "LAT Pulldown"))
    }

    @Test
    fun keyPreservesSimpleUnicodeCaseMatching() {
        assertEquals("Σ".movementNameKey(), "ς".movementNameKey())
        assertEquals("İ".movementNameKey(), "i".movementNameKey())
    }
}
