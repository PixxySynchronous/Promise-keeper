package com.satyam.whatsappbot.domain

import java.text.Normalizer

/**
 * Finds "once I reach gym", "ghar pahunch ke", "when I get to the office" in a message, for places the user has saved.
 * Only the sender's own arrival counts: "when you reach home" is about the other person, and "leaving office" isn't
 * an arrival.
 */
object PlaceMatcher {
    /**
     * The index in [placeNames] of the place the sender says they'll arrive at, or null. [hasTime] is whether the
     * message also has a time: then a bare "at the gym" is only where, not when ("meet you at the gym at 5").
     */
    fun find(message: String, placeNames: List<String>, hasTime: Boolean): Int? {
        val text = normalize(message)
        // Longest name first, so "dad's office" wins over "office".
        val order = placeNames.indices.sortedByDescending { placeNames[it].length }
        return order.firstOrNull { index -> names(placeNames[index]).let { it.isNotEmpty() && arrives(text, pattern(it), !hasTime) } }
            // Then typos ("ghur pahuch kar", "offcie jaake"), only next to a word that says arriving.
            ?: order.firstOrNull { index ->
                val typos = names(placeNames[index]).flatMap { name -> text.split(' ').filter { isTypoOf(it, name) } }
                typos.isNotEmpty() && arrives(text, pattern(typos), allowBareAt = false)
            }
    }

    /** Where a message's reminder rings: arriving at or leaving [index] in the place names, or leaving [HERE]. */
    data class Trigger(val index: Int, val leaving: Boolean)

    /**
     * Arriving or leaving, whichever the message says. With both, a clear arrival wins, since it comes later ("once I
     * leave office and reach home"), but a bare "from office" in "when I leave from office" is the leaving.
     */
    fun trigger(message: String, placeNames: List<String>, hasTime: Boolean): Trigger? {
        val leave = findLeaving(message, placeNames)
        val arrive = find(message, placeNames, hasTime)
        return when {
            leave == null -> arrive?.let { Trigger(it, leaving = false) }
            arrive != null && find(message, placeNames, hasTime = true) != null -> Trigger(arrive, leaving = false)
            else -> reachedNext(message, placeNames)?.let { Trigger(it, leaving = false) } ?: Trigger(leave, leaving = true)
        }
    }

    /** "…leave office and reach home": the place reached after leaving. Only asked when the message also leaves. */
    private fun reachedNext(message: String, placeNames: List<String>): Int? {
        val text = normalize(message)
        return placeNames.indices.sortedByDescending { placeNames[it].length }.firstOrNull { index ->
            names(placeNames[index]).let {
                it.isNotEmpty() && Regex("$EDGE(?:and|then|n)(?: then)? (?:reach(?:ing)?|get(?:ting)? to|go(?:ing)? to|come to|head to)(?: $DETERMINER)* ${pattern(it)}$END").containsMatchIn(text)
            }
        }
    }

    /**
     * The index in [placeNames] of the place the sender says they'll leave ("when I leave office", "ghar se nikal ke"),
     * [HERE] for leaving wherever they are now ("I'll call you when I leave", "nikalte hi bhejta hu"), or null.
     * "When I leave work" without a saved Work is null, not [HERE]: the sender may not be at work yet.
     */
    fun findLeaving(message: String, placeNames: List<String>): Int? {
        val text = normalize(message)
        val order = placeNames.indices.sortedByDescending { placeNames[it].length }
        order.firstOrNull { index -> names(placeNames[index]).let { it.isNotEmpty() && leaves(text, pattern(it)) } }?.let { return it }
        return if (LEAVE_HERE.any { it.containsMatchIn(text) }) HERE else null
    }

