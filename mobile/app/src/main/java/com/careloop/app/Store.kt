package com.careloop.app

import android.app.Application
import android.content.Context
import android.util.AtomicFile
import com.careloop.core.CareJson
import com.careloop.core.Lang
import com.careloop.core.Medicine
import com.careloop.core.Prescription
import com.careloop.core.Slot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@Serializable
data class ShareLink(val id: String, val role: String, val code: String)

@Serializable
data class Event(val role: String = "", val item: String = "", val status: String = "", val slot: String = "", val note: String = "", val at: Double = 0.0)

@Serializable
data class LogEntry(val role: String = "", val action: String = "", val at: Double = 0.0)

/** A prescription this doctor approved. Server fields are empty until it has been shared. */
@Serializable
data class DoctorCase(
    val id: String, val rx: Prescription, val server: String = "", val case: String = "", val token: String = "", val key: String = "",
    val links: List<ShareLink> = emptyList(), val events: List<Event> = emptyList(), val log: List<LogEntry> = emptyList(),
)

/** A plan on the patient's or caregiver's phone. [doses] maps "medicineId@2026-12-15TNIGHT" to "taken" or "missed". */
@Serializable
data class PatientPlan(
    val id: String, val rx: Prescription, val caregiver: Boolean = false, val openedAt: Long,
    val server: String = "", val link: String = "", val session: String = "", val key: String = "",
    val doses: Map<String, String> = emptyMap(), val scanned: Map<String, String> = emptyMap(),
    val taughtBack: Set<String> = emptySet(), val events: List<Event> = emptyList(),
)

@Serializable
data class AppData(
    val server: String = BuildConfig.SERVER, val doctor: String = "", val lang: Lang = Lang.TA,
    val cases: List<DoctorCase> = emptyList(), val plans: List<PatientPlan> = emptyList(),
)

/** One small JSON file in the app's private storage, shared by the screens, alarms and background work. */
class Store private constructor(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "careloop.json"))
    private val state = MutableStateFlow(
        runCatching { CareJson.decodeFromString(AppData.serializer(), file.readFully().decodeToString()) }.getOrDefault(AppData()))
    val data: StateFlow<AppData> = state

    @Synchronized fun update(change: (AppData) -> AppData) {
        val next = change(state.value)
        if (next == state.value) return
        state.value = next
        val out = file.startWrite()
        try {
            out.write(CareJson.encodeToString(AppData.serializer(), next).toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    fun plan(id: String) = state.value.plans.firstOrNull { it.id == id }
    fun updatePlan(id: String, change: (PatientPlan) -> PatientPlan) =
        update { d -> d.copy(plans = d.plans.map { if (it.id == id) change(it) else it }) }
    fun updateCase(id: String, change: (DoctorCase) -> DoctorCase) =
        update { d -> d.copy(cases = d.cases.map { if (it.id == id) change(it) else it }) }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminders.createChannels(this)
        CaregiverWork.schedule(this)
    }
}

fun slotKey(day: LocalDate, slot: Slot) = "${day}T${slot.name}"
fun doseKey(medicineId: String, day: LocalDate, slot: Slot) = "$medicineId@${slotKey(day, slot)}"

private fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

val PatientPlan.startDay: LocalDate get() = day(openedAt)

/** Medicines due in [slot] on [day]. A medicine with no stated duration keeps reminding until the plan is removed. */
fun PatientPlan.due(day: LocalDate, slot: Slot): List<Medicine> = rx.medicines.filter { m ->
    val n = day.toEpochDay() - startDay.toEpochDay()
    slot in m.doses && !m.asNeeded && n >= 0 && (m.days == null || n < m.days!!)
}

/** False for a time that had already passed when the patient opened the plan, so it never counts as missed. */
fun PatientPlan.countsFrom(day: LocalDate, slot: Slot): Boolean =
    !day.atTime(slot.hour, 0).isBefore(LocalDateTime.ofInstant(Instant.ofEpochMilli(openedAt), ZoneId.systemDefault()))
