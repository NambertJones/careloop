package com.careloop.core

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun parse(s: String) = DictationParser.parse(s)
    private val morningNight = mapOf(Slot.MORNING to "1", Slot.NIGHT to "1")

    @Test fun englishDictation() {
        val p = parse("Diagnosis: viral fever. Tab. Dolo 650 1-0-1 after food for 5 days. Azithromycin 500 mg one tablet in the morning before food for 3 days. Drink plenty of water, avoid oily food. If breathing difficulty or chest pain go to hospital. Review after 5 days.")
        assertEquals("viral fever", p.diagnosis)
        assertEquals(listOf("Dolo", "Azithromycin"), p.medicines.map { it.name })
        with(p.medicines[0]) {
            assertEquals("650 mg", strength); assertEquals(morningNight, doses); assertEquals(Food.AFTER, food); assertEquals(5, days)
        }
        with(p.medicines[1]) {
            assertEquals("500 mg", strength); assertEquals(mapOf(Slot.MORNING to "1"), doses); assertEquals(Food.BEFORE, food); assertEquals(3, days)
        }
        assertEquals(listOf("water"), p.dos.map { it.code })
        assertEquals(listOf("oily"), p.donts.map { it.code })
        assertEquals(setOf("breath", "chest"), p.redFlags.map { it.code }.toSet())
        assertEquals(5, p.followUpDays)
        assertTrue(p.canApprove)
    }

    @Test fun tamilDictation() {
        val p = parse("டோலோ 650 காலை இரவு ஒரு மாத்திரை சாப்பிட்ட பிறகு 5 நாள். நிறைய தண்ணீர் குடிக்கவும். மூச்சு திணறல் வந்தால் உடனே ஆஸ்பத்திரி போங்க. 5 நாள் கழித்து வாங்க.")
        with(p.medicines.single()) {
            assertEquals("Dolo", name); assertEquals("650 mg", strength); assertEquals(morningNight, doses); assertEquals(Food.AFTER, food); assertEquals(5, days)
        }
        assertEquals(listOf("water"), p.dos.map { it.code })
        assertEquals(listOf("breath"), p.redFlags.map { it.code })
        assertEquals(5, p.followUpDays)
    }

    @Test fun mixedTamilEnglish() {
        val p = parse("Metformin 500 mg kaalaila iravu oru tablet saapadu ku munnadi 30 days. Sugar avoid pannunga.")
        with(p.medicines.single()) { assertEquals(morningNight, doses); assertEquals(Food.BEFORE, food); assertEquals(30, days) }
        assertEquals(listOf("sugar"), p.donts.map { it.code })
    }

    @Test fun hindiDictation() {
        val p = parse("क्रोसिन 500 एमजी सुबह और रात एक गोली खाने के बाद 3 दिन। तला हुआ खाना मत खाइए। अगर सांस लेने में तकलीफ हो तो तुरंत अस्पताल जाइए।")
        with(p.medicines.single()) {
            assertEquals("Crocin", name); assertEquals("500 mg", strength); assertEquals(morningNight, doses); assertEquals(Food.AFTER, food); assertEquals(3, days)
        }
        assertEquals(listOf("oily"), p.donts.map { it.code })
        assertEquals(listOf("breath"), p.redFlags.map { it.code })
    }

    @Test fun missingValuesAreFlaggedNotGuessed() {
        val p = parse("Dolo at night. Tablet Xyzmed once daily.")
        assertEquals("", p.medicines[0].strength)
        assertEquals(mapOf(Slot.NIGHT to ""), p.medicines[0].doses)
        assertNull(p.medicines[0].days)
        assertTrue(p.medicines[1].doses.isEmpty())
        val kinds = p.issues().map { it.kind }
        assertTrue(kinds.containsAll(listOf(IssueKind.NO_AMOUNT, IssueKind.NO_TIMING, IssueKind.UNKNOWN_DRUG, IssueKind.NO_STRENGTH)))
        assertFalse(p.canApprove)
    }

    @Test fun reduceWaterNeverBecomesDrinkWater() {
        val p = parse("Reduce water intake.")
        assertTrue(p.dos.isEmpty())
        assertEquals("Reduce water intake", p.donts.single().text)
    }

    @Test fun duplicateGenericBlocksApproval() {
        assertTrue(parse("Dolo 650 1-0-1 5 days. Crocin 500 0-1-0 5 days.").issues().any { it.kind == IssueKind.DUPLICATE })
    }

    private val plan = parse("Dolo 650 1-0-1 after food for 5 days. Metformin 500 mg 1-0-0 before food 30 days.")

    @Test fun strips() {
        fun v(s: String, seen: Map<String, String> = emptyMap()) = StripCheck.check(plan, s, seen).verdict
        assertEquals(StripCheck.Verdict.MATCH, v("DOLO-650\nParacetamol Tablets IP 650 mg"))
        assertEquals(StripCheck.Verdict.MATCH, v("Dolo 650"))
        assertEquals(StripCheck.Verdict.WRONG_STRENGTH, v("Paracetamol Tablets IP 500 mg"))
        assertEquals(StripCheck.Verdict.WRONG_MEDICINE, v("Glimepiride Tablets 2 mg"))
        assertEquals(StripCheck.Verdict.WRONG_MEDICINE, v("Aceclofenac 100 mg & Paracetamol 325 mg Tablets"))
        assertEquals(StripCheck.Verdict.DUPLICATE, v("Crocin 650 mg", mapOf("m1" to "Dolo")))
        assertEquals(StripCheck.Verdict.CHECK_STRENGTH, v("Metformin tablets"))
        assertEquals(StripCheck.Verdict.UNSURE, v("Metfornin 500 mg"))
        assertEquals(StripCheck.Verdict.UNSURE, v("Batch No 1234"))
    }

    @Test fun teachBack() {
        val dolo = plan.medicines[0]
        fun v(s: String) = TeachBack.check(dolo, s).verdict
        assertEquals(TeachBack.Verdict.CORRECT, v("one tablet morning and night after food"))
        assertEquals(TeachBack.Verdict.CORRECT, v("காலையும் இரவும் சாப்பிட்ட பிறகு ஒரு மாத்திரை"))
        assertEquals(TeachBack.Verdict.CORRECT, v("kaalaila oru maathirai iravu oru maathirai saapta apram"))
        assertEquals(TeachBack.Verdict.CORRECT, v("सुबह और रात खाने के बाद एक गोली"))
        assertEquals(TeachBack.Verdict.INCOMPLETE, v("in the morning after food"))
        assertEquals(TeachBack.Verdict.INCOMPLETE, v("twice a day after food"))
        assertEquals(TeachBack.Verdict.WRONG, v("morning and night before food"))
        assertEquals(TeachBack.Verdict.WRONG, v("morning, afternoon and night after food"))
        assertEquals(TeachBack.Verdict.WRONG, v("two tablets morning and night after food"))
        assertEquals(TeachBack.Verdict.NOT_UNDERSTOOD, v("I don't know"))
        assertTrue(TeachBack.feedback(dolo, TeachBack.check(dolo, "morning"), Lang.TA).contains("Dolo 650 mg"))
    }

    @Test fun planWording() {
        assertEquals("Dolo 650 mg. காலை 1 மாத்திரை, இரவு 1 மாத்திரை. சாப்பிட்ட பிறகு. 5 நாட்கள்.", Plan.medicine(plan.medicines[0], Lang.TA))
        assertEquals("Metformin 500 mg. Morning 1 tablet. Before food. For 30 days.", Plan.medicine(plan.medicines[1], Lang.EN))
    }

    @Test fun encryptionRoundTrip() {
        val key = Crypto.newKey()
        val sealed = Crypto.seal(CareJson.encodeToString(Prescription.serializer(), plan), key)
        assertFalse(sealed.contains("Dolo"))
        assertEquals(plan, CareJson.decodeFromString(Prescription.serializer(), Crypto.open(sealed, key)))
        assertThrows(Exception::class.java) { Crypto.open(sealed, Crypto.newKey()) }
    }

    @Test fun modelCanOnlyFillGapsFromTheDoctorsWords() {
        val words = "Dolo 650 morning one tablet 5 days. Give Febrex at night 2 tablets."
        val rules = parse(words)
        val merged = Grounding.merge(rules, Grounding.parse("""```json
            {"medicines":[{"name":"Dolo","strength":"500","morning":"2","night":"1","days":9},
            {"name":"Febrex","strength":"650 mg","night":"2","days":5},{"name":"Amoxicillin","morning":"1"}]}```""")!!, words)
        assertEquals(rules.medicines[0], merged.rx.medicines[0])
        with(merged.rx.medicines[1]) { assertEquals("Febrex", name); assertEquals("", strength); assertEquals(mapOf(Slot.NIGHT to "2"), doses); assertNull(days) }
        assertEquals(listOf("Amoxicillin"), merged.rejected)
        assertNull(Grounding.parse("sorry, no"))
    }

    @Test fun `a condition named on its own is the diagnosis`() {
        assertEquals("Viral fever", DictationParser.parse("Viral fever. Dolo 650 one tablet morning and night after food 5 days.").diagnosis)
        assertEquals("வைரல் காய்ச்சல்", DictationParser.parse("வைரல் காய்ச்சல். Dolo 650 காலை இரவு.").diagnosis)
        // Symptoms the patient is told to watch for, and small talk, are not.
        assertEquals("", DictationParser.parse("Good afternoon. Dolo 650 one tablet at night. Fever may last two days.").diagnosis)
        assertEquals("", DictationParser.parse("If fever comes back go to hospital.").diagnosis)
    }

    // Real output of the English speech model for "Pantoprazole 40 mg ... Cetirizine 10 mg ...".
    @Test fun `a misheard name is asked about, never merged or corrected`() {
        val p = parse("Pantle-Prisisol 40 mg, 1 tablet in the morning before food. For 7 days. Set irresene 10 mg, 1 tablet at night, for 3 days.")
        assertEquals(listOf("", ""), p.medicines.map { it.name })
        assertEquals(listOf("40 mg", "10 mg"), p.medicines.map { it.strength })
        assertEquals(listOf(7, 3), p.medicines.map { it.days })
        assertEquals(mapOf(Slot.MORNING to "1"), p.medicines[0].doses)
        assertEquals(mapOf(Slot.NIGHT to "1"), p.medicines[1].doses)
        assertFalse(p.canApprove)
        assertEquals("Pantoprazole", Drugs.suggest(p.medicines[0].heard, "40 mg").first().name)
        assertEquals("Cetirizine", Drugs.suggest(p.medicines[1].heard, "10 mg").first().name)
        assertFalse(CareJson.encodeToString(Prescription.serializer(), p).contains("irresene"))
    }

    @Test fun `dosing for a misheard name does not leak into the medicine before it`() {
        val p = parse("Dolo 650 one tablet morning. Set irresene 10 mg one tablet at night for 3 days.")
        assertNull(p.medicines[0].days)
        assertEquals(setOf(Slot.MORNING), p.medicines[0].doses.keys)
        val run = parse("Dolo 650 one tablet morning for 5 days set irresene 10 mg one tablet at night for 3 days")
        assertEquals(listOf(5, 3), run.medicines.map { it.days })
        assertEquals(setOf(Slot.MORNING), run.medicines[0].doses.keys)
        // A plain follow-on sentence still completes the medicine before it.
        assertEquals(5, parse("Dolo 650. One tablet morning and night after food for 5 days.").medicines.single().days)
    }

    @Test fun `strength said in the notes limits the suggestions`() {
        val m = parse("Dolores 650, won't tablet morning and night after food.").medicines.single()
        val s = Drugs.suggest(m.heard, m.strength)
        assertTrue(s.any { it.name == "Dolo" })
        assertTrue(s.all { it.strengths.isEmpty() || "650" in it.strengths })
        assertEquals("650 mg", Drugs.strengthFor(Drugs.find("Dolo")!!, m.heard, m.strength))
    }

    @Test fun `English words in Tamil script are read`() {
        val p = parse("டோலோ சிக்ஸ் ஹண்ட்ரட் அண்ட் ஃபிப்டி ஒன் டேப்லெட் மோர்னிங் நைட் ஆப்டர் பூட் பைவ் டேஸ்")
        with(p.medicines.single()) {
            assertEquals("Dolo", name); assertEquals("650 mg", strength); assertEquals(morningNight, doses); assertEquals(Food.AFTER, food); assertEquals(5, days)
        }
        assertTrue(Drugs.suggest("செட்டியின்", "10 mg").any { it.name == "Cetirizine" })
    }
}
