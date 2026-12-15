package com.careloop.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.careloop.app.*
import com.careloop.core.Food
import com.careloop.core.Slot
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val ROLES = listOf("doctor" to "Doctor", "patient" to "Patient", "pharmacy" to "Pharmacy", "nurse" to "Nurse", "caregiver" to "Caregiver")
private fun roleName(role: String) = ROLES.firstOrNull { it.first == role }?.second ?: role
private val timeFormat = DateTimeFormatter.ofPattern("d MMM, h:mm a")
private fun at(sec: Double) = timeFormat.format(Instant.ofEpochSecond(sec.toLong()).atZone(ZoneId.systemDefault()))

// --- Care groups: the list, creating one (doctors), joining by invite link ------------------------------------------------

@Composable fun GroupsScreen(model: AppModel) {
    val a = model.acct
    var name by remember { mutableStateOf("") }
    var patient by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { runCatching { a.loadGroups() } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Care groups", "${a.session.user.name}, ${roleName(a.session.user.role)}", onBack = model::back,
            action = { IconButton({ model.signOut() }) { Icon(Icons.Default.Logout, "Sign out") } })
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (a.session.user.role == "doctor") item {
                Panel {
                    Text("New care group", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (a.session.user.verified == 0) Text("Your doctor registration is waiting for verification.", color = muted)
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Group name") }, singleLine = true)
                    OutlinedTextField(patient, { patient = it }, Modifier.fillMaxWidth(), label = { Text("Patient name") }, singleLine = true)
                    MainButton("Create group", { model.account { val id = createGroup(name, patient); name = ""; patient = ""; model.go(Screen.Group(id)) } },
                        Modifier.fillMaxWidth(), enabled = name.isNotBlank() && a.session.user.verified != 0, busy = model.busy)
                }
            } else item {
                Panel {
                    Text("Join with an invite", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Paste the link your doctor sent you.", style = type.bodyMedium, color = muted)
                    OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text("Invite link") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    MainButton("Join", { model.account { val id = join(link); link = ""; model.go(Screen.Group(id)) } }, Modifier.fillMaxWidth(), enabled = link.isNotBlank(), busy = model.busy)
                }
            }
            item { Section("Your groups") }
            if (a.groups.isEmpty()) item { Text(if (a.session.user.role == "doctor") "No groups yet. Create one above." else "You are not in a group yet.", color = muted) }
            items(a.groups, key = { it.id }) { g ->
                Panel(onClick = { model.go(Screen.Group(g.id)) }) {
                    Text(g.name, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(listOf(roleName(g.myRole), g.patientName, if (g.closed != 0) "Closed" else "").filter { it.isNotBlank() }.joinToString(" · "), color = muted)
                }
            }
        }
    }
}

// --- One group: people, invites, prescription and what each role can record -----------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable fun GroupScreen(model: AppModel, id: String) {
    val a = model.acct
    val context = LocalContext.current
    var invite by remember { mutableStateOf("") }
    LaunchedEffect(id) {
        while (true) {
            runCatching { a.openGroup(id) }.onFailure { if (a.view?.detail?.id != id) model.message = it.message }
            delay(8000)
        }
    }
    val v = a.view?.takeIf { it.detail.id == id }
    Column(Modifier.fillMaxSize()) {
        TopBar(v?.detail?.name ?: "Care group", v?.detail?.let { listOf(it.patientName, "You: " + roleName(it.myRole)).filter { s -> s.isNotBlank() }.joinToString(" · ") }, onBack = model::back)
        if (v == null) { Box(Modifier.fillMaxSize()) { CircularProgressIndicator(Modifier.padding(32.dp)) }; return@Column }
        val d = v.detail
        val doctor = d.myRole == "doctor"
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val people = listOf(d.doctor) + d.members
                val tones = listOf(Yellow, Ink, Color(0xFF8FA6FF))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(IqooBlue).padding(20.dp)) {
                    Text(d.patientName.ifBlank { d.name }, color = Color.White, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 32.sp)
                    Text("You are the ${roleName(d.myRole).lowercase()}${if (d.closed) ". This group is closed" else ""}", Modifier.padding(top = 4.dp), color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                    Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                            people.take(4).forEachIndexed { i, p ->
                                Box(Modifier.size(40.dp).clip(CircleShape).background(tones[i % 3]).border(2.dp, IqooBlue, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(p.name.trim().take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (people.size > 4) Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White).border(2.dp, IqooBlue, CircleShape), contentAlignment = Alignment.Center) { Text("+${people.size - 4}", color = IqooBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        }
                        Text("${people.size} in the care team", Modifier.padding(start = 14.dp), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            if (!a.hasKey(id)) item { Panel { Text("This phone does not have the group's key, so prescriptions can't be opened here. Join again with a new invite.", color = muted) } }
            item {
                Panel {
                    Text("People in this group", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${d.doctor.name}  ·  Doctor")
                    d.members.forEach { m ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("${m.name}  ·  ${roleName(m.role)}", Modifier.weight(1f))
                            if (doctor && !d.closed) TextButton({ model.account { remove(id, m.id) } }) { Text("Remove") }
                        }
                    }
                    if (d.members.isEmpty()) Text("Nobody has joined yet.", color = muted)
                }
            }
            if (!d.closed && (doctor || d.myRole == "patient") && a.hasKey(id)) item {
                Panel {
                    Text(if (doctor) "Invite someone" else "Invite a caregiver", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Each link is for one person in one role and works once. The key is inside the link and never reaches the server.", style = type.bodyMedium, color = muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (if (doctor) ROLES.drop(1) else ROLES.filter { it.first == "caregiver" }).forEach { (r, label) ->
                            QuietButton(label, { model.account { invite = invite(id, r) } }, enabled = !model.busy)
                        }
                    }
                    if (invite.isNotEmpty()) {
                        Text(invite, style = type.bodyMedium, color = muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MainButton("Share", {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invite), "Send invite"))
                            }, icon = Icons.Default.Share)
                            QuietButton("Copy", {
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("invite", invite)); model.message = "Link copied"
                            })
                        }
                    }
                }
            }
            if (doctor && !d.closed && a.hasKey(id)) item { MainButton("New prescription", { model.writeFor(id) }, Modifier.fillMaxWidth(), icon = Icons.Default.Mic) }
            item { Section("Prescription") }
            val latest = v.prescriptions.firstOrNull()
            if (latest == null) item { Text(if (doctor) "Nothing shared yet. Tap New prescription." else "The doctor has not shared a prescription yet.", color = muted) }
            else {
                item { Text("Approved ${at(latest.created)}", style = type.bodyMedium, color = muted) }
                items(latest.rx.medicines, key = { it.id }) { m -> MedicineCard(model, id, d, latest, m, v.events.filter { it.rxId == latest.id }) }
                val advice = (latest.rx.dos + latest.rx.donts).map { ADVICE[it.code] ?: it.text }
                if (d.myRole != "pharmacy" && advice.isNotEmpty()) item { Panel { Text("Care advice", fontWeight = FontWeight.SemiBold); advice.forEach { Text("• $it") } } }
                val flags = latest.rx.redFlags.map { ADVICE[it.code] ?: it.text }
                if (d.myRole != "pharmacy" && flags.isNotEmpty()) item { DangerPanel { Text("Go to hospital at once if", fontWeight = FontWeight.SemiBold); flags.forEach { Text("• $it") } } }
            }
            if (doctor && !d.closed) item { QuietButton("Close this group", { model.account { close(id) } }, Modifier.fillMaxWidth()) }
        }
    }
}

