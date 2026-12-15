package com.careloop.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.careloop.app.*
import com.careloop.core.Lang

internal fun count(n: Int) = "$n medicine${if (n == 1) "" else "s"}"

@Composable fun Section(text: String) = Text(text, Modifier.padding(top = 12.dp), style = type.titleMedium, color = muted)

@Composable fun SettingsScreen(model: AppModel, data: AppData) {
    val context = LocalContext.current
    var doctor by remember { mutableStateOf(data.doctor) }
    var server by remember { mutableStateOf(data.server) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = model::back)
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Panel {
                    OutlinedTextField(doctor, { doctor = it; model.store.update { d -> d.copy(doctor = it) } }, Modifier.fillMaxWidth(), label = { Text("Doctor's name on prescriptions") }, singleLine = true)
                    Text("Usual patient language", style = type.bodyMedium, color = muted)
                    Choice(Lang.entries.map { it to it.label }, data.lang) { l -> model.store.update { it.copy(lang = l) } }
                }
            }
            item { Section("On this phone") }
            item { Text("These run without internet once downloaded. Audio and notes are processed on this phone.", style = type.bodyMedium, color = muted) }
            items(ModelPack.entries.toList()) { pack ->
                val progress = model.downloads[pack]
                val ready = progress == null && remember(progress) { pack.ready(context) }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pack.title, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(pack.detail, style = type.bodyMedium, color = muted)
                        }
                        if (ready) Icon(Icons.Default.CheckCircle, "Ready", tint = Good)
                        else TextButton({ model.download(pack) }) { Text(if (progress != null) "Pause" else "Download") }
                    }
                    if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                }
            }
            item { QuietButton("Speed on this phone", { model.go(Screen.Speed) }, Modifier.fillMaxWidth(), Icons.Default.Speed) }
            item { Section("Sharing") }
            item {
                Panel {
                    OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), label = { Text("Link server address") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    val changed = server.trim().trimEnd('/') != data.server
                    if (changed) QuietButton("Save address", {
                        val s = server.trim().trimEnd('/')
                        if (s.startsWith("https://") || s.startsWith("http://10.0.2.2") || s.startsWith("http://localhost")) { model.store.update { it.copy(server = s) }; model.message = "Address saved" }
                        else model.message = "The address must start with https://"
                    })
                    Text("Prescriptions are encrypted on this phone before they are sent. The server cannot read them.", style = type.bodyMedium, color = muted)
                }
            }
            item { Text("Prototype for the iQOO Builders Cup. Not a certified medical device. Use fictional patients only.", Modifier.padding(top = 12.dp), style = type.bodyMedium, color = muted) }
        }
    }
}
