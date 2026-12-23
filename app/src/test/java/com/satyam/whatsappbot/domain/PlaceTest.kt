package com.satyam.whatsappbot.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceTest {
    private val places = listOf("Gym", "Home", "Office", "Mom's house", "College")
    private fun place(message: String, hasTime: Boolean = false) = PlaceMatcher.find(message, places, hasTime)?.let { places[it] }

    @Test
    fun findsTheSendersArrival() {
        mapOf(
            "ill do it once i reach gym" to "Gym", "I'll do it once I reach the gym" to "Gym", "will send when im at gym" to "Gym",
            "I'll text you when I get home" to "Home", "will send once I reach home" to "Home", "I'll call after reaching home" to "Home",
            "ill send it as soon as i get to the office" to "Office", "will do it when I'm back at my office" to "Office",
            "I'll check when I get to work" to "Office", "on reaching office I'll mail it" to "Office", "i will reach home and call you" to "Home",
            "ghar pahunch ke bhejta hu" to "Home", "ghar jaake karunga" to "Home", "ghar pohoch kar call karungi" to "Home",
            "office pahuchte hi bhej dunga" to "Office", "gym jaake karta hu" to "Gym", "office aake dekhta hu" to "Office",
            "jab ghar pahunchunga tab bhej dunga" to "Home", "clg pahunch ke bata dunga" to "College",
            "घर पहुंच कर भेज दूंगा" to "Home", "ऑफिस जाकर भेजूंगी" to "Office",
            "I'll call when I reach mom's house" to "Mom's house", "I'll do it at the gym" to "Gym", "will send it from office" to "Office"
        ).forEach { (message, expected) -> assertEquals(message, expected, place(message)) }
    }

    private val romanHindi = mapOf(
        "ghar jaake karunga" to "Home", "ghar jake karunga" to "Home", "ghar ja ke krunga" to "Home", "ghar jaa kar karungi" to "Home",
        "ghr jaake krta hu" to "Home", "ghar jaakar call karunga" to "Home", "ghar aake batata hu" to "Home", "main ghar jaake karunga" to "Home",
        "ghar jaunga to karunga" to "Home", "ghar jaungi tab bhej dungi" to "Home", "ghar jaate hi karunga" to "Home", "ghar pe karunga" to "Home",
        "ghar pahuch ke kar dunga" to "Home", "ghar pohonch kar bhejta hu" to "Home", "ghar pahunchke bata dunga" to "Home",
        "gym jaake karta hu" to "Gym", "gym jake karta hoon" to "Gym", "gym ja kar karti hu" to "Gym", "gym me karunga" to "Gym", "jim jaake karunga" to "Gym",
        "college mein karunga" to "College", "college me karta hu" to "College", "clg jaake karunga" to "College", "college pahunch ke submit karunga" to "College",
        "office jaake bhejta hu" to "Office", "office pe dekhta hu" to "Office", "office se bhej dunga" to "Office", "ofc jaake karti hu" to "Office"
    )

    @Test
    fun hindiInEnglishLettersIsCaughtEndToEnd() {
        val detector = RuleBasedCommitmentDetector()
        romanHindi.forEach { (message, expected) ->
            assertEquals(message, expected, place(message))
            assertNotNull("not detected: $message", detector.detect(message, atPlace = true))
        }
        listOf("ghar se nikal ke karunga", "tum ghar jaao", "ghar ka kaam karunga", "office ka kaam karta hu", "college ki fees bhar dunga")
            .forEach { assertNull(it, place(it)) }
        // Found as a place, but not a promise.
        listOf("ghar jaake kiya tha", "ghar jaake kar dena", "college mein kya karna hai", "ghar jaake nahi karunga", "gym jaake karoge?")
            .forEach { assertNull(it, detector.detect(it, atPlace = true)) }
    }

    @Test
    fun typosInThePlaceStillCount() {
        mapOf(
            "ghur pahuch kar karunga" to "Home", "gahr jaake karunga" to "Home", "ghaar pahunch ke karunga" to "Home", "ghrr jake krunga" to "Home",
            "ill do it when i reach hom" to "Home", "ofice jaake bhejta hu" to "Office", "offcie pahuch ke karunga" to "Office",
            "will do once i reach collge" to "College", "colege jaake karunga" to "College", "gim jaake karunga" to "Gym",
            "ghar pauch ke karunga" to "Home", "ghar phuch kar karunga" to "Home", "ghar pahoch kr karunga" to "Home",
            "ghar pahunch kar ke karunga" to "Home", "ghar puhuch ke karunga" to "Home", "ghar pahonch kar karunga" to "Home"
        ).forEach { (message, expected) ->
            assertEquals(message, expected, place(message))
            assertNotNull("not detected: $message", RuleBasedCommitmentDetector().detect(message, atPlace = true))
        }
        listOf("ghat jaake karunga", "I'll call once I get hope", "char baje karunga", "ghor kalyug hai", "kar jaake karunga", "ghar puch ke batata hu", "office pooch kar batata hu").forEach { assertNull(it, place(it)) }
    }

    @Test
    fun ignoresOtherPeoplesArrivalsAndLeaving() {
        listOf(
            "I'll call you when you reach home", "will call when he gets home", "I'll call when I leave office", "office se nikal ke call karunga",
            "I'll do homework tonight", "will send the office file", "gym is great, will do it", "I'll send the home loan papers",
            "tum ghar pahunch jao fir call karunga".replace("pahunch jao", "ho"), "I'll go after gym"
        ).forEach { assertNull(it, place(it)) }
    }

    @Test
    fun aBareAtIsOnlyAPlaceWhenThereIsNoTime() {
        assertNull(place("I'll meet you at the gym at 5", hasTime = true))
        assertNull(place("I'll be in the office at 5", hasTime = true))
        listOf("ill do it in the gym", "I'll do it in gym", "will finish it in the office", "I'll call you from inside the college").forEach { assertNotNull(it, place(it)) }
        // End to end: the place also makes it a promise.
        listOf("ill do it in the gym", "I'll stretch in the gym").forEach { assertNotNull(it, RuleBasedCommitmentDetector().detect(it, atPlace = true)) }
        assertEquals("Office", place("kal office pahunch ke bhej dunga", hasTime = true))
    }

    @Test
    fun aPlaceCountsAsATimeForPromises() {
        val detector = RuleBasedCommitmentDetector()
        listOf(
            "ill stretch once i reach gym", "I'm going to water the plants when I get home", "ghar pahunch ke dekhta hu",
            "office jaake print nikalunga", "ill do it once i reach gym"
        ).forEach { assertNotNull(it, detector.detect(it, atPlace = true)) }
        listOf("did you call when you got home?", "I won't do it when I reach gym", "roz gym jaake stretch karta hu", "I went home and slept")
            .forEach { assertNull(it, detector.detect(it, atPlace = true)) }
    }

    @Test
    fun arrivalNeedsHavingBeenAway() {
        assertEquals(ArrivalRule.Result.ALREADY_THERE, ArrivalRule.check(20f, 15f, 150, wasAway = false))
        assertEquals(ArrivalRule.Result.ARRIVED, ArrivalRule.check(20f, 15f, 150, wasAway = true))
        assertEquals(ArrivalRule.Result.AWAY, ArrivalRule.check(900f, 50f, 150, wasAway = false))
        // Too close to call, or too vague a fix.
        assertEquals(ArrivalRule.Result.UNSURE, ArrivalRule.check(180f, 60f, 150, wasAway = true))
        assertEquals(ArrivalRule.Result.UNSURE, ArrivalRule.check(50f, 1500f, 150, wasAway = true))
    }

    private fun leaving(message: String) = PlaceMatcher.trigger(message, places, hasTime = false)?.takeIf { it.leaving }?.let { if (it.index == PlaceMatcher.HERE) "here" else places[it.index] }

    @Test
    fun findsTheSendersLeaving() {
        mapOf(
            "I'll call you when I leave office" to "Office", "will text once i leave the gym" to "Gym", "ill send it after leaving home" to "Home",
            "I'll do it when I get out of college" to "College", "will call on my way back from office" to "Office", "I'll ping when I leave from office" to "Office",
            "ghar se nikal ke call karunga" to "Home", "office se nikalte hi bhej dunga" to "Office", "gym se nikal kar msg karti hu" to "Gym",
            "ofc se nikalke batata hu" to "Office", "घर से निकलकर फोन करूंगा" to "Home",
            "I'll call you when I leave" to "here", "will text you once I leave for the station" to "here", "when i leave ill send it" to "here",
            "I'll message on my way out" to "here", "nikalte hi call karta hu" to "here", "jab niklunga tab bata dunga" to "here",
            "main nikal ke bhejta hu" to "here", "निकलते ही फोन करूंगी" to "here"
        ).forEach { (message, expected) -> assertEquals(message, expected, leaving(message)) }
    }

    @Test
    fun leavingIsNotEverythingWithLeaveInIt() {
        listOf(
            "I'll leave it on your desk", "leave me alone", "paise nikal ke dunga", "when you leave office call me", "will do it when I leave school",
            "I'll leave a message for him", "once I reach gym I'll call", "ghar pahunch ke bhejta hu", "I'll do it before I leave"
        ).forEach { assertNull(it, leaving(it)) }
        // Arriving is the later step, so it wins.
        assertEquals(PlaceMatcher.Trigger(places.indexOf("Home"), leaving = false), PlaceMatcher.trigger("once I leave office and reach home I'll call", places, false))
        assertEquals(PlaceMatcher.Trigger(places.indexOf("Office"), leaving = false), PlaceMatcher.trigger("ghar se nikal ke office pahunch ke call karunga", places, false))
    }

    @Test
    fun leavingNeedsHavingBeenInside() {
        assertEquals(ArrivalRule.Leaving.INSIDE, ArrivalRule.leaving(20f, 15f, 150, wasInside = false))
        assertEquals(ArrivalRule.Leaving.NOT_YET, ArrivalRule.leaving(900f, 50f, 150, wasInside = false))
        assertEquals(ArrivalRule.Leaving.LEFT, ArrivalRule.leaving(900f, 50f, 150, wasInside = true))
        // Near the edge, or a vague fix, isn't leaving yet.
        assertEquals(ArrivalRule.Leaving.NOT_YET, ArrivalRule.leaving(250f, 120f, 150, wasInside = true))
    }

    @Test
    fun readsCopiedCoordinates() {
        assertEquals(12.9716 to 77.5946, Coordinates.parse("12.9716, 77.5946"))
        assertEquals(12.5 to 77.6, Coordinates.parse("https://www.google.com/maps/place/Gym/@12.97,77.59,17z/data=!3m1!3d12.5!4d77.6"))
        assertEquals(-33.86 to 151.2, Coordinates.parse("(-33.86,151.20)"))
        assertNull(Coordinates.parse("my gym"))
        assertNull(Coordinates.parse("95.123, 20.456"))
    }

    /** The 2.0 tour shows these messages, so they must really work. */
    @Test
    fun theTourMessagesWork() {
        val detector = RuleBasedCommitmentDetector()
        com.satyam.whatsappbot.WhatsNewTour.scenes.forEach { scene ->
            val trigger = PlaceMatcher.trigger(scene.message, places, hasTime = false)
            assertNotNull(scene.message, trigger)
            trigger!!
            val leaving = scene.move != com.satyam.whatsappbot.WhatsNewTour.Move.ARRIVE
            assertEquals(scene.message, leaving, trigger.leaving)
            assertEquals(scene.message, if (scene.place == "Here") PlaceMatcher.HERE else places.indexOf(scene.place), trigger.index)
            assertNotNull(scene.message, detector.detect(scene.message, atPlace = true))
        }
    }
}
