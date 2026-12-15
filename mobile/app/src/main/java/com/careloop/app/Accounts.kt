package com.careloop.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.careloop.core.CareJson
import com.careloop.core.Crypto
import com.careloop.core.Food
import com.careloop.core.Form
import com.careloop.core.Advice
import com.careloop.core.Medicine
import com.careloop.core.Prescription
import com.careloop.core.Slot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.time.LocalDate

// Accounts and care groups. Everything here talks to /api/auth, /api/demo and /api/groups on the server.

@Serializable data class User(val id: Int = 0, val phone: String = "", val name: String = "", val role: String = "", @SerialName("reg_id") val regId: String = "", val verified: Int = 0)
@Serializable data class Person(val id: Int = 0, val name: String = "", val role: String = "", @SerialName("reg_id") val regId: String = "")
@Serializable data class GroupSummary(val id: String, val name: String, @SerialName("patient_name") val patientName: String = "", val closed: Int = 0, @SerialName("my_role") val myRole: String = "")
@Serializable data class GroupDetail(
    val id: String, val name: String, @SerialName("patient_name") val patientName: String = "", val closed: Boolean = false,
    @SerialName("my_role") val myRole: String = "", val doctor: Person = Person(), val members: List<Person> = emptyList(),
    val invites: List<InviteInfo> = emptyList(),
)
@Serializable data class InviteInfo(val id: String = "", val role: String = "")
@Serializable data class GroupEvent(@SerialName("rx_id") val rxId: String = "", val role: String = "", val item: String = "", val status: String = "", val slot: String = "", val note: String = "", val at: Double = 0.0, val name: String? = null)
@Serializable data class SealedRx(val id: String, val sealed: String, val created: Double = 0.0)
@Serializable data class RxList(val role: String = "", val prescriptions: List<SealedRx> = emptyList(), val events: List<GroupEvent> = emptyList())
@Serializable data class GroupRx(val id: String, val rx: Prescription, val created: Double)
@Serializable data class GroupView(val detail: GroupDetail, val prescriptions: List<GroupRx>, val events: List<GroupEvent>)

// A prescription written by the web portal may spell an enum differently; fall back to its default rather than hide the prescription.
private val Lenient = Json(CareJson) { coerceInputValues = true }

@Serializable private data class LoginBody(val phone: String, val code: String, val role: String?, val name: String, @SerialName("reg_id") val regId: String)
@Serializable private data class LoginReply(val token: String, val user: User)
@Serializable private data class DemoBody(val role: String)
@Serializable private data class DemoReply(val token: String, val user: User, val group: String, val key: String, val seeded: Boolean)
@Serializable private data class NewGroupBody(val name: String, @SerialName("patient_name") val patientName: String)
@Serializable private data class Created(val id: String)
@Serializable private data class InviteBody(val role: String)
@Serializable private data class InviteMade(val id: String, val role: String)
@Serializable private data class Joined(val group: String)
@Serializable private data class NewRxBody(val sealed: String, val consent: Boolean)
@Serializable private data class NewGroupEvent(val item: String, val status: String, val slot: String, val note: String)
@Serializable private data class Ok(val ok: Boolean = true)
@Serializable private data class Events(val events: List<GroupEvent> = emptyList())
@Serializable private data class Empty(val none: Int = 0)

/** Who is signed in and the keys of the groups they belong to. Kept in the app's private preferences. */
@Serializable data class Session(val token: String = "", val user: User = User(), val keys: Map<String, String> = emptyMap())

class AccountModel(context: Context, private val store: Store) {
    private val prefs = context.applicationContext.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    var session by mutableStateOf(runCatching { CareJson.decodeFromString(Session.serializer(), prefs.getString("s", "")!!) }.getOrDefault(Session()))
        private set
    val signedIn get() = session.token.isNotEmpty()

    var groups by mutableStateOf(listOf<GroupSummary>()); private set
    var view by mutableStateOf<GroupView?>(null); private set
    /** Set while the doctor writes a prescription for a group; approving then posts it there instead of making a loose link. */
    var targetGroup by mutableStateOf<String?>(null)

    private val server get() = store.data.value.server
    private fun save(s: Session) { session = s; prefs.edit().putString("s", CareJson.encodeToString(Session.serializer(), s)).apply() }
    private fun <B> body(s: kotlinx.serialization.KSerializer<B>, b: B) = CareJson.encodeToString(s, b)
    private suspend fun <R> get(path: String, out: kotlinx.serialization.KSerializer<R>) = Api.request(server, "/api$path", "GET", session.token.ifEmpty { null }, null, out)
    private suspend fun <R> send(path: String, json: String, out: kotlinx.serialization.KSerializer<R>) = Api.request(server, "/api$path", "POST", session.token.ifEmpty { null }, json, out)

    /** One tap: a made-up person of any role, inside the sample group. The first tap also adds a sample prescription. */
    suspend fun demo(role: String) {
        var r = send("/demo/login", body(DemoBody.serializer(), DemoBody(role)), DemoReply.serializer())
        if (!r.seeded) {
            val doc = send("/demo/login", body(DemoBody.serializer(), DemoBody("doctor")), DemoReply.serializer())
            save(Session(doc.token, doc.user, session.keys + (doc.group to doc.key)))
            val sealed = Crypto.seal(CareJson.encodeToString(Prescription.serializer(), SAMPLE.copy(approvedAt = System.currentTimeMillis())), doc.key)
            send("/groups/${doc.group}/prescriptions", body(NewRxBody.serializer(), NewRxBody(sealed, true)), Created.serializer())
            if (role != "doctor") r = send("/demo/login", body(DemoBody.serializer(), DemoBody(role)), DemoReply.serializer()) else r = doc
        }
        save(Session(r.token, r.user, session.keys + (r.group to r.key)))
        loadGroups()
    }

