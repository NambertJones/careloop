package com.careloop.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.careloop.app.*
import com.careloop.core.*
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

@Composable fun OpenLinkScreen(model: AppModel) {
    var link by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val valid = LinkAddress.parse(link) != null
    Column(Modifier.fillMaxSize()) {
        TopBar("Open a care plan", onBack = model::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!valid) {
                Text("Point the camera at the doctor's QR code", style = type.titleMedium)
                LiveReader(Look.QR, Modifier.fillMaxWidth().aspectRatio(1f)) { if (LinkAddress.parse(it) != null) link = it }
                OutlinedTextField(link, { s -> link = Regex("https?://\\S+").find(s)?.value ?: s }, Modifier.fillMaxWidth(), label = { Text("Or paste the link") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            } else {
                StatusLine("Link found", true)
                OutlinedTextField(code, { s -> code = s.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(), label = { Text("6-digit code from the doctor") }, singleLine = true,
                    textStyle = type.headlineMedium.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                MainButton("Open care plan", { model.openLink(link, code) }, Modifier.fillMaxWidth(), enabled = code.length == 6, busy = model.busy)
                TextButton({ link = ""; code = "" }) { Text("Use a different link") }
            }
        }
    }
}

@Composable fun PatientScreen(model: AppModel, plan: PatientPlan) {
    val w = remember(plan.rx.lang) { Words(plan.rx.lang) }
    var tab by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(plan.id) { while (true) { model.refreshPlan(plan.id); delay(10_000) } }
    Column(Modifier.fillMaxSize()) {
        TopBar(plan.rx.patient.ifBlank { w.plan }, plan.rx.diagnosis, onBack = model::back) {
            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
            DropdownMenu(menu, { menu = false }) {
                if (!plan.caregiver) DropdownMenuItem({ Text("Demo: ring a reminder now") }, { menu = false; Reminders.demo(context, plan) })
                DropdownMenuItem({ Text("Remove this plan") }, { menu = false; model.removePlan(plan) })
            }
        }
        if (plan.caregiver) { PlanTab(model, plan, w); return@Column }
        Pills(listOf(Step(w.today, true, Icons.Default.Today), Step(w.plan, true, Icons.Default.MedicalServices), Step(w.scan, true, Icons.Default.CameraAlt), Step(w.teach, true, Icons.Default.RecordVoiceOver)), tab) { tab = it; model.speaker.stop() }
        when (tab) {
            0 -> TodayTab(plan, w)
            1 -> PlanTab(model, plan, w)
            2 -> ScanTab(model, plan, w)
            3 -> TeachTab(model, plan, w)
        }
    }
}

@Composable private fun ColumnScope.TodayTab(plan: PatientPlan, w: Words) {
    val context = LocalContext.current
    val l = plan.rx.lang
    val today = LocalDate.now()
    val slots = Slot.entries.filter { plan.due(today, it).isNotEmpty() }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (slots.isEmpty()) item { Text(w.noDoses, style = type.headlineSmall) }
        items(slots) { s ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(s.icon, null, Modifier.size(36.dp), tint = s.tint)
                    Text(Plan.slot(s, l), Modifier.padding(start = 12.dp), style = type.headlineSmall, fontWeight = FontWeight.Bold)
                }
                val due = plan.due(today, s)
                due.forEach { m ->
                    val status = plan.doses[doseKey(m.id, today, s)]
                    Text("${m.name} ${m.strength}".trim(), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(Plan.amount(m.doses.getValue(s), m.form, l), m.food?.let { Plan.food(it, l) }).joinToString(", "), style = type.titleMedium, color = muted)
                    if (status != null) StatusLine(if (status == "taken") w.takenDone else w.missed, status == "taken")
                }
                val open = due.filter { plan.doses[doseKey(it.id, today, s)] == null }
                // A dose can be marked from two hours before its time, so tonight's isn't ticked off at noon by mistake.
                if (open.isNotEmpty() && LocalTime.now().hour < s.hour - 2) Text("%d:00".format(if (s.hour > 12) s.hour - 12 else s.hour) + if (s.hour < 12) " AM" else " PM", style = type.titleMedium, color = muted)
                else if (open.isNotEmpty()) MainButton(w.taken, { open.forEach { Reminders.record(context, plan.id, it.id, today, s, "taken") } }, Modifier.fillMaxWidth(), Icons.Default.Check)
                else if (due.any { plan.doses[doseKey(it.id, today, s)] == "missed" }) Text(w.missedHelp, style = type.bodyLarge)
            }
        }
    }
}

