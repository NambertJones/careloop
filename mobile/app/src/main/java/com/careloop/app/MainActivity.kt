package com.careloop.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.careloop.app.ui.*

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT), SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFrom(intent)
        Reminders.scheduleAll(this)
        setContent { CareTheme { Root(model) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); openFrom(intent) }

    private fun openFrom(i: Intent) { i.getStringExtra("plan")?.takeIf { model.store.plan(it) != null }?.let { model.go(Screen.PlanScreen(it)) } }
}

@Composable private fun Root(model: AppModel) {
    val data by model.store.data.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.message) { model.message?.let { model.message = null; snack.showSnackbar(it, duration = SnackbarDuration.Long) } }
    BackHandler(model.stack.size > 1) { model.back() }

    // Reminders are useless without this permission, so ask when a plan is first opened, not at launch.
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val screen = model.screen
    LaunchedEffect(screen) { if (screen is Screen.PlanScreen && Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Scaffold(containerColor = if (screen == Screen.Welcome || screen == Screen.Login) Peach else Page, snackbarHost = { SnackbarHost(snack) }, bottomBar = { NavBar(model, screen) }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
            when (screen) {
                Screen.Home -> HomeScreen(model, data)
                Screen.Consult -> ConsultScreen(model, data)
                is Screen.Share -> data.cases.firstOrNull { it.id == screen.case }?.let { ShareScreen(model, it) }
                Screen.OpenLink -> OpenLinkScreen(model)
                is Screen.PlanScreen -> data.plans.firstOrNull { it.id == screen.plan }?.let { key(it.id) { PatientScreen(model, it) } }
                Screen.Speed -> PerfScreen(model)
                Screen.Settings -> SettingsScreen(model, data)
                Screen.Welcome -> WelcomeScreen(model)
                Screen.Login -> LoginScreen(model)
                Screen.Groups -> GroupsScreen(model)
                is Screen.Group -> GroupScreen(model, screen.id)
            }
        }
    }
}

/** Shown on the main pages only. The middle button is the role's own action: write for doctors, scan for everyone else. */
@Composable private fun NavBar(model: AppModel, screen: Screen) {
    val main = screen == Screen.Home || screen == Screen.Groups || screen == Screen.Settings || screen == Screen.OpenLink
    if (!main || !model.acct.signedIn) return
    val doctor = model.acct.session.user.role == "doctor"
    val items = listOf(
        Triple(Icons.Default.Home, "Home", screen == Screen.Home),
        Triple(Icons.Default.Groups, "Groups", screen == Screen.Groups),
        if (doctor) Triple(Icons.Default.Mic, "Consult", false) else Triple(Icons.Default.QrCodeScanner, "Scan plan", screen == Screen.OpenLink),
        Triple(Icons.Default.Settings, "Settings", screen == Screen.Settings),
    )
    BottomNav(items) { i ->
        when (i) {
            0 -> model.go(Screen.Home)
            1 -> model.openGroups()
            2 -> if (doctor) { model.acct.targetGroup = null; model.newConsultation() } else model.go(Screen.OpenLink)
            else -> model.go(Screen.Settings)
        }
    }
}
