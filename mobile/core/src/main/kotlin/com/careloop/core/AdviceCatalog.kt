package com.careloop.core

enum class AdviceKind { DO, DONT, RED_FLAG }

class AdviceEntry(
    val code: String, val kind: AdviceKind, val icon: String,
    val en: String, val ta: String, val hi: String, match: String,
) {
    val regex = Regex(match, RegexOption.IGNORE_CASE)
    fun text(lang: Lang) = when (lang) { Lang.EN -> en; Lang.TA -> ta; Lang.HI -> hi }
}

/** Fixed translations. The Tamil and Hindi wording still needs a fluent reviewer before real use. */
object AdviceCatalog {
    val all = listOf(
        AdviceEntry("water", AdviceKind.DO, "💧", "Drink plenty of water", "நிறைய தண்ணீர் குடிக்கவும்", "खूब पानी पिएँ", "water|thanni|தண்ணீர்|தண்ணி|पानी|paani"),
        AdviceEntry("rest", AdviceKind.DO, "🛏️", "Take rest", "ஓய்வு எடுக்கவும்", "आराम करें", "(?<![a-z])rest(?![a-z])|oivu|ஓய்வு|ரெஸ்ட்|आराम|aaram"),
        AdviceEntry("walk", AdviceKind.DO, "🚶", "Walk every day", "தினமும் நடைப்பயிற்சி செய்யவும்", "रोज़ टहलें", "(?<![a-z])walk|நடைப்பயிற்சி|நடக்க|टहल|सैर"),
        AdviceEntry("light_food", AdviceKind.DO, "🍚", "Eat light, soft food", "எளிதில் செரிக்கும் உணவு சாப்பிடவும்", "हल्का खाना खाएँ", "(?:light|soft) (?:food|diet)|எளிதில் செரி|हल्का खाना"),
        AdviceEntry("steam", AdviceKind.DO, "♨️", "Take steam inhalation", "ஆவி பிடிக்கவும்", "भाप लें", "steam|(?<![a-z])aavi|ஆவி பிடி|भाप"),
        AdviceEntry("oily", AdviceKind.DONT, "🍟", "Avoid oily food", "எண்ணெய் உணவைத் தவிர்க்கவும்", "तला हुआ खाना न खाएँ", "oily|fried|ennai|எண்ணெய்|तला|तेल"),
        AdviceEntry("spicy", AdviceKind.DONT, "🌶️", "Avoid spicy food", "காரமான உணவைத் தவிர்க்கவும்", "मसालेदार खाना न खाएँ", "spicy|kaaram|காரம|मसालेदार|मिर्च"),
        AdviceEntry("sugar", AdviceKind.DONT, "🍬", "Avoid sugar and sweets", "சர்க்கரை, இனிப்பு தவிர்க்கவும்", "चीनी और मिठाई न खाएँ", "sugar|sweets?(?![a-z])|sakkarai|சர்க்கரை|இனிப்பு|चीनी|मिठाई|मीठा"),
        AdviceEntry("salt", AdviceKind.DONT, "🧂", "Reduce salt", "உப்பைக் குறைக்கவும்", "नमक कम करें", "(?<![a-z])salt|uppu|உப்பு|नमक"),
        AdviceEntry("cold", AdviceKind.DONT, "🧊", "Avoid cold drinks and ice cream", "குளிர்பானம், ஐஸ்கிரீம் தவிர்க்கவும்", "ठंडी चीज़ें न लें", "cold (?:drinks?|water|items?)|ice ?cream|குளிர்ப|ஐஸ்|ठंडा|ठंडी"),
        AdviceEntry("alcohol", AdviceKind.DONT, "🍺", "Do not drink alcohol", "மது அருந்த வேண்டாம்", "शराब न पिएँ", "alcohol|மது(?: |வை|அ)|शराब"),
        AdviceEntry("smoking", AdviceKind.DONT, "🚭", "Do not smoke", "புகைபிடிக்க வேண்டாம்", "धूम्रपान न करें", "smok|புகை|धूम्रपान|सिगरेट"),
        AdviceEntry("lifting", AdviceKind.DONT, "🏋️", "Do not lift heavy things", "கனமான பொருட்களைத் தூக்க வேண்டாம்", "भारी सामान न उठाएँ", "(?<![a-z])lift|heavy (?:weight|work|things)|கனமான|भारी"),
        AdviceEntry("breath", AdviceKind.RED_FLAG, "🫁", "Difficulty breathing", "மூச்சு விட சிரமம்", "साँस लेने में तकलीफ़", "breath|moochu|மூச்சு|साँस|सांस"),
        AdviceEntry("chest", AdviceKind.RED_FLAG, "💔", "Chest pain", "நெஞ்சு வலி", "सीने में दर्द", "chest pain|nenju|நெஞ்சு|सीने में दर्द|छाती"),
        AdviceEntry("fever", AdviceKind.RED_FLAG, "🌡️", "Fever that does not come down", "காய்ச்சல் குறையாமல் இருப்பது", "बुखार कम न होना", "fever|kaichal|காய்ச்சல்|बुखार"),
        AdviceEntry("vomit", AdviceKind.RED_FLAG, "🤢", "Repeated vomiting", "தொடர்ந்து வாந்தி", "बार-बार उल्टी", "vomit|vaanthi|வாந்தி|उल्टी"),
        AdviceEntry("rash", AdviceKind.RED_FLAG, "🔴", "Skin rash or swelling", "தோலில் தடிப்பு அல்லது வீக்கம்", "त्वचा पर चकत्ते या सूजन", "(?<![a-z])rash|swelling|allerg|தடிப்பு|வீக்கம்|அலர்ஜி|चकत्ते|सूजन|एलर्जी"),
        AdviceEntry("bleed", AdviceKind.RED_FLAG, "🩸", "Bleeding", "இரத்தப்போக்கு", "खून बहना", "bleed|blood in|இரத்த|ரத்த|खून"),
        AdviceEntry("faint", AdviceKind.RED_FLAG, "😵", "Fainting or severe dizziness", "மயக்கம் அல்லது கடும் தலைசுற்றல்", "बेहोशी या तेज़ चक्कर", "faint|dizz|unconscious|மயக்கம்|தலைசுற்ற|बेहोश|चक्कर"),
    )
    private val byCode = all.associateBy { it.code }
    operator fun get(code: String?): AdviceEntry? = byCode[code]
    fun of(kind: AdviceKind) = all.filter { it.kind == kind }
    fun hits(kind: AdviceKind, text: String) = of(kind).filter { it.regex.containsMatchIn(text) }
}

fun Advice.text(lang: Lang) = AdviceCatalog[code]?.text(lang) ?: text
fun Advice.icon(fallback: String) = AdviceCatalog[code]?.icon ?: fallback
