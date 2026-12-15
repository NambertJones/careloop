package com.careloop.app

import com.careloop.core.CareJson
import com.careloop.core.Crypto
import com.careloop.core.Prescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

class ApiException(val status: Int, message: String) : IOException(message)

/** https://server/l/{id}#{key}. The key is only ever read here or in the browser, never sent. */
data class LinkAddress(val server: String, val id: String, val key: String) {
    override fun toString() = "$server/l/$id#$key"

    companion object {
        fun parse(text: String): LinkAddress? = runCatching {
            val u = URI(text.trim())
            val id = u.path.removePrefix("/l/")
            require(u.scheme in setOf("http", "https") && u.path.startsWith("/l/") && Regex("[\\w-]+").matches(id) && u.fragment.length == 43)
            LinkAddress("${u.scheme}://${u.authority}", id, u.fragment)
        }.getOrNull()
    }
}

object Api {
    @Serializable private data class NewCase(val sealed: String, val hours: Int)
    @Serializable private data class Created(val case: String, val token: String, val links: List<ShareLink>)
    @Serializable private data class CaseStatus(val events: List<Event>, val log: List<LogEntry>)
    @Serializable private data class Code(val code: String)
    @Serializable private data class Opened(val session: String = "", val role: String, val sealed: String, val events: List<Event>)
    @Serializable private data class NewEvent(val item: String, val status: String, val slot: String)
    @Serializable private data class Events(val events: List<Event>)

    suspend fun share(case: DoctorCase, server: String): DoctorCase {
        val key = Crypto.newKey()
        val sealed = Crypto.seal(CareJson.encodeToString(Prescription.serializer(), case.rx), key)
        val made = call(server, "/api/cases", null, NewCase(sealed, 72), NewCase.serializer(), Created.serializer())
        return case.copy(server = server, case = made.case, token = made.token, key = key, links = made.links)
    }

    /** Returns the case with the pharmacy's substitute notes decrypted. */
    suspend fun refresh(case: DoctorCase): DoctorCase {
        val s = get(case.server, "/api/cases/${case.case}", case.token, CaseStatus.serializer())
        return case.copy(events = readable(s.events, case.key), log = s.log)
    }

    suspend fun newCode(case: DoctorCase, link: ShareLink): ShareLink =
        link.copy(code = call(case.server, "/api/cases/${case.case}/links/${link.id}/code", case.token, null, null, Code.serializer()).code)

    suspend fun open(address: LinkAddress, code: String): PatientPlan {
        val o = call(address.server, "/api/links/${address.id}/unlock", null, Code(code), Code.serializer(), Opened.serializer())
        if (o.role !in setOf("patient", "caregiver")) throw ApiException(403, "This link is for the ${o.role}. Open it in a browser instead")
        val rx = CareJson.decodeFromString(Prescription.serializer(), Crypto.open(o.sealed, address.key))
        return PatientPlan(
            id = address.id, rx = rx, caregiver = o.role == "caregiver", openedAt = System.currentTimeMillis(), server = address.server,
            link = address.id, session = o.session, key = address.key, events = readable(o.events, address.key),
        )
    }

    suspend fun events(plan: PatientPlan): List<Event> =
        readable(get(plan.server, "/api/links/${plan.link}", plan.session, Opened.serializer()).events, plan.key)

    suspend fun record(plan: PatientPlan, item: String, status: String, slot: String) {
        call(plan.server, "/api/links/${plan.link}/events", plan.session, NewEvent(item, status, slot), NewEvent.serializer(), Events.serializer())
    }

    private fun readable(events: List<Event>, key: String) =
        events.map { e -> if (e.note.isEmpty()) e else e.copy(note = runCatching { Crypto.open(e.note, key) }.getOrDefault("")) }

    private suspend fun <R> get(server: String, path: String, token: String, out: KSerializer<R>): R =
        request(server, path, "GET", token, null, out)

    private suspend fun <B, R> call(server: String, path: String, token: String?, body: B?, into: KSerializer<B>?, out: KSerializer<R>): R =
        request(server, path, "POST", token, if (body != null && into != null) CareJson.encodeToString(into, body) else "", out)

    internal suspend fun <R> request(server: String, path: String, method: String, token: String?, body: String?, out: KSerializer<R>): R =
        withContext(Dispatchers.IO) {
            val con = URI(server.trimEnd('/') + path).toURL().openConnection() as HttpURLConnection
            try {
                con.requestMethod = method
                con.connectTimeout = 8000
                con.readTimeout = 15000
                token?.let { con.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    con.doOutput = true
                    con.setRequestProperty("Content-Type", "application/json")
                    con.outputStream.use { it.write(body.toByteArray()) }
                }
                val status = con.responseCode
                if (status !in 200..299) {
                    val detail = runCatching {
                        CareJson.parseToJsonElement(con.errorStream.bufferedReader().readText()).jsonObject.getValue("detail").jsonPrimitive.content
                    }.getOrNull()
                    throw ApiException(status, detail ?: "The server could not do that ($status)")
                }
                CareJson.decodeFromString(out, con.inputStream.bufferedReader().readText())
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                throw ApiException(0, "Can't reach the CareLoop server. Check the connection")
            } finally {
                con.disconnect()
            }
        }
}
