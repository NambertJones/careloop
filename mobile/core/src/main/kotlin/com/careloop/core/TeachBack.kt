package com.careloop.core

/** Compares what the patient said with the approved prescription, by rule. */
object TeachBack {
    enum class Verdict { CORRECT, INCOMPLETE, WRONG, NOT_UNDERSTOOD }

    data class Result(val verdict: Verdict, val missing: Set<Slot> = emptySet(), val extra: Set<Slot> = emptySet())

    fun check(m: Medicine, answer: String): Result {
        val said = Phrases.timing(answer)
        val food = Phrases.food(answer)
        val amount = Phrases.amount(answer)
        if (said.slots.isEmpty() && food == null && amount.isEmpty()) {
            return Result(if (m.asNeeded && Phrases.asNeeded(answer)) Verdict.CORRECT else Verdict.NOT_UNDERSTOOD)
        }
        // "Twice a day" may have the right count but not the times, so it can be incomplete, never correct.
        val slots = if (said.assumed) emptySet() else said.slots.keys
        val countWrong = said.assumed && said.slots.size != m.doses.size
        val missing = m.doses.keys - slots
        val extra = slots - m.doses.keys
        val foodWrong = m.food != null && food != null && food != m.food
        val foodMissing = m.food != null && food == null
        val amountWrong = said.slots.any { (slot, a) -> a.isNotEmpty() && m.doses[slot]?.let { it != a } == true } ||
            (amount.isNotEmpty() && m.doses.isNotEmpty() && amount !in m.doses.values)
        val verdict = when {
            extra.isNotEmpty() || foodWrong || amountWrong || countWrong -> Verdict.WRONG
            missing.isNotEmpty() || foodMissing -> Verdict.INCOMPLETE
            else -> Verdict.CORRECT
        }
        return Result(verdict, missing, extra)
    }

    fun question(m: Medicine, l: Lang) = pick(l,
        "How will you take ${m.name}? Tell me the times, how much, and before or after food.",
        "${m.name} எப்படி எடுத்துக்கொள்வீர்கள்? எந்த வேளை, எவ்வளவு, சாப்பிடும் முன்பா பிறகா என்று சொல்லுங்கள்.",
        "${m.name} कैसे लेंगे? किस समय, कितनी, और खाने से पहले या बाद में, बताइए।")

    /** Unless the answer was right, feedback ends by repeating the approved instruction. */
    fun feedback(m: Medicine, r: Result, l: Lang): String = when (r.verdict) {
        Verdict.CORRECT -> pick(l, "That's right. Well done.", "சரியாகச் சொன்னீர்கள். மிக நன்று.", "बिल्कुल सही। बहुत अच्छे।")
        Verdict.INCOMPLETE -> pick(l, "Almost. Please listen once more.", "கிட்டத்தட்ட சரி. இன்னொரு முறை கேளுங்கள்.", "लगभग सही। एक बार फिर सुनिए।") + " " + Plan.medicine(m, l)
        Verdict.WRONG -> pick(l, "Not quite. This is the correct way.", "அப்படி இல்லை. சரியான முறை இது.", "ऐसा नहीं। सही तरीका यह है।") + " " + Plan.medicine(m, l)
        Verdict.NOT_UNDERSTOOD -> pick(l, "I couldn't follow that. Please listen, then tell me again.", "எனக்குப் புரியவில்லை. கேட்டுவிட்டு மீண்டும் சொல்லுங்கள்.", "समझ नहीं आया। सुनकर फिर बताइए।") + " " + Plan.medicine(m, l)
    }
}