    suspend fun login(phone: String, code: String, role: String, name: String, regId: String) {
        val r = try {
            send("/auth/login", body(LoginBody.serializer(), LoginBody(phone.filter { it.isDigit() || it == '+' }, code.trim(), role, name, regId)), LoginReply.serializer())
        } catch (e: ApiException) {
            if (e.status == 404) throw ApiException(404, "New number: pick your role and enter your name, then try again") else throw e
        }
        save(Session(r.token, r.user, session.keys))
        loadGroups()
    }

    fun signOut() { save(Session(keys = session.keys)); groups = emptyList(); view = null }

    suspend fun loadGroups() { groups = get("/groups", kotlinx.serialization.builtins.ListSerializer(GroupSummary.serializer())) }

    suspend fun createGroup(name: String, patient: String): String {
        val id = send("/groups", body(NewGroupBody.serializer(), NewGroupBody(name.trim(), patient.trim())), Created.serializer()).id
        save(session.copy(keys = session.keys + (id to Crypto.newKey())))
        loadGroups()
        return id
    }

    suspend fun openGroup(id: String) {
        val detail = get("/groups/$id", GroupDetail.serializer())
        val key = session.keys[id]
        val list = get("/groups/$id/prescriptions", RxList.serializer())
        view = GroupView(detail,
            if (key == null) emptyList() else list.prescriptions.mapNotNull { p -> runCatching { GroupRx(p.id, Lenient.decodeFromString(Prescription.serializer(), Crypto.open(p.sealed, key)), p.created) }.getOrNull() },
            if (key == null) list.events else list.events.map { e -> if (e.note.isEmpty()) e else e.copy(note = runCatching { Crypto.open(e.note, key) }.getOrDefault("")) })
    }

    fun hasKey(group: String) = session.keys.containsKey(group)

    /** Makes a one-time invite and returns the whole link. The key rides in the #fragment and never reaches the server. */
    suspend fun invite(group: String, role: String): String {
        val key = session.keys[group] ?: throw ApiException(0, "This phone does not have the group's key")
        val inv = send("/groups/$group/invites", body(InviteBody.serializer(), InviteBody(role)), InviteMade.serializer())
        return "${server.trimEnd('/')}/join/${inv.id}#$key"
    }

    suspend fun join(link: String): String {
        val u = runCatching { URI(link.trim()) }.getOrNull()
        val id = u?.path?.removePrefix("/join/")
        val key = u?.fragment
        if (u == null || u.path?.startsWith("/join/") != true || id.isNullOrEmpty() || key.isNullOrEmpty()) throw ApiException(0, "That invite link is incomplete. Paste the whole link")
        val g = send("/invites/$id/join", "", Joined.serializer()).group
        save(session.copy(keys = session.keys + (g to key)))
        loadGroups()
        return g
    }

    suspend fun publish(group: String, rx: Prescription) {
        val key = session.keys[group] ?: throw ApiException(0, "This phone does not have the group's key")
        send("/groups/$group/prescriptions", body(NewRxBody.serializer(), NewRxBody(Crypto.seal(CareJson.encodeToString(Prescription.serializer(), rx), key), true)), Created.serializer())
        openGroup(group)
    }

    suspend fun record(group: String, rxId: String, item: String, status: String, slot: String = "", note: String = "") {
        val key = session.keys[group]
        val sealedNote = if (note.isNotEmpty() && key != null) Crypto.seal(note, key) else ""
        send("/groups/$group/prescriptions/$rxId/events", body(NewGroupEvent.serializer(), NewGroupEvent(item, status, slot, sealedNote)), Events.serializer())
        openGroup(group)
    }

    suspend fun remove(group: String, userId: Int) {
        Api.request(server, "/api/groups/$group/members/$userId", "DELETE", session.token, null, Ok.serializer())
        openGroup(group)
    }

    suspend fun close(group: String) { send("/groups/$group/close", "", Ok.serializer()); openGroup(group) }

    companion object {
        fun slotOf(slot: Slot, day: LocalDate = LocalDate.now()) = slotKey(day, slot)

        /** Fictional. Matches the web demo. */
        val SAMPLE = Prescription(
            patient = "Ravi K", doctor = "Dr Meena (demo)", diagnosis = "Type 2 diabetes and high blood pressure",
            medicines = listOf(
                Medicine("d1", "Metformin", "500 mg", Form.TABLET, mapOf(Slot.MORNING to "1", Slot.NIGHT to "1"), Food.AFTER, 30),
                Medicine("d2", "Amlodipine", "5 mg", Form.TABLET, mapOf(Slot.MORNING to "1"), null, 30),
                Medicine("d3", "Paracetamol", "500 mg", Form.TABLET, emptyMap(), Food.AFTER, null, asNeeded = true),
            ),
            dos = listOf(Advice("walk"), Advice("water")), donts = listOf(Advice("sugar"), Advice("salt")),
            redFlags = listOf(Advice("chest"), Advice("breath"), Advice("faint")), followUpDays = 14,
        )
    }
}
