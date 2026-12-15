package com.careloop.core

import kotlinx.serialization.Serializable

/**
 * Joins what the rules read with what a language model proposes. The rules always win. The model may only
 * fill a gap, and only with something that can be found in the doctor's own words.
 */
object Grounding {
    @Serializable
    data class ProposedMedicine(
        val name: String = "", val strength: String = "",
        val morning: String = "", val noon: String = "", val evening: String = "", val night: String = "",
        val food: String = "", val days: Int? = null,
    ) {
        val slots get() = mapOf(Slot.MORNING to morning, Slot.NOON to noon, Slot.EVENING to evening, Slot.NIGHT to night)
            .mapValues { it.value.trim() }.filterValues { it.isNotEmpty() && it != "0" }
    }

    @Serializable
    data class Proposal(val medicines: List<ProposedMedicine> = emptyList(), val diagnosis: String = "")

    /** [filled] lists the medicine ids the model added something to. [rejected] lists names it could not support. */
    data class Merged(val rx: Prescription, val filled: Set<String> = emptySet(), val rejected: List<String> = emptyList())

    const val PROMPT = """You extract medicines from a doctor's notes. The notes may mix Tamil, Hindi and English.
Reply with JSON only, in this shape:
{"diagnosis":"","medicines":[{"name":"","strength":"","morning":"","noon":"","evening":"","night":"","food":"","days":null}]}
Rules:
- morning, noon, evening, night: the amount taken then, such as "1". Use "" if not taken then.
- food: "before", "after" or "".
- Copy only what the notes say. Never add a medicine, strength, time or duration that is not stated. Use "" or null instead.

Notes:
"""

    fun parse(reply: String): Proposal? {
        val json = reply.substring(reply.indexOf('{').takeIf { it >= 0 } ?: return null, reply.lastIndexOf('}') + 1)
        return runCatching { CareJson.decodeFromString(Proposal.serializer(), json) }.getOrNull()
    }

    fun merge(rules: Prescription, proposal: Proposal, words: String): Merged {
        val filled = mutableSetOf<String>()
        val rejected = mutableListOf<String>()
        val meds = rules.medicines.toMutableList()
        for (p in proposal.medicines.filter { it.name.isNotBlank() }) {
            val at = meds.indexOfFirst { same(it.name, p.name) }.takeIf { it >= 0 }
                ?: meds.indexOfFirst { it.name.isBlank() && it.heard.contains(p.name.trim(), ignoreCase = true) }
            if (at < 0 && !saidName(p.name, words)) { rejected += p.name; continue }
            val old = if (at >= 0) meds[at].let { if (it.name.isBlank()) it.copy(name = p.name.trim(), heard = "") else it } else Medicine("m${meds.size + 1}", p.name.trim(), form = Drugs.find(p.name)?.form ?: Form.TABLET)
            // With several medicines, a value must come from that medicine's own stretch of the notes.
            val near = stretch(old.name, words, meds.map { it.name } + proposal.medicines.map { it.name })
            val new = fill(old, p, near)
            if (at < 0 || new != meds[at]) filled += new.id
            if (at >= 0) meds[at] = new else meds += new
        }
        val diagnosis = rules.diagnosis.ifBlank { proposal.diagnosis.trim().takeIf { it.length >= 3 && words.contains(it, ignoreCase = true) }.orEmpty() }
        return Merged(rules.copy(medicines = meds, diagnosis = diagnosis), filled, rejected)
    }

    private fun fill(m: Medicine, p: ProposedMedicine, near: String): Medicine {
        val strength = m.strength.ifBlank { p.strength.trim().takeIf { s -> s.any(Char::isDigit) && numbersIn(s).all { it in numbersIn(near) } }.orEmpty() }
        val slots = p.slots.filterKeys { Phrases.mentions(near, it) }.mapValues { (_, a) -> if (Phrases.saysAmount(near, a)) a else "" }
        return m.copy(
            strength = strength,
            doses = if (m.doses.isEmpty()) slots else m.doses.mapValues { (slot, a) -> a.ifBlank { slots[slot].orEmpty() } },
            days = m.days ?: p.days?.takeIf { it == Phrases.days(near) },
        )
    }

    private fun numbersIn(s: String) = Regex("\\d+(?:\\.\\d+)?").findAll(s).map { it.value }.toSet()

    private fun same(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true) ||
        Drugs.find(a)?.let { it.name == Drugs.find(b)?.name } == true

    private fun saidName(name: String, words: String) = name.trim().length >= 4 &&
        (words.contains(name.trim(), ignoreCase = true) || Drugs.find(name)?.let { d -> Drugs.mentions(words).any { it.drug.name == d.name } } == true)

    private fun startOf(name: String, words: String): Int =
        Drugs.mentions(words).firstOrNull { same(it.drug.name, name) }?.start ?: words.indexOf(name.trim(), ignoreCase = true)

    private fun stretch(name: String, words: String, all: List<String>): String {
        val start = startOf(name, words).takeIf { it >= 0 } ?: return ""
        val next = all.filterNot { same(it, name) || it.isBlank() }.map { startOf(it, words) }.filter { it > start }.minOrNull()
        return words.substring(start, next ?: words.length)
    }
}
