package com.careloop.core

/**
 * Turns dictated or typed notes into a draft using rules only. It works offline with no model, and it is also
 * the check on what a language model proposes: a value is kept only if the doctor's words contain it.
 */
object DictationParser {
    private val I = RegexOption.IGNORE_CASE
    private val sentenceEnd = Regex("[।!?\\n]+|\\.(?!\\d)")
    private val clauseEnd = Regex("[,;]")
    private val abbreviations = Regex("(?<![a-z])(tab|cap|syp|inj|dr|mr|mrs)\\.", I)
    private val followUp = Regex(
        "follow[ -]?up|(?<![a-z])review|come back (?:after|in)|see me|next visit|(?:kazh?i(?:chu|ththu)|ap+[ua]?ram) (?:va|vaanga)|" +
            "கழித்து|மீண்டும் (?:வர|வா)|திரும்ப வ|बाद (?:आना|आइए|आएं|आएँ|दिखा)|फिर (?:आना|आइए|दिखा)", I)
    private val danger = Regex(
        "hospital|emergency|immediately|come back if|(?<![a-z])if(?![a-z])|aa?spath?iri|udane|ஆஸ்பத்திரி|மருத்துவமனை|உடனே|வந்தால்|இருந்தால்|" +
            "अस्पताल|तुरंत|अगर|aspatal|(?<![a-z])agar(?![a-z])", I)
    private val avoid = Regex(
        "avoid|(?<![a-z])no(?![a-z])|don'?t|do not|reduce|(?<![a-z])less(?![a-z])|limit|(?<![a-z])stop|restrict|vendaa?m|kammi|thavir|" +
            "தவிர்|வேண்டாம்|குறை|கூடாது|கம்மி|मत(?!\\p{M})|(?<![\\p{L}\\p{M}])न(?![\\p{L}\\p{M}])|नहीं|(?<![\\p{L}\\p{M}])कम(?![\\p{L}\\p{M}])|परहेज|बंद", I)
    private val unknownDrug = Regex("(?<![a-z])(?:tab(?:let)?|cap(?:sule)?|syrup|syp|inj(?:ection)?)\\s+([a-z][a-z-]{3,})", I)
    private val notNames = setOf(
        "after", "before", "twice", "thrice", "once", "daily", "morning", "night", "with", "when", "every", "each",
        "three", "four", "five", "evening", "noon", "afternoon", "for", "saapadu", "sapadu", "iravu", "kaalai", "kaalaila",
    )
    private val strength = Regex("(?<![\\d.])(\\d{1,4}(?:\\.\\d+)?)\\s*(mg|mcg|milli ?grams?|gm|g|iu|மி\\.?கி|எம்ஜி|மில்லிகிராம்|मि\\.?ग्रा|एमजी|मिलीग्राम)(?![a-z])", I)
    private val bareNumber = Regex("^[\\s-]*(\\d{1,4}(?:\\.\\d+)?)(?![\\d.]|\\s*[-–]\\s*\\d|\\s*(?:ml|days?|times|tab|cap|week|month))", I)
    private val diagnosis = Regex("(?:diagnosis(?: is)?|diagnosed with|suffering from|case of|patient has)[:\\s]+([^.,;\\n।]{3,60})", I)
    private val condition = Regex(
        "fever|infection|(?<![a-z])(?:cough|cold|flu|pain|ache|asthma|allergy|migraine|diabetes|anaemia|anemia|ulcer)(?![a-z])|hypertension|pressure|diarrh|" +
            "[a-z]{3,}(?:itis|aemia|emia)(?![a-z])|kaa?ychal|kaa?ichal|bukhar|காய்ச்சல்|சளி|இருமல்|வலி|சர்க்கரை|रक्तचाप|बुखार|खांसी|खाँसी|ज़ुकाम|जुकाम|दर्द|मधुमेह", I)
    private val forms = listOf(
        Form.SYRUP to "syrup|(?<![a-z])syp(?![a-z])|சிரப்|सिरप",
        Form.CAPSULE to "capsule|(?<![a-z])cap(?![a-z])|கேப்ஸ்யூல்|कैप्सूल",
        Form.DROPS to "(?<![a-z])drops|சொட்டு|ड्रॉप",
        Form.OINTMENT to "ointment|(?<![a-z])cream|களிம்பு|मरहम",
        Form.INJECTION to "injection|(?<![a-z])inj(?![a-z])|ஊசி|इंजेक्शन",
        Form.INHALER to "inhaler|(?<![a-z])puff|இன்ஹேலர்|इनहेलर",
        Form.TABLET to "tablet|(?<![a-z])tab(?![a-z])|maa?thirai|மாத்திரை|गोली",
    ).map { it.first to Regex(it.second, I) }

