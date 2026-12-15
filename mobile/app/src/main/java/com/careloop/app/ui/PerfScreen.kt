package com.careloop.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.careloop.app.AppModel
import com.careloop.app.Perf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Real timings from this phone, for tuning and for showing the AI runs here and not on a server. */
@Composable fun PerfScreen(model: AppModel) {
    val context = LocalContext.current.applicationContext
    val phone by produceState<Perf.Phone?>(null) { while (true) { value = withContext(Dispatchers.Default) { Perf.phone(context) }; delay(3000) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Speed on this phone", onBack = model::back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Panel {
                    Figure("Phone", phone?.name ?: "")
                    Figure("Chip", phone?.chip ?: "")
                    Figure("App memory now", phone?.let { "${it.memoryMb} MB" } ?: "")
                    Figure("Heat", phone?.let { p -> p.heat + (p.batteryC?.let { ", battery %.0f °C".format(it) } ?: "") } ?: "")
                }
            }
            items(Perf.Stage.entries.toList()) { stage ->
                val runs = Perf.of(stage)
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stage.title, Modifier.weight(1f), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (runs.isEmpty()) Text("Not run yet", color = muted)
                        else Text(Perf.time(Perf.percentile(runs.map { it.ms }, .5)), style = type.titleLarge, fontWeight = FontWeight.Bold, color = Yellow)
                    }
                    if (runs.size > 1) Text("Middle of ${runs.size} runs. Slowest ${Perf.time(runs.maxOf { it.ms })}", style = type.bodyMedium, color = muted)
                    runs.firstOrNull()?.detail?.takeIf { it.isNotEmpty() }?.let { Text("Last run: $it", style = type.bodyMedium, color = muted) }
                }
            }
            items(model.heard.entries.toList()) { (lang, words) ->
                Panel {
                    Text("${lang.label} speech test", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Said: ${words.first}", style = type.bodyMedium, color = muted)
                    Text("Heard: ${words.second}")
                }
            }
            item { Text("The test drafts a made-up prescription three times. Then this phone's own voice reads a line to each speech model. Speech and strip reading are also timed as you use them.", style = type.bodyMedium, color = muted) }
        }
        MainButton("Run the speed test", model::testSpeed, Modifier.fillMaxWidth().padding(16.dp), busy = model.busy)
    }
}

@Composable private fun Figure(label: String, value: String) = Row {
    Text(label, Modifier.weight(1f), color = muted)
    Text(value)
}
