package com.careloop.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.careloop.app.*
import com.careloop.core.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

@Composable fun ConsultScreen(model: AppModel, data: AppData) {
    var step by remember { mutableIntStateOf(if (model.draft != null) 1 else 0) }
    val draft = model.draft
    Column(Modifier.fillMaxSize()) {
        TopBar(model.patient.ifBlank { "New consultation" }, if (data.doctor.isBlank()) null else data.doctor, onBack = model::back)
        Pills(listOf(Step("Notes", true), Step("Review", draft != null), Step("Share", false)), step) { step = it }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        if (step == 0 || draft == null) NotesStep(model) { step = 1 } else ReviewStep(model, draft)
    }
}

@Composable private fun ColumnScope.NotesStep(model: AppModel, onDraft: () -> Unit) {
    val context = LocalContext.current
    var askConsent by remember { mutableStateOf(false) }
    val record = {
        if (!Transcriber.ready(context, model.speechLang)) model.message = "Download ${Transcriber.pack(model.speechLang).title} in Settings to dictate, or type the notes"
        else model.listen(model.speechLang, 600) { model.notes = (model.notes.trimEnd() + " " + it).trim() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) record() else model.message = "Allow the microphone to dictate" }
    val withPermission = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) record() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.careloop.app.R.drawable.orb), null,
                Modifier.fillMaxWidth().height(300.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
        item { OutlinedTextField(model.patient, { model.patient = it }, Modifier.fillMaxWidth(), label = { Text("Patient's name") }, singleLine = true, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words)) }
        item {
            Text("Patient's language", style = type.bodyMedium, color = muted)
            Choice(Lang.entries.map { it to it.label }, model.patientLang, Modifier.padding(top = 6.dp)) { model.patientLang = it }
        }
        item {
            Text("You are speaking", style = type.bodyMedium, color = muted)
            Choice(Lang.entries.map { it to it.label }, model.speechLang, Modifier.padding(top = 6.dp)) { model.speechLang = it }
        }
        item {
            OutlinedTextField(model.notes, { model.notes = it }, Modifier.fillMaxWidth().heightIn(min = 190.dp), label = { Text("Diagnosis, medicines, advice, warning signs") },
                placeholder = { Text("Dolo 650, one tablet morning and night after food, 5 days. Drink plenty of water. If breathing is difficult, go to hospital. Review after 5 days.") })
        }
        if (model.mic != Mic.IDLE) item { MicStatus(model) }
    }
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        QuietButton(if (model.mic == Mic.RECORDING) "Stop" else "Speak", { if (model.mic == Mic.RECORDING || model.consented) withPermission() else askConsent = true },
            Modifier.weight(1f), if (model.mic == Mic.RECORDING) Icons.Default.Stop else Icons.Default.Mic, enabled = model.mic != Mic.TRANSCRIBING)
        MainButton("Make draft", { model.makeDraft(onDraft) }, Modifier.weight(1f), enabled = model.notes.isNotBlank() && model.mic == Mic.IDLE, busy = model.busy)
    }
    if (askConsent) AlertDialog(
        onDismissRequest = { askConsent = false },
        title = { Text("Has the patient agreed?") },
        text = { Text("Tell the patient you are recording to write their care plan. The sound stays on this phone and is erased as soon as it becomes text.") },
        confirmButton = { Button({ askConsent = false; model.consented = true; withPermission() }) { Text("Patient agreed") } },
        dismissButton = { TextButton({ askConsent = false }) { Text("Not now") } },
    )
}

@Composable fun MicStatus(model: AppModel, listening: String = "Listening", thinking: String = "Turning speech into text on this phone") = Panel {
    Text(if (model.mic == Mic.RECORDING) listening else thinking, style = type.titleMedium)
    if (model.mic == Mic.RECORDING) LinearProgressIndicator({ model.level }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable private fun ColumnScope.ReviewStep(model: AppModel, rx: Prescription) {
    val issues = rx.issues()
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(if (model.usedModel) "Drafted on this phone by rules and AI. Check every line." else "Drafted on this phone from your words. Check every line.", style = type.bodyMedium, color = muted)
        }
        if (model.unsupported.isNotEmpty()) item {
            Panel { StatusLine("The AI also suggested ${model.unsupported.joinToString()}, but you didn't say it, so it was left out", false) }
        }
        item { OutlinedTextField(rx.diagnosis, { model.draft = rx.copy(diagnosis = it) }, Modifier.fillMaxWidth(), label = { Text("Diagnosis") }, singleLine = true) }
        items(rx.medicines, key = { it.id }) { m ->
            MedicineEditor(m, issues.filter { it.medicineId == m.id }, m.id in model.filledByAi, model::editMedicine) { model.removeMedicine(m.id) }
        }
        item { QuietButton("Add medicine", model::addMedicine, Modifier.fillMaxWidth(), Icons.Default.Add) }
        item { AdvicePicker("Do", AdviceKind.DO, rx.dos) { model.draft = rx.copy(dos = it) } }
        item { AdvicePicker("Avoid", AdviceKind.DONT, rx.donts) { model.draft = rx.copy(donts = it) } }
        item { AdvicePicker("Go to hospital if", AdviceKind.RED_FLAG, rx.redFlags) { model.draft = rx.copy(redFlags = it) } }
        item { NumberField("See again after (days)", rx.followUpDays, Modifier.fillMaxWidth()) { model.draft = rx.copy(followUpDays = it) } }
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val left = issues.count { it.kind.blocking }
        if (left > 0) Text("$left thing${if (left == 1) "" else "s"} to fix before you can approve", color = Bad, style = type.bodyMedium)
        MainButton("Approve and share", model::approve, Modifier.fillMaxWidth(), Icons.Default.Check, enabled = rx.canApprove)
    }
}

