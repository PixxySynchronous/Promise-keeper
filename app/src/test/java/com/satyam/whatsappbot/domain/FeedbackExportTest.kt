package com.satyam.whatsappbot.domain

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedbackExportTest {
    @Test
    fun exportIsValidJsonWithTextAndSourceOnly() {
        val items = listOf(
            FeedbackExport.FalseAlarm("ok fatty", "semantic AI (0.99)", "2026-10-19T16:01:12"),
            FeedbackExport.FalseAlarm("he said \"I'll send\"\nnew line \\ slash\ttab", "will send", "2026-10-19T16:02:00"),
            FeedbackExport.FalseAlarm("कल मिलते हैं 😀", "semantic AI (0.81)", "2026-10-19T16:03:00")
        )
        val missed = listOf(FeedbackExport.Missed("pakka \"kal\"", "2026-10-19T16:04:00"))
        val json = FeedbackExport.toJson(items, missed, appVersion = "1.1", exportedAt = "2026-10-19T16:30:00")
        val root = JsonParser.parseString(json).asJsonObject
        assertEquals("promise-keeper-feedback", root.get("format").asString)
        val messages = root.getAsJsonArray("false_alarms").map { it.asJsonObject }
        assertEquals(items.map { it.text }, messages.map { it.get("text").asString })
        assertEquals(items.map { it.detectedBy }, messages.map { it.get("detected_by").asString })
        // Only text, source and time: no contact or other personal fields.
        messages.forEach { assertEquals(setOf("text", "detected_by", "detected_at"), it.keySet()) }
        val promises = root.getAsJsonArray("missed_promises").map { it.asJsonObject }
        assertEquals(missed.map { it.text }, promises.map { it.get("text").asString })
        promises.forEach { assertEquals(setOf("text", "added_at"), it.keySet()) }
        assertFalse(json.contains("contact"))
    }

    @Test
    fun emptyExportIsValid() {
        val root = JsonParser.parseString(FeedbackExport.toJson(emptyList(), emptyList(), "1.1", "2026-10-19T16:30:00")).asJsonObject
        assertEquals(0, root.getAsJsonArray("false_alarms").size())
        assertEquals(0, root.getAsJsonArray("missed_promises").size())
    }
}
