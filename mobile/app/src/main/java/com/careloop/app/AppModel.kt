package com.careloop.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.careloop.core.Lang
import com.careloop.core.Medicine
import com.careloop.core.Prescription
import com.careloop.core.canApprove
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object Consult : Screen
    data class Share(val case: String) : Screen
    data object OpenLink : Screen
    data class PlanScreen(val plan: String) : Screen
    data object Settings : Screen
    data object Speed : Screen
    data object Welcome : Screen
    data object Login : Screen
    data object Groups : Screen
    data class Group(val id: String) : Screen
}

enum class Mic { IDLE, RECORDING, TRANSCRIBING }

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)
    val acct = AccountModel(app, store)
    val speaker = Speaker(app)
    private val recorder = Recorder()

    // A first visit (nobody signed in, nothing saved) starts on the welcome page; everyone else lands on Home.
    var stack by mutableStateOf(listOf<Screen>(if (!acct.signedIn) Screen.Welcome else Screen.Home)); private set
    val screen get() = stack.last()
    var message by mutableStateOf<String?>(null)

    var mic by mutableStateOf(Mic.IDLE); private set
    var level by mutableFloatStateOf(0f); private set

    // The consultation being written
    var patient by mutableStateOf("")
    var patientLang by mutableStateOf(Lang.TA)
    var speechLang by mutableStateOf(Lang.TA)
    var notes by mutableStateOf("")
    var consented by mutableStateOf(false)
    var draft by mutableStateOf<Prescription?>(null)
    var filledByAi by mutableStateOf(setOf<String>())
    var unsupported by mutableStateOf(listOf<String>())
    var usedModel by mutableStateOf(false)
    var busy by mutableStateOf(false); private set

    val downloads = mutableStateMapOf<ModelPack, Float>()
    private val downloadJobs = mutableMapOf<ModelPack, Job>()

    fun go(s: Screen) { speaker.stop(); stack = if (s == Screen.Home) listOf(s) else stack.filter { it != s } + s }
    fun back() { speaker.stop(); recorder.stop(); if (stack.size > 1) stack = stack.dropLast(1) }

    fun newConsultation() {
        patient = ""; notes = ""; consented = false; draft = null; filledByAi = emptySet(); unsupported = emptyList()
        patientLang = store.data.value.lang; speechLang = patientLang
        go(Screen.Consult)
        // Loading the models takes seconds, so do it while the doctor is still talking.
        viewModelScope.launch { Drafter.warm(getApplication()) }
    }

    /** What each speech model wrote down in the last speed test, next to what was said. */
    var heard by mutableStateOf(emptyMap<Lang, Pair<String, String>>()); private set

    /** Times the draft, then has the phone's own voice read a made-up line to each speech model on the phone. */
    fun testSpeed() = work {
        speaker.stop()
        repeat(3) { Drafter.draft(getApplication(), SAMPLE, Lang.TA) }
        for ((lang, said) in SPOKEN) {
            if (!Transcriber.ready(getApplication(), lang)) continue
            val audio = speaker.sample(getApplication(), said, lang) ?: continue
            var text = ""
            repeat(3) { text = Transcriber.transcribe(getApplication(), audio, lang) }
            heard = heard + (lang to (said to text))
        }
    }

    /** Records until tapped again, then hands back text. The audio is dropped as soon as this returns. */
    fun listen(lang: Lang, maxSeconds: Int, onText: (String) -> Unit) {
        if (mic == Mic.RECORDING) { recorder.stop(); return }
        if (mic != Mic.IDLE) return
        speaker.stop()
        mic = Mic.RECORDING
        viewModelScope.launch {
            try {
                val audio = recorder.record(maxSeconds) { level = it }
                mic = Mic.TRANSCRIBING
                val text = Transcriber.transcribe(getApplication(), audio, lang)
                if (text.isBlank()) message = "I didn't hear anything. Please try again" else onText(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Could not use the microphone"
            } finally {
                mic = Mic.IDLE
                level = 0f
            }
        }
    }

    fun makeDraft(onReady: () -> Unit) = work {
        val d = Drafter.draft(getApplication(), notes, patientLang)
        draft = d.merged.rx.copy(patient = patient.trim())
        filledByAi = d.merged.filled; unsupported = d.merged.rejected; usedModel = d.usedModel
        onReady()
    }

    fun editMedicine(m: Medicine) { draft = draft?.let { d -> d.copy(medicines = d.medicines.map { if (it.id == m.id) m else it }) }; filledByAi = filledByAi - m.id }
    fun removeMedicine(id: String) { draft = draft?.let { d -> d.copy(medicines = d.medicines.filter { it.id != id }) } }
    fun addMedicine() {
        draft = draft?.let { d ->
            val n = (d.medicines.mapNotNull { it.id.drop(1).toIntOrNull() }.maxOrNull() ?: 0) + 1
            d.copy(medicines = d.medicines + Medicine("m$n", ""))
        }
    }

    /** The only way a prescription leaves the draft stage. */
    fun approve() {
        val rx = draft?.takeIf { it.canApprove } ?: return
        acct.targetGroup?.let { group ->
            // Writing for a care group: the approved prescription goes to the group, sealed with the group's key.
            val approved = rx.copy(doctor = store.data.value.doctor.ifBlank { acct.session.user.name }.trim(), approvedAt = System.currentTimeMillis())
            work {
                acct.publish(group, approved)
                acct.targetGroup = null; draft = null
                stack = listOf(Screen.Home, Screen.Groups, Screen.Group(group))
                message = "Approved and shared with the group"
            }
            return
        }
        val case = DoctorCase(UUID.randomUUID().toString(), rx.copy(doctor = store.data.value.doctor.trim(), approvedAt = System.currentTimeMillis()))
        store.update { it.copy(cases = listOf(case) + it.cases) }
        draft = null
        stack = listOf(Screen.Home, Screen.Share(case.id))
        share(case.id)
    }

    fun share(caseId: String) = work {
        val case = store.data.value.cases.first { it.id == caseId }
        val shared = Api.share(case, store.data.value.server)
        store.updateCase(caseId) { shared }
    }

    fun newCode(case: DoctorCase, link: ShareLink) = work {
        val fresh = Api.newCode(case, link)
        store.updateCase(case.id) { c -> c.copy(links = c.links.map { if (it.id == link.id) fresh else it }) }
    }

    suspend fun refreshCase(caseId: String) {
        val case = store.data.value.cases.firstOrNull { it.id == caseId && it.case.isNotEmpty() } ?: return
        runCatching { Api.refresh(case) }.onSuccess { r -> store.updateCase(caseId) { it.copy(events = r.events, log = r.log) } }
    }

    suspend fun refreshPlan(planId: String) {
        val plan = store.plan(planId)?.takeIf { it.session.isNotEmpty() } ?: return
        runCatching {
            if (plan.caregiver) CaregiverWork.refresh(getApplication(), plan)
            else Api.events(plan).let { e -> store.updatePlan(planId) { it.copy(events = e) } }
        }
    }

    fun openLink(link: String, code: String) {
        val address = LinkAddress.parse(link)
        if (address == null) { message = "That link is incomplete. Scan the QR code again or paste the whole link"; return }
        work { addPlan(Api.open(address, code)) }
    }

    /** Opens an approved plan on the doctor's own phone, with no server. Useful offline and for demos. */
    fun openHere(case: DoctorCase) {
        val existing = store.plan("local-${case.id}")
        if (existing != null) go(Screen.PlanScreen(existing.id))
        else addPlan(PatientPlan("local-${case.id}", case.rx, openedAt = System.currentTimeMillis()))
    }

    private fun addPlan(plan: PatientPlan) {
        store.update { d -> d.copy(plans = listOf(plan) + d.plans.filter { it.id != plan.id }) }
        if (!plan.caregiver) Reminders.scheduleAll(getApplication())
        stack = listOf(Screen.Home, Screen.PlanScreen(plan.id))
    }

    fun removePlan(plan: PatientPlan) {
        Reminders.cancel(getApplication(), plan)
        stack = listOf(Screen.Home)
        store.update { d -> d.copy(plans = d.plans.filter { it.id != plan.id }) }
    }

    fun read(lines: List<String>, lang: Lang) = speaker.say(lines, lang) { message = Words(lang).noVoice }

    fun download(pack: ModelPack) {
        if (pack in downloads) { downloadJobs.remove(pack)?.cancel(); downloads.remove(pack); return }
        downloads[pack] = 0f
        downloadJobs[pack] = viewModelScope.launch {
            try {
                ModelDownloader.download(getApplication(), pack) { downloads[pack] = it }
                message = "${pack.title} is ready"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "The download stopped. Tap to continue it"
            } finally {
                downloads.remove(pack)
            }
        }
    }

    /** Runs an account or group action. Its errors show as a message. */
    fun account(block: suspend AccountModel.() -> Unit) = work { acct.block() }

    /** Signs in (login or demo), then lands on the groups list with Home underneath. */
    fun signIn(block: suspend AccountModel.() -> Unit) = work { acct.block(); stack = listOf(Screen.Home) }

    fun signOut() { acct.signOut(); stack = listOf(Screen.Welcome) }

    fun openGroups() = go(if (acct.signedIn) Screen.Groups else Screen.Login)

    fun writeFor(group: String) { acct.targetGroup = group; newConsultation(); patient = acct.view?.detail?.patientName.orEmpty() }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { message = e.message ?: "Something went wrong" } finally { busy = false }
        }
    }

    private companion object {
        val SPOKEN = mapOf(
            Lang.TA to "டோலோ 650 ஒரு மாத்திரை காலை இரவு சாப்பிட்ட பிறகு ஐந்து நாட்கள். நிறைய தண்ணீர் குடிக்கவும்.",
            Lang.HI to "डोलो 650 एक गोली सुबह और रात खाना खाने के बाद पांच दिन। खूब पानी पिएं।",
            Lang.EN to "Dolo 650, one tablet morning and night after food for five days. Drink plenty of water.",
        )

        const val SAMPLE = "Viral fever. Dolo 650 one tablet morning and night after food for 5 days. " +
            "Cetirizine 10 mg at bedtime for 3 days. Drink plenty of water. If breathing is difficult go to hospital. Review after 5 days."
    }

    override fun onCleared() { recorder.stop(); speaker.shutdown() }
}