@Composable private fun ColumnScope.PlanTab(model: AppModel, plan: PatientPlan, w: Words) {
    val l = plan.rx.lang
    val rx = plan.rx
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(rx.medicines, key = { it.id }) { m ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${m.name} ${m.strength}".trim(), Modifier.weight(1f), style = type.headlineSmall, fontWeight = FontWeight.Bold)
                    IconButton({ model.read(listOf(Plan.medicine(m, l)), l) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, w.listen, tint = Yellow) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slot.entries.filter { it in m.doses }.forEach { s ->
                        Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface) {
                            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(s.icon, null, Modifier.size(40.dp), tint = s.tint)
                                Text(Plan.slot(s, l), style = type.titleMedium)
                                Text(m.doses.getValue(s), style = type.headlineMedium, fontWeight = FontWeight.Bold)
                                if ("ml" !in m.doses.getValue(s)) Text(Plan.form(m.form, l), style = type.bodyMedium, color = muted)
                            }
                        }
                    }
                }
                if (m.asNeeded) Tag(Plan.asNeeded(l))
                m.food?.let { f -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Restaurant, null, tint = muted); Text(Plan.food(f, l), Modifier.padding(start = 12.dp), style = type.titleMedium) } }
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.DateRange, null, tint = muted); Text(m.days?.let { Plan.days(it, l) } ?: Plan.untilTold(l), Modifier.padding(start = 12.dp), style = type.titleMedium) }
                plan.events.lastOrNull { it.role == "pharmacy" && it.item == m.id }?.let { e -> w.pharmacyStatus(e.status, e.note)?.let { StatusLine("${w.pharmacy}: $it", e.status == "dispensed") } }
                if (plan.caregiver) plan.events.filter { it.role == "patient" && it.item == m.id }.takeLast(4).reversed().forEach { e ->
                    val (day, slot) = e.slot.split("T").let { it[0] to runCatching { Slot.valueOf(it[1]) }.getOrNull() }
                    if (slot != null) StatusLine("$day ${Plan.slot(slot, l)}: ${if (e.status == "taken") w.takenDone else w.missed}", e.status == "taken")
                }
            }
        }
        if (rx.dos.isNotEmpty()) item { AdvicePanel(w.dos, rx.dos, l, "✅") }
        if (rx.donts.isNotEmpty()) item { AdvicePanel(w.donts, rx.donts, l, "🚫") }
        if (rx.redFlags.isNotEmpty()) item {
            DangerPanel {
                Text(Plan.redFlagTitle(l), style = type.titleLarge, fontWeight = FontWeight.Bold)
                rx.redFlags.forEach { AdviceLine(it, l, "⚠️") }
            }
        }
        rx.followUpDays?.let { n -> item { Panel { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Event, null, tint = Yellow); Text(Plan.followUp(n, l), Modifier.padding(start = 12.dp), style = type.titleMedium) } } } }
    }
    MainButton(w.listen, { model.read(Plan.spoken(rx), l) }, Modifier.fillMaxWidth().padding(16.dp), Icons.AutoMirrored.Filled.VolumeUp)
}

@Composable private fun AdvicePanel(title: String, list: List<Advice>, l: Lang, icon: String) = Panel {
    Text(title, style = type.titleLarge, fontWeight = FontWeight.Bold)
    list.forEach { AdviceLine(it, l, icon) }
}

@Composable private fun AdviceLine(a: Advice, l: Lang, icon: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(a.icon(icon), fontSize = 30.sp)
    Column(Modifier.padding(start = 14.dp)) {
        Text(a.text(l), style = type.titleMedium)
        if (a.code == null && l != Lang.EN) Text(Words(l).doctorSays, style = type.bodyMedium, color = muted)
    }
}

