package com.satyam.whatsappbot.domain

/**
 * Tells "ill" (I'll, typed without the apostrophe) from "ill" (sick): "ill send it" becomes "i'll send it", and
 * "cuz ill" or "im ill today" becomes "sick". Both the rules and the model see the result. Expects lowercase.
 * Keep the patterns identical to clarify_ill in tools/train_semantic_head.py, so the app matches the training.
 */
object IllWord {
    private val SICK = Regex(
        // "im ill", "was really ill", "feeling ill"
        "(?<=\\b(?:am|i'm|im|is|are|was|were|be|been|feel|feels|feeling|felt|fell|fall|falling|getting|he's|she's|mentally|seriously|critically|very)\\s)" +
            "(?:(so|very|really|too|still|quite|also)\\s+)?\\bill\\b" +
            // "cuz ill", "mom ill", "ill and tired", "ill today so can't come"
            "|\\bill\\b(?=\\s*[.!?,]*\\s*$|\\s+(?:and|but|with|since|from|people|person|patients?|health)\\b" +
            "|\\s+(?:today|rn|now|again|yesterday|yaar|bro|bhai)\\s*(?:$|[.,!]|(?:so|and|but|cuz|can't|cant)\\b))"
    )
    private val I_WILL = Regex("\\bill\\b")

    fun clarify(lowercase: String): String = lowercase.replace("’", "'").replace(SICK, "sick").replace(I_WILL, "i'll")
}
