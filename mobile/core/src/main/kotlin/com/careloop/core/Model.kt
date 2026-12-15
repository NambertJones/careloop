package com.careloop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

enum class Lang(val tag: String, val label: String) {
    TA("ta-IN", "தமிழ்"), HI("hi-IN", "हिन्दी"), EN("en-IN", "English")
}

enum class Slot(val hour: Int) { MORNING(8), NOON(13), EVENING(17), NIGHT(21) }

enum class Food { BEFORE, AFTER }

enum class Form { TABLET, CAPSULE, SYRUP, DROPS, OINTMENT, INJECTION, INHALER, OTHER }

@Serializable
data class Medicine(
    val id: String,
    val name: String,
    val strength: String = "",
    val form: Form = Form.TABLET,
    /** Amount per slot, such as "1" or "5 ml". Blank when a time was said without a quantity. */
    val doses: Map<Slot, String> = emptyMap(),
    val food: Food? = null,
    val days: Int? = null,
    val asNeeded: Boolean = false,
    val note: String = "",
    /** What speech-to-text wrote where a medicine name should be. Only for the doctor's review, so it is never saved or shared. */
    @Transient val heard: String = "",
)

/** [code] points at a fixed translation. Without one, [text] is shown as the doctor's own words. */
@Serializable
data class Advice(val code: String? = null, val text: String = "")

@Serializable
data class Prescription(
    val v: Int = 1,
    val patient: String = "",
    val lang: Lang = Lang.TA,
    val doctor: String = "",
    val diagnosis: String = "",
    val medicines: List<Medicine> = emptyList(),
    val dos: List<Advice> = emptyList(),
    val donts: List<Advice> = emptyList(),
    val redFlags: List<Advice> = emptyList(),
    val followUpDays: Int? = null,
    /** Epoch millis of the doctor's approval; 0 while this is still a draft. */
    val approvedAt: Long = 0,
)

enum class IssueKind(val blocking: Boolean) {
    NO_MEDICINE(true), NO_NAME(true), NO_TIMING(true), NO_AMOUNT(true), DUPLICATE(true),
    UNKNOWN_DRUG(false), NO_STRENGTH(false), NO_DURATION(false), NO_FOOD(false)
}

data class Issue(val kind: IssueKind, val medicineId: String? = null, val message: String)

/** What still needs the doctor. Blocking issues prevent approval; nothing is ever filled in by guessing. */
fun Prescription.issues(): List<Issue> = buildList {
    if (medicines.isEmpty()) add(Issue(IssueKind.NO_MEDICINE, null, "Add at least one medicine"))
    medicines.forEach { m ->
        fun flag(k: IssueKind, msg: String) = add(Issue(k, m.id, msg))
        if (m.name.isBlank()) flag(IssueKind.NO_NAME, if (m.heard.isBlank()) "Name is missing" else "Which medicine is this?")
        if (!m.asNeeded && m.doses.isEmpty()) flag(IssueKind.NO_TIMING, "When should it be taken?")
        if (m.doses.values.any { it.isBlank() }) flag(IssueKind.NO_AMOUNT, "How much per dose?")
        if (m.name.isNotBlank() && Drugs.find(m.name) == null) flag(IssueKind.UNKNOWN_DRUG, "Not in the drug list. Check the spelling")
        if (m.strength.isBlank() && m.form in setOf(Form.TABLET, Form.CAPSULE)) flag(IssueKind.NO_STRENGTH, "Strength was not stated")
        if (m.days == null) flag(IssueKind.NO_DURATION, "Duration was not stated")
        if (m.food == null && !m.asNeeded) flag(IssueKind.NO_FOOD, "Before or after food was not stated")
    }
    fun contents(m: Medicine) = Drugs.find(m.name)?.generics ?: setOf(m.name.trim().lowercase())
    for (i in medicines.indices) for (j in 0 until i) {
        val shared = (contents(medicines[i]) intersect contents(medicines[j])).filter { it.isNotBlank() }
        if (shared.isNotEmpty())
            add(Issue(IssueKind.DUPLICATE, medicines[i].id, "${medicines[j].name} also contains ${shared.joinToString()}"))
    }
}

val Prescription.canApprove get() = issues().none { it.kind.blocking }

val CareJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
