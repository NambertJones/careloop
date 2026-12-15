package com.careloop.core

internal fun pick(l: Lang, en: String, ta: String, hi: String) = when (l) { Lang.EN -> en; Lang.TA -> ta; Lang.HI -> hi }

/** Patient-facing wording: fixed phrases filled with approved values. No model writes any of this. */
object Plan {
    fun slot(s: Slot, l: Lang) = when (s) {
        Slot.MORNING -> pick(l, "Morning", "காலை", "सुबह")
        Slot.NOON -> pick(l, "Afternoon", "மதியம்", "दोपहर")
        Slot.EVENING -> pick(l, "Evening", "மாலை", "शाम")
        Slot.NIGHT -> pick(l, "Night", "இரவு", "रात")
    }

    fun food(f: Food, l: Lang) =
        if (f == Food.AFTER) pick(l, "After food", "சாப்பிட்ட பிறகு", "खाने के बाद")
        else pick(l, "Before food", "சாப்பிடும் முன்", "खाने से पहले")

    fun form(f: Form, l: Lang) = when (f) {
        Form.TABLET -> pick(l, "tablet", "மாத்திரை", "गोली")
        Form.CAPSULE -> pick(l, "capsule", "கேப்ஸ்யூல்", "कैप्सूल")
        Form.SYRUP -> pick(l, "syrup", "சிரப்", "सिरप")
        Form.DROPS -> pick(l, "drops", "சொட்டு மருந்து", "ड्रॉप्स")
        Form.OINTMENT -> pick(l, "ointment", "களிம்பு", "मरहम")
        Form.INJECTION -> pick(l, "injection", "ஊசி", "इंजेक्शन")
        Form.INHALER -> pick(l, "inhaler", "இன்ஹேலர்", "इनहेलर")
        Form.OTHER -> ""
    }

    fun days(n: Int, l: Lang) = if (n == 1) pick(l, "For 1 day", "1 நாள்", "1 दिन") else pick(l, "For $n days", "$n நாட்கள்", "$n दिन")
    fun asNeeded(l: Lang) = pick(l, "Only when needed", "தேவைப்படும்போது மட்டும்", "केवल ज़रूरत पड़ने पर")
    fun untilTold(l: Lang) = pick(l, "Ask the doctor how long to take it", "எத்தனை நாள் என்று மருத்துவரிடம் கேட்கவும்", "कितने दिन लेनी है, डॉक्टर से पूछें")
    fun followUp(n: Int, l: Lang) = pick(l, "See the doctor again after $n days", "$n நாட்கள் கழித்து மீண்டும் மருத்துவரைப் பார்க்கவும்", "$n दिन बाद डॉक्टर को फिर दिखाएँ")
    fun redFlagTitle(l: Lang) = pick(l, "Go to hospital at once if you have", "இவை இருந்தால் உடனே மருத்துவமனைக்குச் செல்லவும்", "ये हों तो तुरंत अस्पताल जाएँ")

    fun amount(amount: String, form: Form, l: Lang) = when {
        amount.isBlank() -> form(form, l)
        amount.contains("ml") -> amount
        else -> "$amount ${form(form, l)}".trim()
    }

    fun doseLine(m: Medicine, l: Lang): String =
        if (m.asNeeded && m.doses.isEmpty()) asNeeded(l)
        else Slot.entries.filter { it in m.doses }.joinToString(", ") { "${slot(it, l)} ${amount(m.doses.getValue(it), m.form, l)}" }

    fun medicine(m: Medicine, l: Lang): String = listOfNotNull(
        "${m.name} ${m.strength}".trim(),
        doseLine(m, l),
        if (m.asNeeded && m.doses.isNotEmpty()) asNeeded(l) else null,
        m.food?.let { food(it, l) },
        m.days?.let { days(it, l) } ?: untilTold(l),
        m.note.ifBlank { null },
    ).joinToString(". ") + "."

    /** The whole plan as sentences for text-to-speech. */
    fun spoken(p: Prescription, l: Lang = p.lang): List<String> = buildList {
        p.medicines.forEach { add(medicine(it, l)) }
        (p.dos + p.donts).forEach { add(it.text(l) + ".") }
        if (p.redFlags.isNotEmpty()) add(redFlagTitle(l) + ": " + p.redFlags.joinToString(", ") { it.text(l) } + ".")
        p.followUpDays?.let { add(followUp(it, l) + ".") }
    }
}
