package com.careloop.core

/**
 * Small demo formulary of common Indian brands and generics. It only identifies names; it carries no
 * dosing guidance. [aliases] includes Tamil and Hindi spellings that speech-to-text tends to produce.
 */
data class Drug(
    val name: String,
    val generics: Set<String>,
    val form: Form = Form.TABLET,
    val strengths: Set<String> = emptySet(),
    val aliases: Set<String> = emptySet(),
)

object Drugs {
    private fun d(name: String, generics: String, strengths: String = "", aliases: String = "", form: Form = Form.TABLET) =
        Drug(name, generics.split("+").toSet(), form, strengths.items(), aliases.items())

    private fun String.items() = split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    val all = listOf(
        d("Paracetamol", "paracetamol", "500,650", "acetaminophen,பாராசிட்டமால்,பாரசிட்டமால்,पैरासिटामोल,पेरासिटामोल"),
        d("Dolo", "paracetamol", "500,650", "டோலோ,डोलो"),
        d("Crocin", "paracetamol", "500,650", "குரோசின்,क्रोसिन"),
        d("Calpol", "paracetamol", "500,650", "கால்பால்,कालपोल"),
        d("Ibuprofen", "ibuprofen", "200,400,600", "இபுப்ரோஃபென்,आइबुप्रोफेन"),
        d("Brufen", "ibuprofen", "200,400,600", "ப்ரூஃபென்,ब्रूफेन"),
        d("Combiflam", "ibuprofen+paracetamol", "", "காம்பிஃப்ளாம்,कॉम्बिफ्लेम"),
        d("Aceclofenac", "aceclofenac", "100"),
        d("Zerodol", "aceclofenac", "100", "ஜீரோடால்,जीरोडोल"),
        d("Zerodol-P", "aceclofenac+paracetamol"),
        d("Diclofenac", "diclofenac", "50,75", "டைக்ளோஃபெனாக்,डाइक्लोफेनाक"),
        d("Amoxicillin", "amoxicillin", "250,500", "amoxycillin,அமோக்ஸிசிலின்,एमोक्सिसिलिन", Form.CAPSULE),
        d("Clavulanic acid", "clavulanic acid", "", "potassium clavulanate,clavulanate"),
        d("Augmentin", "amoxicillin+clavulanic acid", "375,625", "ஆக்மென்டின்,ऑगमेंटिन"),
        d("Azithromycin", "azithromycin", "250,500", "அசித்ரோமைசின்,एज़िथ्रोमाइसिन,एजिथ्रोमाइसिन"),
        d("Azithral", "azithromycin", "250,500", "அசித்ரால்,एजिथ्राल"),
        d("Cefixime", "cefixime", "100,200", "செஃபிக்சிம்,सेफिक्सिम"),
        d("Ciprofloxacin", "ciprofloxacin", "250,500"),
        d("Metronidazole", "metronidazole", "200,400"),
        d("Metformin", "metformin", "500,850,1000", "மெட்ஃபார்மின்,மெட்பார்மின்,मेटफॉर्मिन"),
        d("Glycomet", "metformin", "500,850,1000", "கிளைகோமெட்,ग्लाइकोमेट"),
        d("Glimepiride", "glimepiride", "1,2,3,4", "கிளிமிபிரைடு,ग्लिमेपिराइड"),
        d("Amlodipine", "amlodipine", "2.5,5,10", "அம்லோடிபின்,एम्लोडिपिन"),
        d("Telmisartan", "telmisartan", "20,40,80", "டெல்மிசார்டன்,टेल्मिसार्टन"),
        d("Losartan", "losartan", "25,50,100"),
        d("Atenolol", "atenolol", "25,50,100"),
        d("Atorvastatin", "atorvastatin", "10,20,40,80", "அட்டோர்வாஸ்டாடின்,एटोरवास्टेटिन"),
        d("Ecosprin", "aspirin", "75,150", "எகோஸ்பிரின்,इकोस्प्रिन"),
        d("Aspirin", "aspirin", "75,150,325", "ஆஸ்பிரின்,एस्पिरिन"),
        d("Clopidogrel", "clopidogrel", "75"),
        d("Pantoprazole", "pantoprazole", "20,40", "பான்டோபிரசோல்,पैंटोप्राजोल"),
        d("Pantocid", "pantoprazole", "20,40"),
        d("Pan-D", "pantoprazole+domperidone"),
        d("Omeprazole", "omeprazole", "20,40", "ஓமிபிரசோல்,ओमेप्राजोल", Form.CAPSULE),
        d("Ranitidine", "ranitidine", "150,300"),
        d("Domperidone", "domperidone", "10"),
        d("Ondansetron", "ondansetron", "4,8"),
        d("Cetirizine", "cetirizine", "5,10", "செட்டிரிசின்,सेटिरिज़िन,सेटिरिजिन"),
        d("Levocetirizine", "levocetirizine", "5"),
        d("Montelukast", "montelukast", "4,5,10"),
        d("Salbutamol", "salbutamol", form = Form.INHALER),
        d("Ambroxol", "ambroxol", form = Form.SYRUP),
        d("Benadryl", "diphenhydramine", "", "பெனாட்ரில்,बेनाड्रिल", Form.SYRUP),
        d("Levothyroxine", "levothyroxine"),
        d("Prednisolone", "prednisolone", "5,10,20"),
        d("ORS", "oral rehydration salts", "", "ஓஆர்எஸ்,ओआरएस", Form.OTHER),
    )

