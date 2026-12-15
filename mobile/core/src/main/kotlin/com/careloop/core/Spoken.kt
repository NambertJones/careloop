package com.careloop.core

/**
 * Cleans up what speech-to-text writes. Indian doctors mix English into Tamil and Hindi, and the speech models spell
 * that English in Tamil or Hindi script ("ஒன் டேப்லெட் நைட்"), so those words are turned back into English here.
 * Medicine names are never changed: a wrong correction would be dangerous. See [Drugs.suggest] for those.
 */
object Spoken {
    private val indicEnglish = listOf(
        "one" to "ஒன்|வன்|वन", "two" to "டூ|टू", "three" to "த்ரீ|थ्री", "five" to "ஃ?பைவ்|फाइव|फ़ाइव", "six" to "சிக்ஸ்|सिक्स",
        "seven" to "செவன்|सेवन", "eight" to "எய்ட்|एट", "nine" to "நைன்|नाइन", "ten" to "டென்|टेन", "fifteen" to "ஃ?பிப்டீன்|ஃ?பிஃப்டீன்|फिफ्टीन",
        "twenty" to "ட்வென்டி|ட்வென்ட்டி|ட்வென்டீ|ट्वेंटी", "thirty" to "தர்டி|தேர்ட்டி|थर्टी", "forty" to "ஃ?பார்ட்டி|ஃ?போர்ட்டி|ஃ?பார்டி|फोर्टी|फॉर्टी", "fifty" to "ஃ?பிப்டி|ஃ?பிஃப்டி|फिफ्टी",
        "hundred" to "ஹண்ட்ரட்|ஹன்ட்ரட்|ஹண்ட்ரெட்|हंड्रेड|हण्ड्रेड", "and" to "அண்ட்|அன்ட்|एंड|ऐंड", "half" to "ஹாஃப்|ஹாப்|हाफ",
        "tablet" to "டேப்[லள][ெே]?ட்|டேப்லட்டு?|टैबलेट|टेबलेट", "capsule" to "கேப்சூல்|कैप्सूल", "syrup" to "சிரப்|सिरप",
        "mg" to "மில்லி ?கிராம்(?:ஸ்)?|எம் ?ஜி|मिलीग्राम|मिली ग्राम|एम ?जी", "ml" to "எம் ?எல்|एम ?एल",
        "morning" to "மோர்னிங்|மார்னிங்|मॉर्निंग|मोर्निंग", "afternoon" to "ஆஃ?ப்டர் ?நூன்|आफ्टरनून|आफ्टर नून", "evening" to "ஈவ்னிங்|ஈவினிங்|इवनिंग|ईवनिंग", "night" to "நைட்|नाइट",
        "after" to "ஆஃ?ப்டர்|आफ्टर", "before" to "பிஃ?போர்|बिफोर|बिफ़ोर", "food" to "ஃ?பூட்|ஃ?புட்|फूड|फ़ूड",
        "days" to "டேஸ்|ஜேஸ்|डेज|डेज़", "day" to "டே|डे", "weeks" to "வீக்ஸ்|वीक्स", "daily" to "டெய்லி|डेली", "twice" to "ட்வைஸ்|ट्वाइस",
        "drink" to "ட்ரிங்க?்?|ड्रिंक", "plenty of" to "பிளென்ட்?டி? ஆஃ?ப்|प्लेंटी ऑफ", "water" to "வாட்டர்|वाटर|वॉटर", "avoid" to "அவாய்ட்|अवॉइड|अवॉयड", "oily" to "ஆயிலி|ऑयली",
        "hospital" to "ஹாஸ்பிடல்|ஹாஸ்பிட்டல்|हॉस्पिटल", "breathing" to "பிரித்திங்|ப்ரீத்திங்|ब्रीदिंग", "review" to "ரிவ்யூ|ரிவியூ|रिव्यू", "diagnosis" to "டயக்னோசிஸ்|डायग्नोसिस",
        "viral fever" to "வைரல் ஃ?பீவர்|वायरल फ़?ीवर|वायरल फीवर", "fever" to "ஃ?பீவர்|फीवर|फ़ीवर",
    ).map { Regex("(?<![\\p{L}\\p{M}])(?:${it.second})(?![\\p{L}\\p{M}])") to it.first }

