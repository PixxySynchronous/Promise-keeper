package com.satyam.whatsappbot.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TileGridTest {
    private fun rows(items: String, wide: String) = TileGrid.rows(items.toList()) { it in wide }.map { it.joinToString("") }

    @Test
    fun narrowTilesPairUp() = assertEquals(listOf("ab", "cd", "e"), rows("abcde", ""))

    @Test
    fun aWideTileFillsItsRowAndTheRestShiftUp() {
        assertEquals(listOf("a", "bc", "de"), rows("abcde", "a"))
        // c moves up next to a, so b being wide leaves no gap.
        assertEquals(listOf("ac", "b", "de"), rows("abcde", "b"))
        assertEquals(listOf("ab", "c", "de"), rows("abcde", "c"))
        assertEquals(listOf("a", "b", "c"), rows("abc", "abc"))
    }
}