    private fun leaves(text: String, place: String): Boolean = listOf(
        "$EDGE$CONNECTOR(?: $SELF)?(?: (?:just|finally|have|am|will))? $LEAVE(?: from)?(?: $DETERMINER)* $place$END",
        "${EDGE}on (?:my|the) way (?:out of|back from|home from)(?: $DETERMINER)* $place$END",
        "$EDGE$place (?:se|sey|s) $HINGLISH_LEAVE$END",
        "$EDGE$place से (?:निकल|निकलते)"
    ).any { Regex(it).containsMatchIn(text) }

    /** One letter wrong, missing, extra or swapped in a word of 4+ letters that starts the same: "ghur", "gahr", "ofice". */
    private fun isTypoOf(word: String, name: String): Boolean {
        if (name.length < 4 || word.length < 3 || word[0] != name[0] || word == name || word in NOT_TYPOS) return false
        if (word.length == name.length) {
            val different = name.indices.filter { word[it] != name[it] }
            return different.size == 1 || (different.size == 2 && different[1] == different[0] + 1 &&
                word[different[0]] == name[different[1]] && word[different[1]] == name[different[0]])
        }
        val (shorter, longer) = if (word.length < name.length) word to name else name to word
        return longer.length == shorter.length + 1 && longer.indices.any { longer.removeRange(it, it + 1) == shorter }
    }

    private fun arrives(text: String, place: String, allowBareAt: Boolean): Boolean {
        val english = "(?:$CONNECTOR(?: $SELF)?(?: (?:just|finally|have|am|will))? $ARRIVE|$CONNECTOR(?: $SELF) (?:at|in)" +
            "|$CONNECTOR (?:at|in)|$SELF(?: will)? (?:reach|get to|get|go|go to|come)(?= [^.]* (?:and|then|n) )|^reach(?:ing)?)" +
            "(?: $DETERMINER)* $place"
        val hinglish = "$place(?: (?:pe|par|mein|me|mai|ko))? $HINGLISH_ARRIVE"
        val devanagari = "$place(?: (?:पर|में))? (?:पहुंच|पहुँच|जाकर|जाके|आकर|जाते ही|आते ही)"
        val patterns = listOf("$EDGE$english$END", "$EDGE$hinglish$END", "$EDGE$devanagari") +
            if (allowBareAt) listOf(
                "$EDGE(?:at|in|inside|from)(?: $DETERMINER)* $place$END",
                // "college mein karunga", "office pe dekhta hu", "ghar se bhej dunga" (but not "ghar se nikal ke").
                "$EDGE$place (?:mein|me|mei|main|mai|m|pe|par|p|pr|se(?! nik))$END"
            ) else emptyList()
        return patterns.any { Regex(it).containsMatchIn(text) }
    }

    /** The saved name and the other words for it. */
    private fun names(name: String): List<String> {
        val own = normalize(name).ifEmpty { return emptyList() }
        return ALIASES.firstOrNull { own in it } ?: listOf(own)
    }