@Composable private fun NumberField(label: String, value: Int?, modifier: Modifier = Modifier, onChange: (Int?) -> Unit) =
    OutlinedTextField(value?.toString() ?: "", { s -> if (s.length <= 3 && s.all(Char::isDigit)) onChange(s.toIntOrNull()?.takeIf { it > 0 }) }, modifier,
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun MedicineEditor(m: Medicine, issues: List<Issue>, ai: Boolean, onChange: (Medicine) -> Unit, onRemove: () -> Unit) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(m.name, { onChange(m.copy(name = it)) }, Modifier.weight(1.5f), label = { Text("Medicine") }, singleLine = true, isError = m.name.isBlank())
        OutlinedTextField(m.strength, { onChange(m.copy(strength = it)) }, Modifier.weight(1f), label = { Text("Strength") }, singleLine = true)
        IconButton(onRemove) { Icon(Icons.Default.Delete, "Remove ${m.name.ifBlank { "medicine" }}", tint = muted) }
    }
    if (m.name.isBlank() && m.heard.isNotBlank()) {
        Text("Heard \u201c${m.heard}\u201d. Did you say one of these?", color = Yellow, style = type.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            remember(m.heard, m.strength) { Drugs.suggest(m.heard, m.strength) }.forEach { d ->
                AssistChip({ onChange(m.copy(name = d.name, strength = Drugs.strengthFor(d, m.heard, m.strength), form = d.form)) }, { Text(d.name) })
            }
        }
        Text("If not, type the name above.", color = muted, style = type.bodyMedium)
    }
    if (ai) Text("The AI filled in part of this. Please check it", color = Yellow, style = type.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Slot.entries.forEach { s ->
            FilterChip(s in m.doses, { onChange(m.copy(doses = if (s in m.doses) m.doses - s else m.doses + (s to (m.doses.values.firstOrNull() ?: "")))) },
                { Text(Plan.slot(s, Lang.EN)) }, leadingIcon = { Icon(s.icon, null, Modifier.size(18.dp), tint = if (s in m.doses) MaterialTheme.colorScheme.onPrimary else s.tint) })
        }
        FilterChip(m.asNeeded, { onChange(m.copy(asNeeded = !m.asNeeded)) }, { Text("When needed") })
    }
    Slot.entries.filter { it in m.doses }.forEach { s ->
        OutlinedTextField(m.doses.getValue(s), { v -> onChange(m.copy(doses = m.doses + (s to v.take(10)))) }, Modifier.fillMaxWidth(),
            label = { Text("${Plan.slot(s, Lang.EN)} amount") }, suffix = { if ("ml" !in m.doses.getValue(s)) Text(Plan.form(m.form, Lang.EN)) }, singleLine = true, isError = m.doses.getValue(s).isBlank())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(m.food == Food.BEFORE, { onChange(m.copy(food = if (m.food == Food.BEFORE) null else Food.BEFORE)) }, { Text("Before food") })
        FilterChip(m.food == Food.AFTER, { onChange(m.copy(food = if (m.food == Food.AFTER) null else Food.AFTER)) }, { Text("After food") })
        NumberField("Days", m.days, Modifier.weight(1f)) { onChange(m.copy(days = it)) }
    }
    issues.forEach { i ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (i.kind.blocking) Icons.Default.ErrorOutline else Icons.Default.Info, null, Modifier.size(20.dp), tint = if (i.kind.blocking) Bad else Yellow)
            Text(i.message, Modifier.padding(start = 8.dp), style = type.bodyMedium, color = if (i.kind.blocking) Bad else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun AdvicePicker(title: String, kind: AdviceKind, chosen: List<Advice>, onChange: (List<Advice>) -> Unit) = Panel {
    var all by remember { mutableStateOf(false) }
    Text(title, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chosen.forEach { a ->
            InputChip(true, { onChange(chosen - a) }, { Text(a.text(Lang.EN)) }, trailingIcon = { Icon(Icons.Default.Close, "Remove", Modifier.size(18.dp)) })
        }
        if (all) AdviceCatalog.of(kind).filter { e -> chosen.none { it.code == e.code } }.forEach { e -> AssistChip({ onChange(chosen + Advice(e.code)) }, { Text(e.en) }) }
        else AssistChip({ all = true }, { Text("Add") }, leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) })
    }
    chosen.filter { it.code == null }.ifEmpty { null }?.let { Text("Your own words can't be translated, so the patient sees them as you said them.", style = type.bodyMedium, color = muted) }
}

