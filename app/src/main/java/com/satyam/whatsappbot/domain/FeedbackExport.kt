package com.satyam.whatsappbot.domain

/**
 * Builds the file users share to help improve detection: the false alarms and the missed promises, in separate lists.
 * It contains only the message text, what flagged it and when, never the contact name. tools/train_semantic_head.py
 * reads these files from tools/contributed/.
 */
object FeedbackExport {
    const val FORMAT = "promise-keeper-feedback"

    data class FalseAlarm(val text: String, val detectedBy: String, val detectedAt: String)
    data class Missed(val text: String, val addedAt: String)

    fun toJson(falseAlarms: List<FalseAlarm>, missed: List<Missed>, appVersion: String, exportedAt: String): String = buildString {
        append("{\n")
        append("  \"format\": ").append(quote(FORMAT)).append(",\n")
        append("  \"version\": 2,\n")
        append("  \"app_version\": ").append(quote(appVersion)).append(",\n")
        append("  \"exported_at\": ").append(quote(exportedAt)).append(",\n")
        append("  \"false_alarms\": ")
        list(falseAlarms.map { listOf("text" to it.text, "detected_by" to it.detectedBy, "detected_at" to it.detectedAt) })
        append(",\n  \"missed_promises\": ")
        list(missed.map { listOf("text" to it.text, "added_at" to it.addedAt) })
        append("\n}\n")
    }

    private fun StringBuilder.list(items: List<List<Pair<String, String>>>) {
        if (items.isEmpty()) {
            append("[]")
            return
        }
        items.joinTo(this, ",\n", "[\n", "\n  ]") { fields ->
            fields.joinToString(", ", "    {", "}") { (name, value) -> quote(name) + ": " + quote(value) }
        }
    }

    private fun quote(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when {
                ch == '"' -> append("\\\"")
                ch == '\\' -> append("\\\\")
                ch == '\n' -> append("\\n")
                ch == '\r' -> append("\\r")
                ch == '\t' -> append("\\t")
                ch < ' ' -> append("\\u%04x".format(ch.code))
                else -> append(ch)
            }
        }
        append('"')
    }
}