private val ADVICE = mapOf(
    "water" to "Drink plenty of water", "rest" to "Take rest", "walk" to "Walk every day", "light_food" to "Eat light, soft food", "steam" to "Take steam inhalation",
    "oily" to "Avoid oily food", "spicy" to "Avoid spicy food", "sugar" to "Avoid sugar and sweets", "salt" to "Reduce salt", "cold" to "Avoid cold drinks and ice cream",
    "alcohol" to "Do not drink alcohol", "smoking" to "Do not smoke", "lifting" to "Do not lift heavy things", "breath" to "Difficulty breathing", "chest" to "Chest pain",
    "fever" to "Fever that does not come down", "vomit" to "Repeated vomiting", "rash" to "Skin rash or swelling", "bleed" to "Bleeding", "faint" to "Fainting or severe dizziness",
)
private val SLOT_NAMES = mapOf(Slot.MORNING to "Morning", Slot.NOON to "Afternoon", Slot.EVENING to "Evening", Slot.NIGHT to "Night")

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun MedicineCard(model: AppModel, group: String, d: GroupDetail, rx: GroupRx, m: com.careloop.core.Medicine, events: List<GroupEvent>) {
    val mine = events.filter { it.item == m.id }
    var substitute by remember { mutableStateOf<String?>(null) }
    fun rec(status: String, slot: String = "", note: String = "") = model.account { record(group, rx.id, m.id, status, slot, note) }
    Panel {
        Text("${m.name} ${m.strength}".trim(), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
        val facts = m.doses.entries.sortedBy { it.key }.map { "${SLOT_NAMES[it.key]}: ${it.value} ${m.form.name.lowercase()}" } +
            listOfNotNull(if (m.asNeeded) "Only when needed" else null, when (m.food) { Food.AFTER -> "After food"; Food.BEFORE -> "Before food"; null -> null },
                m.days?.takeIf { it > 0 }?.let { "$it day${if (it == 1) "" else "s"}" } ?: "Duration not stated")
        Text(facts.joinToString("  ·  "), style = type.bodyMedium, color = muted)
        when (d.myRole) {
            "pharmacy" -> {
                val last = mine.lastOrNull { it.role == "pharmacy" }?.takeIf { it.status != "pending" }
                if (last != null) StatusLine("${mapOf("dispensed" to "Dispensed", "out_of_stock" to "Out of stock", "substitute" to "Substitute suggested: ${last.note}")[last.status]}, ${at(last.at)}", last.status == "dispensed")
                if (substitute != null) {
                    OutlinedTextField(substitute!!, { substitute = it }, Modifier.fillMaxWidth(), label = { Text("Substitute name and strength") }, singleLine = true)
                    Text("The doctor must agree before you dispense a substitute.", style = type.bodyMedium, color = muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MainButton("Send suggestion", { rec("substitute", note = substitute!!.trim()); substitute = null }, enabled = substitute!!.isNotBlank())
                        QuietButton("Cancel", { substitute = null })
                    }
                } else if (last != null) QuietButton("Change", { rec("pending") })
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainButton("Dispensed", { rec("dispensed") }); QuietButton("Out of stock", { rec("out_of_stock") }); QuietButton("Substitute", { substitute = "" })
                }
            }
            "nurse", "patient" -> {
                val status = if (d.myRole == "nurse") "given" else "taken"
                m.doses.keys.sorted().forEach { s ->
                    val slot = AccountModel.slotOf(s)
                    val done = mine.firstOrNull { it.role == d.myRole && it.slot == slot && it.status == status }
                    if (done != null) StatusLine("${SLOT_NAMES[s]} dose $status, ${at(done.at)}", true)
                    else QuietButton("Mark ${SLOT_NAMES[s]!!.lowercase()} dose $status", { rec(status, slot) }, Modifier.fillMaxWidth())
                }
            }
            else -> mine.takeLast(5).reversed().forEach { e ->
                StatusLine("${e.name ?: e.role}: ${e.status.replace('_', ' ')}${if (e.slot.isNotEmpty()) " · " + e.slot.replace("T", " ") else ""}${if (e.note.isNotEmpty()) " · " + e.note else ""}",
                    e.status in setOf("taken", "given", "dispensed"))
            }
        }
    }
}