    private fun key(s: String) = s.trim().lowercase().replace('-', ' ')

    private val byKey: Map<String, Drug> = buildMap {
        all.forEach { drug -> (drug.aliases + drug.name).forEach { put(key(it), drug) } }
    }

    fun find(name: String): Drug? = byKey[key(name)]

    private val sounds = all.associateWith { Spoken.sound(it.name) }
    private val number = Regex("\\d+(?:\\.\\d+)?")

    /**
     * Medicines that sound like [heard], best first, for the doctor to choose from. Never applied automatically.
     * A spoken strength rules out medicines that don't come in it.
     */
    fun suggest(heard: String, strength: String = "", limit: Int = 3): List<Drug> {
        val said = (number.find(strength) ?: number.find(heard))?.value
        val words = heard.split(Regex("[^\\p{L}\\p{M}]+")).map(Spoken::sound).filter { it.isNotEmpty() }
        // Stray words often come before the name, so also try without them.
        val tries = words.indices.flatMap { i -> (i + 1..words.size).map { words.subList(i, it).joinToString("") } }.filter { it.length >= 3 }
        return all.filter { said == null || it.strengths.isEmpty() || said in it.strengths }
            .map { d -> d to (tries.maxOfOrNull { Spoken.alike(it, sounds.getValue(d)) } ?: .0) }
            .filter { it.second >= .5 }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** "650 mg" when [heard] or [strength] names a strength [drug] comes in, otherwise what was already there. */
    fun strengthFor(drug: Drug, heard: String, strength: String) =
        strength.ifBlank { number.find(heard)?.value?.takeIf { it in drug.strengths }?.let { "$it mg" }.orEmpty() }

    data class Mention(val drug: Drug, val start: Int, val end: Int)

    // Longest first, so "Zerodol-P" wins over "Zerodol". Latin names need word edges; Indic ones may carry suffixes.
    private val mentionRegex = Regex(
        byKey.keys.sortedByDescending { it.length }.joinToString("|") { k ->
            val body = k.split(" ").joinToString("[ -]") { Regex.escape(it) }
            if (k[0] in 'a'..'z') "(?<![a-z])$body(?![a-z])" else body
        },
        RegexOption.IGNORE_CASE,
    )

    fun mentions(text: String): List<Mention> = mentionRegex.findAll(text).mapNotNull { m ->
        find(m.value)?.let { Mention(it, m.range.first, m.range.last + 1) }
    }.toList()
}