@Composable fun ShareScreen(model: AppModel, case: DoctorCase) {
    val shared = case.case.isNotEmpty()
    LaunchedEffect(case.id, shared) { while (shared) { model.refreshCase(case.id); delay(5000) } }
    var showLog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(case.rx.patient.ifBlank { "Prescription" }, "Approved " + ago(case.rx.approvedAt), onBack = model::back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(case.rx.medicines, key = { it.id }) { m -> MedicineStatus(m, case.events) }
            if (!shared) item {
                Panel {
                    Text("Not shared yet", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Sharing needs a connection to the CareLoop server. The prescription is encrypted on this phone first.", color = muted)
                    MainButton("Share now", { model.share(case.id) }, Modifier.fillMaxWidth(), busy = model.busy)
                }
            } else {
                item { Section("Send to") }
                items(case.links, key = { it.id }) { LinkPanel(model, case, it) }
                item { TextButton({ showLog = !showLog }) { Text(if (showLog) "Hide access log" else "Show access log") } }
                if (showLog) items(case.log) { e ->
                    Text("${e.role.replaceFirstChar(Char::uppercase)}: ${e.action}, ${ago((e.at * 1000).toLong())}", style = type.bodyMedium, color = muted)
                }
            }
        }
        QuietButton("Open the patient's plan on this phone", { model.openHere(case) }, Modifier.fillMaxWidth().padding(16.dp), Icons.Default.PhoneAndroid)
    }
}

@Composable private fun MedicineStatus(m: Medicine, events: List<Event>) = Panel {
    Text("${m.name} ${m.strength}".trim(), style = type.titleLarge, fontWeight = FontWeight.Bold)
    Text(listOfNotNull(Plan.doseLine(m, Lang.EN), m.food?.let { Plan.food(it, Lang.EN).lowercase() }, m.days?.let { Plan.days(it, Lang.EN).lowercase() }).joinToString(", "), color = muted)
    when (val s = events.lastOrNull { it.role == "pharmacy" && it.item == m.id }?.takeIf { it.status != "pending" }) {
        null -> {}
        else -> when (s.status) {
            "dispensed" -> StatusLine("Dispensed", true)
            "out_of_stock" -> StatusLine("Out of stock", false)
            "substitute" -> StatusLine("Pharmacy suggests ${s.note}. Call them, or write a new prescription if you agree", false)
        }
    }
    val given = events.count { it.role == "nurse" && it.item == m.id }
    if (given > 0) StatusLine("$given dose${if (given == 1) "" else "s"} given by the nurse", true)
    val taken = events.count { it.role == "patient" && it.item == m.id && it.status == "taken" }
    if (taken > 0) StatusLine("$taken dose${if (taken == 1) "" else "s"} taken at home", true)
    val missed = events.count { it.role == "patient" && it.item == m.id && it.status == "missed" }
    if (missed > 0) StatusLine("$missed dose${if (missed == 1) "" else "s"} missed at home", false)
}

@Composable private fun LinkPanel(model: AppModel, case: DoctorCase, link: ShareLink) {
    val context = LocalContext.current
    val url = LinkAddress(case.server, link.id, case.key).toString()
    val opened = case.log.firstOrNull { it.role == link.role && it.action in setOf("opened", "new code issued") }?.action == "opened"
    var qr by remember { mutableStateOf(false) }
    val inApp = link.role == "patient" || link.role == "caregiver"
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(link.role.replaceFirstChar(Char::uppercase), Modifier.weight(1f), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            if (opened) StatusLine("Opened", true) else Text(link.code.chunked(3).joinToString(" "), style = type.headlineSmall, fontFamily = FontFamily.Monospace, color = Yellow)
        }
        Text(if (opened) "The code was used. Issue a new one to open it on another device." else "Tell them this code yourself. Don't send it with the link.", style = type.bodyMedium, color = muted)
        if (qr) Image(remember(url) { qrCode(url) }, "QR code for the ${link.role}", Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(16.dp).aspectRatio(1f), filterQuality = FilterQuality.None)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(if (qr) "Hide QR" else "QR code", { qr = !qr }, Modifier.weight(1f))
            if (opened) QuietButton("New code", { model.newCode(case, link) }, Modifier.weight(1f), enabled = !model.busy)
            else QuietButton("Send link", {
                val text = "Prescription from ${case.rx.doctor.ifBlank { "your doctor" }}. " + (if (inApp) "Open it in the CareLoop app or a browser: " else "Open it in a browser: ") + url
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            }, Modifier.weight(1f))
        }
    }
}

fun ago(at: Long): CharSequence = if (System.currentTimeMillis() - at < 60_000) "just now" else DateUtils.getRelativeTimeSpanString(at)

private fun qrCode(text: String) = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0).let { m ->
    Bitmap.createBitmap(IntArray(m.width * m.height) { i -> if (m[i % m.width, i / m.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
