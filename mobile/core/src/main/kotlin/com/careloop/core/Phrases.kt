package com.careloop.core

/** Timing, food, duration and amount phrases in English, Tamil, Hindi and their spoken Latin spellings. */
object Phrases {
    private val I = RegexOption.IGNORE_CASE

    /** Latin alternatives match from a word start and tolerate case endings such as "kaalaila". */
    private fun rx(latin: String, indic: String) = Regex("(?<![a-z])(?:$latin)|$indic", I)

    private val slotRx = mapOf(
        Slot.MORNING to rx("morning|breakfast|kaalai|kalai|subah", "காலை|सुबह|सवेरे"),
        Slot.NOON to rx("noon|afternoon|lunch|madh?iyam|mathiyam|dop[ae]har", "மதிய|दोपहर"),
        Slot.EVENING to rx("evening|maalai|saayang|sayang|shaam|sham(?![a-z])", "மாலை|சாயங்கால|शाम"),
        Slot.NIGHT to rx("night|bed ?time|dinner|iravu|raa?th?iri|raat(?![a-z])|hs(?![a-z])", "இரவு|ராத்திரி|रात"),
    )
    private val pattern = Regex("(?<![\\d.])([0-3]|½)\\s*[-–—]\\s*([0-3]|½)\\s*[-–—]\\s*([0-3]|½)(?!\\d)|(?<![\\d.])([0-2])\\s([0-2])\\s([0-2])(?!\\d)")
    private val thrice = rx("thrice|(?:three|3) times|tds(?![a-z])|tid(?![a-z])|moo?nu (?:velai|vela|time)|teen baar", "(?:மூன்று|மூணு|3) (?:வேளை|முறை)|(?:तीन|3) बार")
    private val twice = rx("twice|(?:two|2) times|bd(?![a-z])|bid(?![a-z])|rend[au] (?:velai|vela|time)|do baar", "(?:இரண்டு|ரெண்டு|2) (?:வேளை|முறை)|(?:दो|2) बार")
    private val four = rx("(?:four|4) times|qid(?![a-z])", "(?:நான்கு|நாலு|4) (?:வேளை|முறை)|(?:चार|4) बार")
    private val needed = rx("(?:only )?(?:when|if|as) (?:needed|required)|sos(?![a-z])|prn(?![a-z])", "தேவைப்பட்டால்|தேவைப்படும்போது|ज़रूरत पड़ने पर|जरूरत पड़ने पर")

    private const val TA_AFTER = "(?:பின்|பிறகு|அப்புறம்)"
    private const val TA_BEFORE = "முன்"
    private val after = rx(
        "after (?:the |your )?(?:food|meals?|eating|breakfast|lunch|dinner)|(?:saa?pp?|sapt)[a-z]* ?(?:ku )?(?:ap+[ua]?r[ao]m|pinn|pirag)|kh?aa?ne ke baa?d",
        "சாப்பிட்ட(?:தும்| ?$TA_AFTER|தற்கு?ப்? ?$TA_AFTER)|சாப்பாட்டுக்குப்? ?$TA_AFTER|உணவுக்குப்? ?$TA_AFTER|(?:खाने|खाना खाने|भोजन) के बाद")
    private val before = rx(
        "before (?:the |your )?(?:food|meals?|eating|breakfast|lunch|dinner)|empty stomach|(?:saa?pp?|sapt)[a-z]* ?(?:ku )?mun|kh?aa?ne se pehle|khali pet",
        "சாப்பிடு(?:ம்|வதற்கு) ?$TA_BEFORE|சாப்பாட்டுக்கு ?$TA_BEFORE|உணவுக்கு ?$TA_BEFORE|வெறும் வயிற்றில்|(?:खाने|खाना खाने|भोजन) से पहले|खाली पेट")

