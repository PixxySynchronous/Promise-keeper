package com.satyam.whatsappbot.domain

/** Reads a location copied from a maps app: "12.9716, 77.5946" or a full Google Maps link containing "@12.97,77.59". */
object Coordinates {
    private val PAIR = Regex("(-?\\d{1,2}\\.\\d{2,})\\s*,\\s*(-?\\d{1,3}\\.\\d{2,})")
    // In a place link "!3d…!4d…" is the place itself; "@…" is only where the map was centred.
    private val PLACE_IN_LINK = Regex("!3d(-?\\d{1,2}\\.\\d+)!4d(-?\\d{1,3}\\.\\d+)")

    fun parse(text: String): Pair<Double, Double>? {
        val match = PLACE_IN_LINK.find(text) ?: PAIR.find(text) ?: return null
        val (latitude, longitude) = match.destructured
        return (latitude.toDouble() to longitude.toDouble()).takeIf { it.first in -90.0..90.0 && it.second in -180.0..180.0 }
    }
}