    fun parse(input: String, lang: Lang = Lang.TA): Prescription {
        val text = Spoken.clean(input).replace(abbreviations, "$1 ")
        val meds = mutableListOf<Medicine>()
        val dos = mutableListOf<Advice>()
        val donts = mutableListOf<Advice>()
        val flags = mutableListOf<Advice>()
        var review: Int? = null
        var named = diagnosis.find(text)?.groupValues?.get(1)?.trim().orEmpty()

        for (sentence in text.split(sentenceEnd).flatMap(::splitRunOn).map { it.trim() }.filter { it.isNotEmpty() }) {
            val found = drugSpans(sentence)
            val redFlags = if (danger.containsMatchIn(sentence)) AdviceCatalog.hits(AdviceKind.RED_FLAG, sentence) else emptyList()
            when {
                found.isNotEmpty() -> found.forEachIndexed { i, span ->
                    // A time said before the first drug ("காலையில் Dolo") belongs to it.
                    val from = if (i == 0) 0 else span.start
                    val to = found.getOrNull(i + 1)?.start ?: sentence.length
                    // Advice tacked on after a drug is advice, not dosing.
                    val (advice, dosing) = sentence.substring(from, to).split(clauseEnd)
                        .partition { c -> Drugs.mentions(c).isEmpty() && !Phrases.saysAnything(c) && isAdvice(c) }
                    meds += medicine("m${meds.size + 1}", span, sentence.substring(span.end, to), dosing.joinToString(","))
                    adviceFrom(advice, dos, donts)
                }
                redFlags.isNotEmpty() -> redFlags.forEach { flags += Advice(it.code) }
                followUp.containsMatchIn(sentence) -> review = Phrases.days(sentence) ?: review
                isAdvice(sentence) -> adviceFrom(sentence.split(clauseEnd), dos, donts)
                // "Viral fever." said on its own before any medicine is the diagnosis.
                meds.isEmpty() && named.isEmpty() && sentence.split(Regex("\\s+")).size <= 6 && condition.containsMatchIn(sentence) -> named = sentence
                // Dosing for a name that wasn't recognised. It must not be added to the medicine before it.
                heardName(sentence).isNotEmpty() && saysDose(sentence) -> {
                    val amount = strength.find(sentence)
                    val heard = sentence.substring(0, amount?.range?.first ?: sentence.length)
                    meds += medicine("m${meds.size + 1}", Span("", null, 0, 0), sentence.substring(amount?.range?.first ?: 0), sentence)
                        .copy(heard = heardName(heard).ifEmpty { heardName(sentence) })
                }
                meds.isNotEmpty() && Phrases.saysAnything(sentence) -> meds[meds.lastIndex] = meds.last().fillFrom(sentence)
            }
        }
        return Prescription(
            lang = lang, diagnosis = named, medicines = meds,
            dos = dos.distinct(), donts = donts.distinct(), redFlags = flags.distinct(), followUpDays = review,
        )
    }

    private val filler = Regex("(?<![\\p{L}\\p{M}])(?:a|an|and|the|this|that|it|is|to|be|of|in|at|on|for|or|with|then|also|take|taken|taking|give|given|continue|same|only|please|per|every|each|once|" +
        "daily|times?|day|start|dose|regularly|tab(?:let)?s?|cap(?:sule)?s?|syrup|inj(?:ection)?|mg|ml|milli|grams?|won't|next|second|third|" +
        "எடுங்க|எடுக்கவும்|சாப்பிடுங்க|சாப்பிடவும்|போடுங்க|கொடுங்க|மாத்திரை|இந்த|அது|लें|लीजिए|लेना|है|और|की|का|के|दवा|गोली)(?![\\p{L}\\p{M}])", I)

    /** Words in a dosing sentence that are not dosing: most likely a medicine name the speech model misspelt. */
    private fun heardName(s: String): String {
        val left = filler.replace(Phrases.strip(strength.replace(s, " ")), " ").replace(Regex("[^\\p{L}\\p{M}\\d-]+"), " ").trim()
        return if (left.count { it.isLetter() } >= 4) left else ""
    }