    private val numbers = mapOf(
        "half" to "½", "அரை" to "½", "ara" to "½", "आधी" to "½", "आधा" to "½", "aadhi" to "½",
        "one" to "1", "ஒரு" to "1", "ஒன்று" to "1", "oru" to "1", "onnu" to "1", "एक" to "1", "ek" to "1",
        "two" to "2", "இரண்டு" to "2", "ரெண்டு" to "2", "rendu" to "2", "दो" to "2",
        "three" to "3", "மூன்று" to "3", "மூணு" to "3", "moonu" to "3", "तीन" to "3", "teen" to "3",
        "four" to "4", "நான்கு" to "4", "நாலு" to "4", "naalu" to "4", "चार" to "4",
        "five" to "5", "ஐந்து" to "5", "அஞ்சு" to "5", "anju" to "5", "anji" to "5", "पांच" to "5", "पाँच" to "5", "paanch" to "5",
        "six" to "6", "ஆறு" to "6", "aaru" to "6", "छह" to "6",
        "seven" to "7", "ஏழு" to "7", "ezhu" to "7", "सात" to "7", "saat" to "7",
        "ten" to "10", "பத்து" to "10", "pathu" to "10", "दस" to "10", "das" to "10",
        "fifteen" to "15", "thirty" to "30",
    )
    private val words = numbers.keys.sortedByDescending { it.length }.joinToString("|")
    private val duration = Regex(
        "(?<![a-z\\d.])(\\d{1,3}|$words)[ -]?(?:(days?|naal|naatkal|din(?![a-z])|நாள்|நாட்கள்|நாளைக்கு|நாட்களுக்கு|दिन)|" +
            "(weeks?|vaaram|hafte|வாரம்|வாரங்கள்|हफ़्ते|हफ्ते|सप्ताह)|(months?|maasam|mahine|மாதம்|மாதங்கள்|महीने))", I)
    private val amountRx = Regex(
        "(?<![a-z\\d.])(\\d(?:\\.5)?|½|1/2|$words)\\s*(?:tablets?|tabs?|capsules?|caps?|pills?|puffs?|drops?|spoons?|maa?thirai|goli|மாத்திரை|கேப்ஸ்யூல்|சொட்டு|गोली|गोलियां|गोलियाँ|कैप्सूल|बूंद)", I)
    private val volume = Regex("(?<![\\d.])(\\d{1,2}(?:\\.\\d)?)\\s*(?:ml|மில்லி|एमएल|मिली)", I)

    private fun toNumber(s: String) = numbers[s.lowercase()] ?: s.replace("1/2", "½").replace("0.5", "½")

    /** [assumed] is true when only a count such as "twice a day" was said, not the times themselves. */
    data class Timing(val slots: Map<Slot, String>, val assumed: Boolean = false)

    fun timing(text: String): Timing {
        pattern.find(text)?.let { m ->
            val g = m.groupValues.drop(1).filter { it.isNotEmpty() }
            val slots = listOf(Slot.MORNING, Slot.NOON, Slot.NIGHT).zip(g).filter { it.second != "0" }.toMap()
            if (slots.isNotEmpty()) return Timing(slots)
        }
        val amt = amount(text)
        // Meal words also say when: "after lunch" means noon.
        val named = slotRx.filterValues { it.containsMatchIn(text) }.keys
        if (named.isNotEmpty()) return Timing(named.sorted().associateWith { amt })
        val by = when {
            four.containsMatchIn(text) -> Slot.entries.toList()
            thrice.containsMatchIn(text) -> listOf(Slot.MORNING, Slot.NOON, Slot.NIGHT)
            twice.containsMatchIn(text) -> listOf(Slot.MORNING, Slot.NIGHT)
            else -> return Timing(emptyMap())
        }
        return Timing(by.associateWith { amt }, assumed = true)
    }

    /** "" when no quantity was said, or when different quantities were said and it is unclear which goes where. */
    fun amount(text: String): String {
        volume.find(text)?.let { return it.groupValues[1] + " ml" }
        return amountRx.findAll(text).map { toNumber(it.groupValues[1]) }.distinct().toList().singleOrNull().orEmpty()
    }

    /** Null when nothing was said, or when both were said and it is unclear which applies. */
    fun food(text: String): Food? {
        val a = after.containsMatchIn(text)
        val b = before.containsMatchIn(text)
        return if (a == b) null else if (a) Food.AFTER else Food.BEFORE
    }

    fun days(text: String): Int? = duration.find(text)?.let { m ->
        val n = toNumber(m.groupValues[1]).toIntOrNull() ?: return null
        when { m.groupValues[3].isNotEmpty() -> n * 7; m.groupValues[4].isNotEmpty() -> n * 30; else -> n }
    }

    fun mentions(text: String, slot: Slot) = slotRx.getValue(slot).containsMatchIn(text)

    fun saysAmount(text: String, amount: String) = amount.isNotBlank() &&
        (volume.find(text)?.let { it.groupValues[1] + " ml" == amount } == true || amountRx.findAll(text).any { toNumber(it.groupValues[1]) == amount })

    private val phrases = slotRx.values + listOf(pattern, thrice, twice, four, needed, after, before, duration, amountRx, volume)

    /** Where the last timing, food or duration phrase in [text] ends, or 0. */
    fun lastEnd(text: String) = phrases.maxOf { rx -> rx.findAll(text).lastOrNull()?.let { it.range.last + 1 } ?: 0 }

    fun strip(text: String) = phrases.fold(text) { t, rx -> rx.replace(t, " ") }

    fun asNeeded(text: String) = needed.containsMatchIn(text)

    fun saysAnything(text: String) =
        timing(text).slots.isNotEmpty() || food(text) != null || days(text) != null || asNeeded(text) || amount(text).isNotEmpty()
}
