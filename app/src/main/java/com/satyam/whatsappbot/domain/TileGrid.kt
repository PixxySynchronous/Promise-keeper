package com.satyam.whatsappbot.domain

/** Lays the Active tiles out on a two-column grid, like home screen widgets: each tile is one column wide or both. */
object TileGrid {
    /**
     * Rows of tiles, in order. A wide tile fills a row by itself; a narrow one shares a row with the next narrow one,
     * which moves up past any wide tiles in between, so no gap is left except at the very end.
     */
    fun <T> rows(items: List<T>, isWide: (T) -> Boolean): List<List<T>> {
        val rows = mutableListOf<MutableList<T>>()
        var open: MutableList<T>? = null
        for (item in items) {
            when {
                isWide(item) -> rows += mutableListOf(item)
                open != null -> { open += item; open = null }
                else -> mutableListOf(item).also { rows += it; open = it }
            }
        }
        return rows
    }
}