    private val loneNumber = Regex("(?<![\\d.])\\d{2,4}(?![\\d.])")
    private fun saysDose(s: String) = strength.containsMatchIn(s) || Phrases.amount(s).isNotEmpty() || (loneNumber.containsMatchIn(Phrases.strip(s)) && Phrases.timing(s).slots.isNotEmpty())

    /** Speech often has no full stops. A second strength with an unrecognised name before it starts a new medicine. */
    private fun splitRunOn(s: String): List<String> {
        val known = Drugs.mentions(s)
        val cuts = mutableListOf(0)
        for (m in strength.findAll(s)) {
            val from = maxOf(cuts.last(), known.lastOrNull { it.end <= m.range.first }?.end ?: 0)
            val gap = s.substring(from, m.range.first)
            val cut = from + Phrases.lastEnd(gap)
            if (cut > from && heardName(s.substring(cut, m.range.first)).isNotEmpty()) cuts += cut
        }
        return cuts.mapIndexed { i, c -> s.substring(c, cuts.getOrElse(i + 1) { s.length }) }
    }

    private data class Span(val name: String, val drug: Drug?, val start: Int, val end: Int)

    private fun drugSpans(s: String): List<Span> {
        val known = Drugs.mentions(s).map { Span(it.drug.name, it.drug, it.start, it.end) }
        val unknown = unknownDrug.findAll(s).mapNotNull { m ->
            val g = m.groups[1]!!
            val overlaps = known.any { g.range.first < it.end && it.start <= g.range.last }
            if (g.value.lowercase() in notNames || overlaps) null
            else Span(g.value.replaceFirstChar { it.uppercase() }, null, g.range.first, g.range.last + 1)
        }
        return (known + unknown).sortedBy { it.start }
    }

    private fun medicine(id: String, span: Span, afterName: String, segment: String): Medicine {
        val stated = strength.find(afterName)?.let { "${it.groupValues[1]} ${unit(it.groupValues[2])}" }
        // "Dolo 650": the unit is only filled in when that drug is listed in that strength.
        val bare = bareNumber.find(afterName)?.groupValues?.get(1)
            ?.takeIf { span.drug?.strengths?.contains(it) == true }?.let { "$it mg" }
        val form = forms.firstOrNull { it.second.containsMatchIn(segment) }?.first ?: span.drug?.form ?: Form.TABLET
        return Medicine(id, span.name, stated ?: bare ?: "", form).fillFrom(segment)
    }

    private fun Medicine.fillFrom(s: String): Medicine {
        val amount = Phrases.amount(s)
        val merged = if (doses.isEmpty()) Phrases.timing(s).slots else doses.mapValues { it.value.ifBlank { amount } }
        return copy(
            doses = merged, food = food ?: Phrases.food(s), days = days ?: Phrases.days(s),
            asNeeded = asNeeded || Phrases.asNeeded(s),
        )
    }

    private fun unit(u: String) = when (u.lowercase()) { "mcg" -> "mcg"; "g", "gm" -> "g"; "iu" -> "IU"; else -> "mg" }

    private fun isAdvice(s: String) = avoid.containsMatchIn(s) ||
        AdviceCatalog.hits(AdviceKind.DO, s).isNotEmpty() || AdviceCatalog.hits(AdviceKind.DONT, s).isNotEmpty()

    /** Polarity matters: "reduce water" must never become "drink plenty of water". Unclear clauses stay verbatim. */
    private fun adviceFrom(clauses: List<String>, dos: MutableList<Advice>, donts: MutableList<Advice>) {
        var avoiding = false
        for (clause in clauses.map { it.trim() }.filter { it.isNotEmpty() }) {
            val doHits = AdviceCatalog.hits(AdviceKind.DO, clause)
            val dontHits = AdviceCatalog.hits(AdviceKind.DONT, clause)
            // "avoid oily food, spicy food": the second item inherits the first one's "avoid".
            avoiding = avoid.containsMatchIn(clause) || (avoiding && doHits.isEmpty())
            when {
                avoiding && dontHits.isNotEmpty() && doHits.isEmpty() -> dontHits.forEach { donts += Advice(it.code) }
                !avoiding && doHits.isNotEmpty() && dontHits.isEmpty() -> doHits.forEach { dos += Advice(it.code) }
                avoiding -> donts += Advice(text = clause)
                doHits.isNotEmpty() || dontHits.isNotEmpty() -> dos += Advice(text = clause)
            }
        }
    }
}
