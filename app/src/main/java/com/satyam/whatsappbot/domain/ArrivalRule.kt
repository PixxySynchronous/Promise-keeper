package com.satyam.whatsappbot.domain

/** Decides, from one location fix, whether the user has arrived at a saved place, and when to look again. */
object ArrivalRule {
    enum class Result { ARRIVED, ALREADY_THERE, AWAY, UNSURE }

    /**
     * [wasAway] is whether the user has been seen away from the place since the reminder was set. "When I reach home"
     * said at home means the next time, so being there only counts after being away.
     */
    fun check(distanceMeters: Float, accuracyMeters: Float, radiusMeters: Int, wasAway: Boolean): Result = when {
        distanceMeters <= radiusMeters && accuracyMeters <= maxOf(radiusMeters, USABLE_ACCURACY) ->
            if (wasAway) Result.ARRIVED else Result.ALREADY_THERE
        // Even at the far edge of the fix's error circle the user is outside.
        distanceMeters - accuracyMeters > radiusMeters -> Result.AWAY
        else -> Result.UNSURE
    }

    /** Looks often only when close and moving, so waiting days for a reminder costs little battery. */
    fun checkEveryMs(distanceMeters: Float, staying: Boolean): Long = when {
        staying -> 3 * MINUTE
        distanceMeters < 2_000 -> MINUTE
        distanceMeters < 6_000 -> 2 * MINUTE
        distanceMeters < 20_000 -> 5 * MINUTE
        else -> 10 * MINUTE
    }

    /** Wi-Fi and mobile-tower fixes worse than this can't tell whether the user is at the place. */
    const val USABLE_ACCURACY = 150
    private const val MINUTE = 60_000L
}