    private val units = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9)
    private val tens = mapOf("ten" to 10, "fifteen" to 15, "twenty" to 20, "twenty five" to 25, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy five" to 75, "eighty" to 80)
    private val tamil = mapOf("அறுநூற்று ஐம்பது" to "650", "அறுநூத்தி அம்பது" to "650", "அறுநூற்றி ஐம்பது" to "650", "ஆறுநூத்தி அம்பது" to "650", "ஐநூறு" to "500", "ஐந்நூறு" to "500", "அஞ்சு நூறு" to "500",
        "இருநூற்று ஐம்பது" to "250", "இருநூத்தி அம்பது" to "250", "இருநூறு" to "200", "நானூறு" to "400", "நூறு" to "100", "நாற்பது" to "40", "நாப்பது" to "40", "இருபது" to "20",
        "साढ़े छह सौ" to "650", "छह सौ पचास" to "650", "छः सौ पचास" to "650", "पांच सौ" to "500", "पाँच सौ" to "500", "चार सौ" to "400", "ढाई सौ" to "250", "दो सौ" to "200", "एक सौ" to "100", "चालीस" to "40", "बीस" to "20")
    private val hundreds = Regex("(?<![a-z])(${units.keys.joinToString("|")}) hundred(?:(?: and)? (${tens.keys.sortedByDescending { it.length }.joinToString("|")}))?(?![a-z])", RegexOption.IGNORE_CASE)
    // "six fifty" is how 650 is usually said.
    private val short = Regex("(?<![a-z])(${units.keys.joinToString("|")}) (fifty|twenty five|seventy five)(?![a-z])", RegexOption.IGNORE_CASE)
    private val alone = Regex("(?<![a-z])(${(tens.keys - "ten" - "fifteen").sortedByDescending { it.length }.joinToString("|")})(?![a-z])", RegexOption.IGNORE_CASE)

    fun clean(text: String): String {
        var t = text
        indicEnglish.forEach { (rx, en) -> t = rx.replace(t, en) }
        tamil.forEach { (word, n) -> t = t.replace(word, n) }
        t = hundreds.replace(t) { (units.getValue(it.groupValues[1].lowercase()) * 100 + (tens[it.groupValues[2].lowercase()] ?: 0)).toString() }
        t = short.replace(t) { (units.getValue(it.groupValues[1].lowercase()) * 100 + tens.getValue(it.groupValues[2].lowercase())).toString() }
        return alone.replace(t) { tens.getValue(it.value.lowercase()).toString() }
    }

    private val letters = mapOf(
        'க' to "k", 'ங' to "n", 'ச' to "s", 'ஞ' to "n", 'ட' to "t", 'ண' to "n", 'த' to "t", 'ந' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "i", 'ர' to "r", 'ல' to "l", 'வ' to "v", 'ழ' to "l", 'ள' to "l", 'ற' to "r", 'ன' to "n", 'ஜ' to "j", 'ஸ' to "s", 'ஷ' to "s", 'ஹ' to "h",
        'क' to "k", 'ख' to "k", 'ग' to "g", 'घ' to "g", 'च' to "s", 'छ' to "s", 'ज' to "j", 'झ' to "j", 'ट' to "t", 'ठ' to "t", 'ड' to "d", 'ढ' to "d", 'ण' to "n", 'त' to "t", 'थ' to "t", 'द' to "d", 'ध' to "d", 'न' to "n", 'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "b", 'म' to "m", 'य' to "i", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "s", 'ष' to "s", 'स' to "s", 'ह' to "h",
    )
    private val vowels = mapOf(
        'அ' to "a", 'ஆ' to "a", 'இ' to "i", 'ஈ' to "i", 'உ' to "u", 'ஊ' to "u", 'எ' to "e", 'ஏ' to "e", 'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "o", 'ஔ' to "o",
        'ா' to "a", 'ி' to "i", 'ீ' to "i", 'ு' to "u", 'ூ' to "u", 'ெ' to "e", 'ே' to "e", 'ை' to "ai", 'ொ' to "o", 'ோ' to "o", 'ௌ' to "o", '்' to "",
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ए' to "e", 'ऐ' to "e", 'ओ' to "o", 'औ' to "o", 'ऑ' to "o",
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "e", 'ो' to "o", 'ौ' to "o", 'ॉ' to "o", 'ं' to "n", '्' to "",
    )

    /** A rough spelling of how a word sounds, the same for Latin, Tamil and Hindi script. */
    fun sound(s: String): String {
        val b = StringBuilder()
        var open = false // the last letter was an Indic consonant still carrying its built-in "a"
        for (c in s.lowercase()) {
            val v = vowels[c]
            if (open && v == null && c != '़') b.append('a')
            if (c == '़') continue
            open = c in letters
            b.append(v ?: letters[c] ?: if (c in 'a'..'z') c.toString() else "")
        }
        return b.toString().replace("ph", "f").replace("th", "t").replace("sh", "s").replace(Regex("c(?=[eiy])"), "s").replace(Regex("[cq]|ck"), "k")
            .replace("x", "ks").replace('z', 's').replace('y', 'i').replace('w', 'v').replace(Regex("(.)\\1+"), "$1")
    }

    private fun cost(a: Char, b: Char) = when {
        a == b -> .0
        a in "aeiou" && b in "aeiou" -> .4
        setOf(a, b) in close -> .4
        else -> 1.0
    }
    private val close = listOf("pb", "td", "kg", "sj", "fp", "fv", "mn", "lr").map { it.toSet() }.toSet()

    /** 1 when two words sound the same, 0 when they have nothing in common. */
    fun alike(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return .0
        var row = DoubleArray(b.length + 1) { it.toDouble() }
        for (i in a.indices) {
            val next = DoubleArray(b.length + 1)
            next[0] = i + 1.0
            for (j in b.indices) next[j + 1] = minOf(row[j] + cost(a[i], b[j]), row[j + 1] + 1, next[j] + 1)
            row = next
        }
        return 1 - row[b.length] / maxOf(a.length, b.length)
    }
}