    private fun pattern(names: List<String>) = names.joinToString("|", "(?:", ")") { Regex.escape(it) }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFC).lowercase()
        .replace("’", "'")
        .replace(Regex("\\bi'?m\\b"), "i am").replace(Regex("\\bi'?ll\\b"), "i will").replace(Regex("\\bi'?ve\\b"), "i have")
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}']+"), " ").trim()

    // \b treats Devanagari vowel signs as non-word characters, so edges are spaces or the ends of the text.
    private const val EDGE = "(?:^| )"
    private const val END = "(?= |$)"
    private const val CONNECTOR = "(?:once|when|whenever|as soon as|soon as|after|the moment|jab|jaise hi|on|upon)"
    private const val SELF = "(?:i am|i have|i will|i|we|main|mai)"
    private const val ARRIVE = "(?:reach(?:ed|ing)?(?: to| at)?|get(?:ting)?(?: back)?(?: to)?|got(?: to)?|arriv(?:e|ed|ing)(?: at)?|" +
        "enter(?:ing)?|go(?:ing)?(?: back)?(?: to)?|com(?:e|ing)(?: back)?(?: to)?|am(?: back)?(?: at| in)?|back(?: at| in)?|land(?:ed)?(?: at| in)?)"
    private const val DETERMINER = "(?:the|my|our|apne|apni|mere|meri)"
    // Any spelling of "pahunch" ("pahuch", "pohonch", "phuch", "pauch"), but not "puch"/"pooch", which is asking.
    private const val HINGLISH_ARRIVE = "(?:" +
        "(?:p[auon]*h[auon]*|pa+u+n?)chh?(?: ?(?:ke|kar|kr|k)|t[ea] ?hi|ne (?:ke baad|pe|par)|u|unga|ungi|jau|jaun)?" +
        "|ja+ ?(?:ke|kar|ker|kr|k)|ja+te hi|ja+ne (?:ke baad|pe|par)|a+ ?(?:ke|kar|ker|kr|k)|a+te hi|a+ne (?:ke baad|pe|par)" +
        "|(?:ja|a)+[uo]+n?(?:ga|gi)? (?:tab|to|toh|tb|fir|phir))"

    /** [findLeaving]'s answer for "wherever I am now". */
    const val HERE = -1

    private const val LEAVE = "(?:leave|leaving|left|get out of|getting out of|head out of|heading out of|step out of|walk out of|exit|exiting)"
    private const val HINGLISH_LEAVE = "(?:nikal|nikl|nkl)(?: ?(?:ke|kar|kr|k)|te hi|te waqt|te time|ne ke baad|ne pe|unga|ungi|enge|ta hu|ti hu|ta hoon|ti hoon)?"

    // Leaving with no place named. Only when what follows "leave" can't be a place: the end, "for office", "here",
    // or the rest of the sentence ("when I leave I'll call"). "Nikal ke" alone also means "take out" ("paise nikal
    // ke dunga"), so the Hinglish forms must start the message or follow "jab", "main" or "yahan se".
    private val LEAVE_HERE = listOf(
        "$EDGE$CONNECTOR(?: $SELF)?(?: (?:just|finally|am|will))? (?:leave|leaving|head out|step out|set off|head off)" +
            "(?: from here| here| now| today| tonight| tomorrow)?(?: for [^ ]+| (?:i|we|then|and|n|will|call|text|message|msg|ping|send|tell)(?= |$)|$)",
        "${EDGE}on (?:my|the) way out$END",
        "(?:^|(?:^| )(?:jab|jaise hi|main|mai|yaha se|yahan se|idhar se) )(?:nikal|nikl)(?: ?(?:ke|kar|kr|k)|te hi|te waqt|te time|ne ke baad|ne pe)$END",
        "${EDGE}jab(?: main| mai)? (?:nikal|nikl)(?:unga|ungi|enge|u|oon) (?:tab|to|toh|tb)$END",
        "(?:^|(?:^| )(?:जब|जैसे ही|मैं|यहाँ से|यहां से) )निकल(?:कर|के|ते ही)",
        "जब(?: मैं)? निकलूं?गा"
    ).map(::Regex)

    // Real words one letter away from a place word.
    private val NOT_TYPOS = setOf("hope", "hole", "some", "horse", "word", "worm", "worn", "mouse", "ghat", "cool", "wok", "won")

    // Other words for the places most people save. A saved name on any line also answers to the rest of the line.
    private val ALIASES = listOf(
        listOf("home", "ghar", "ghr", "house", "घर"),
        listOf("office", "work", "workplace", "ofc", "offc", "daftar", "ऑफिस", "ऑफ़िस", "दफ्तर"),
        listOf("gym", "jim", "gim", "jym", "जिम"),
        listOf("college", "clg", "colg", "kollege", "campus", "कॉलेज"),
        listOf("school", "स्कूल"),
        listOf("hostel", "हॉस्टल")
    ).map { line -> line.map { Normalizer.normalize(it, Normalizer.Form.NFC) } }
}
