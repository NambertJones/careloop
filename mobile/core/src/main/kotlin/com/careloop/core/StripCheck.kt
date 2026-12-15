package com.careloop.core

/** Compares text read from a medicine strip with the approved prescription. Only an exact name can be a match. */
object StripCheck {
    enum class Verdict { MATCH, CHECK_STRENGTH, WRONG_STRENGTH, WRONG_MEDICINE, DUPLICATE, UNSURE }

    data class Result(val verdict: Verdict, val medicine: Medicine? = null, val seen: String = "")

    private val strengthRx = Regex("(?<![\\d.])(\\d{1,4}(?:\\.\\d+)?)\\s*(mg|mcg|g)(?![a-z])", RegexOption.IGNORE_CASE)
    private val numberRx = Regex("(?<![\\d.])\\d{1,4}(?:\\.\\d+)?(?![\\d.])")

    /** [scanned] holds the brand already confirmed for each medicine id in this plan. */
    fun check(p: Prescription, ocr: String, scanned: Map<String, String> = emptyMap()): Result {
        val text = ocr.replace('\n', ' ')
        val drugs = Drugs.mentions(text).map { it.drug }.distinct()
        if (drugs.isEmpty()) {
            val unlisted = p.medicines.firstOrNull { m ->
                Drugs.find(m.name) == null && m.name.length >= 4 &&
                    Regex("(?<![a-z])${Regex.escape(m.name)}(?![a-z])", RegexOption.IGNORE_CASE).containsMatchIn(text)
            }
            return unlisted?.let { strength(it, text, it.name) } ?: Result(Verdict.UNSURE)
        }
        // A brand and its printed ingredients describe one strip, so compare the full ingredient set.
        val contents = drugs.flatMap { it.generics }.toSet()
        val brand = (drugs.firstOrNull { it.name.lowercase() !in it.generics } ?: drugs.first()).name
        val match = p.medicines.firstOrNull { Drugs.find(it.name)?.generics == contents }
            ?: return Result(Verdict.WRONG_MEDICINE, seen = drugs.joinToString(" + ") { it.name }.takeIf { brand.lowercase() in contents } ?: brand)
        val earlier = scanned[match.id]
        if (earlier != null && !earlier.equals(brand, ignoreCase = true)) return Result(Verdict.DUPLICATE, match, brand)
        return strength(match, text, brand)
    }

    private fun strength(m: Medicine, text: String, seen: String): Result {
        val want = strengthRx.find(m.strength)?.let(::milligrams) ?: return Result(Verdict.CHECK_STRENGTH, m, seen)
        val printed = strengthRx.findAll(text).map(::milligrams).toSet()
        // "DOLO-650" prints the strength without a unit, straight after the name.
        val bare = numberRx.find(text.substring((text.indexOf(seen, ignoreCase = true) + seen.length).coerceIn(0, text.length)).take(6))
            ?.value?.toDouble()
        return when {
            printed == setOf(want) -> Result(Verdict.MATCH, m, seen)
            printed.isEmpty() && bare == want -> Result(Verdict.MATCH, m, seen)
            printed.isEmpty() || want in printed -> Result(Verdict.CHECK_STRENGTH, m, seen)
            else -> Result(Verdict.WRONG_STRENGTH, m, "$seen ${strengthRx.find(text)!!.value}")
        }
    }

    private fun milligrams(m: MatchResult): Double {
        val n = m.groupValues[1].toDouble()
        return when (m.groupValues[2].lowercase()) { "mcg" -> n / 1000; "g" -> n * 1000; else -> n }
    }

    fun message(r: Result, l: Lang): String {
        val n = r.medicine?.let { "${it.name} ${it.strength}".trim() }.orEmpty()
        return when (r.verdict) {
            Verdict.MATCH -> pick(l, "This matches your plan: $n", "இது உங்கள் திட்டத்தில் உள்ள மருந்து: $n", "यह आपकी योजना की दवा है: $n")
            Verdict.CHECK_STRENGTH -> pick(l, "The name matches $n, but I can't confirm the strength. Ask your pharmacist.", "பெயர் $n உடன் பொருந்துகிறது, ஆனால் அளவை உறுதிசெய்ய முடியவில்லை. மருந்தாளரிடம் கேட்கவும்.", "नाम $n से मिलता है, पर मात्रा पक्की नहीं हुई। फार्मासिस्ट से पूछें।")
            Verdict.WRONG_STRENGTH -> pick(l, "Do not take it yet. This is ${r.seen}, but your plan says $n. Ask your pharmacist.", "இப்போது எடுக்க வேண்டாம். இது ${r.seen}, ஆனால் உங்கள் திட்டத்தில் $n உள்ளது. மருந்தாளரிடம் கேட்கவும்.", "अभी न लें। यह ${r.seen} है, पर योजना में $n है। फार्मासिस्ट से पूछें।")
            Verdict.WRONG_MEDICINE -> pick(l, "Do not take it yet. ${r.seen} is not in your plan. Ask your pharmacist.", "இப்போது எடுக்க வேண்டாம். ${r.seen} உங்கள் திட்டத்தில் இல்லை. மருந்தாளரிடம் கேட்கவும்.", "अभी न लें। ${r.seen} आपकी योजना में नहीं है। फार्मासिस्ट से पूछें।")
            Verdict.DUPLICATE -> pick(l, "Do not take both. ${r.seen} is the same medicine as one you already scanned. Ask your pharmacist.", "இரண்டையும் எடுக்க வேண்டாம். ${r.seen} நீங்கள் ஏற்கனவே ஸ்கேன் செய்த அதே மருந்து. மருந்தாளரிடம் கேட்கவும்.", "दोनों न लें। ${r.seen} वही दवा है जो आप पहले स्कैन कर चुके हैं। फार्मासिस्ट से पूछें।")
            Verdict.UNSURE -> pick(l, "I can't tell what this is. Try again in better light, or ask your pharmacist.", "இது என்ன மருந்து என்று தெரியவில்லை. நல்ல வெளிச்சத்தில் மீண்டும் முயலவும் அல்லது மருந்தாளரிடம் கேட்கவும்.", "यह कौन-सी दवा है, पता नहीं चला। अच्छी रोशनी में फिर कोशिश करें या फार्मासिस्ट से पूछें।")
        }
    }
}