@Composable private fun ColumnScope.ScanTab(model: AppModel, plan: PatientPlan, w: Words) {
    val context = LocalContext.current
    val l = plan.rx.lang
    var seen by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<StripCheck.Result?>(null) }
    var reading by remember { mutableStateOf(false) }
    val check = { text: String ->
        reading = false
        val r = StripCheck.check(plan.rx, text, plan.scanned)
        result = r
        if (r.verdict == StripCheck.Verdict.MATCH) model.store.updatePlan(plan.id) { it.copy(scanned = it.scanned + (r.medicine!!.id to r.seen)) }
        model.read(listOf(StripCheck.message(r, l)), l)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { reading = true; readPhoto(context, it, check) } }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val r = result
        if (r == null) {
            Text(w.scanHint, style = type.titleMedium)
            LiveReader(Look.STRIP, Modifier.fillMaxWidth().aspectRatio(3f / 4f)) { seen = it }
        } else {
            val good = r.verdict == StripCheck.Verdict.MATCH
            val icon = if (good) Icons.Default.CheckCircle else if (r.verdict in setOf(StripCheck.Verdict.UNSURE, StripCheck.Verdict.CHECK_STRENGTH)) Icons.AutoMirrored.Filled.Help else Icons.Default.Dangerous
            val body: @Composable ColumnScope.() -> Unit = {
                Icon(icon, null, Modifier.size(72.dp), tint = if (good) Good else if (icon == Icons.AutoMirrored.Filled.Help) Yellow else Bad)
                Text(StripCheck.message(r, l), style = type.headlineSmall, fontWeight = FontWeight.SemiBold)
            }
            if (icon == Icons.Default.Dangerous) DangerPanel(content = body) else Panel(content = body)
            QuietButton(w.again, { result = null; seen = ""; model.speaker.stop() }, Modifier.fillMaxWidth(), Icons.Default.CameraAlt)
        }
        plan.rx.medicines.filter { it.id in plan.scanned }.forEach { StatusLine("${it.name} ${it.strength}".trim(), true) }
    }
    if (result == null) Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalIconButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.size(56.dp)) { Icon(Icons.Default.PhotoLibrary, "Choose a photo") }
        MainButton(w.check, { check(seen) }, Modifier.weight(1f), Icons.Default.Search, busy = reading)
    }
}

@Composable private fun ColumnScope.TeachTab(model: AppModel, plan: PatientPlan, w: Words) {
    val context = LocalContext.current
    val l = plan.rx.lang
    val meds = plan.rx.medicines
    var index by remember { mutableIntStateOf(meds.indexOfFirst { it.id !in plan.taughtBack }.coerceAtLeast(0)) }
    var typed by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var tries by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<TeachBack.Result?>(null) }
    val m = meds[index]

    LaunchedEffect(index) { model.read(listOf(TeachBack.question(m, l)), l) }
    val judge = { text: String ->
        heard = text
        val r = TeachBack.check(m, text)
        result = r
        tries++
        if (r.verdict == TeachBack.Verdict.CORRECT) model.store.updatePlan(plan.id) { it.copy(taughtBack = it.taughtBack + m.id) }
        model.read(listOf(TeachBack.feedback(m, r, l)) + if (r.verdict != TeachBack.Verdict.CORRECT && tries >= 3) listOf(w.askPerson) else emptyList(), l)
    }
    val speak = { if (!Transcriber.ready(context, l)) model.message = w.noSpeechPack else model.listen(l, 25, judge) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) speak() }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("${index + 1} / ${meds.size}", style = type.titleMedium, color = muted)
        Text(TeachBack.question(m, l), style = type.headlineSmall, fontWeight = FontWeight.SemiBold)
        if (model.mic != Mic.IDLE) MicStatus(model, w.answer, w.thinking)
        val r = result
        if (r != null) {
            val ok = r.verdict == TeachBack.Verdict.CORRECT
            Panel {
                Text(w.heard(heard), style = type.bodyLarge, color = muted)
                Row { Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Info, null, Modifier.size(32.dp), tint = if (ok) Good else Yellow); Text(TeachBack.feedback(m, r, l), Modifier.padding(start = 12.dp), style = type.titleLarge) }
                if (!ok && tries >= 3) Text(w.askPerson, style = type.titleMedium, color = Yellow)
            }
            if (ok && meds.all { it.id in plan.taughtBack }) StatusLine(w.allUnderstood, true)
        }
        if (result?.verdict != TeachBack.Verdict.CORRECT) {
            OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text(w.typeAnswer) }, textStyle = type.titleMedium)
            if (typed.isNotBlank()) QuietButton(w.submit, { judge(typed); typed = "" }, Modifier.fillMaxWidth())
        }
    }
    val done = result?.verdict == TeachBack.Verdict.CORRECT
    if (done && index < meds.lastIndex) MainButton(w.next, { index++; result = null; tries = 0; heard = "" }, Modifier.fillMaxWidth().padding(16.dp))
    else if (!done) MainButton(if (model.mic == Mic.RECORDING) w.stop else w.answer, {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) speak() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }, Modifier.fillMaxWidth().padding(16.dp), if (model.mic == Mic.RECORDING) Icons.Default.Stop else Icons.Default.Mic, enabled = model.mic != Mic.TRANSCRIBING)
}
