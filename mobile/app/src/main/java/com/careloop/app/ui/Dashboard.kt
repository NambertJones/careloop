package com.careloop.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.careloop.app.*

// The home page for a signed-in person. Layout follows the reference (greeting, round quick actions, one big card,
// a row of cards); colours are iQOO's: black, white, signature blue and orange.
val Ink = Color(0xFF111111)
val IqooBlue = Color(0xFF2456F5)
val IqooOrange = Color(0xFFFF6A2B)
val Page = Color(0xFFF7F4EC)
private val Line = Color(0xFFE3DDCF)

private class Quick(val label: String, val icon: ImageVector, val go: () -> Unit)
private class Hero(val title: String, val detail: String, val tag: String, val art: Int)

private fun roleLabel(role: String) = role.replaceFirstChar { it.uppercase() }
private fun greetingName(name: String): String {
    val n = name.removeSuffix("(demo)").trim().ifBlank { "there" }
    return if (n.length > 14) n.substringBefore(' ') else n
}

@Composable fun HomeScreen(model: AppModel, data: AppData) {
    val a = model.acct
    val user = a.session.user
    val groups = a.groups
    LightStatusBars()
    LaunchedEffect(a.signedIn) { if (a.signedIn) runCatching { a.loadGroups() } }
    var menu by remember { mutableStateOf(false) }

    fun openMine() = if (groups.size == 1) model.go(Screen.Group(groups[0].id)) else model.openGroups()
    val scan = Quick("Scan plan", Icons.Default.QrCodeScanner) { model.go(Screen.OpenLink) }
    val settings = Quick("Settings", Icons.Default.Settings) { model.go(Screen.Settings) }
    val all = Quick("Groups", Icons.Default.Groups) { model.openGroups() }
    val join = Quick("Join", Icons.Default.Link) { model.openGroups() }
    val quick = when (user.role) {
        "doctor" -> listOf(Quick("New group", Icons.Default.Add) { model.openGroups() }, Quick("Consult", Icons.Default.Mic) { a.targetGroup = null; model.newConsultation() }, all, scan, settings)
        "patient" -> listOf(Quick("Today", Icons.Default.Today) { openMine() }, all, join, scan, settings)
        "pharmacy" -> listOf(Quick("Dispense", Icons.Default.Medication) { openMine() }, all, join, scan, settings)
        "nurse" -> listOf(Quick("Doses", Icons.Default.Schedule) { openMine() }, all, join, scan, settings)
        else -> listOf(Quick("Plan", Icons.Default.FamilyRestroom) { openMine() }, all, join, scan, settings)
    }
    val n = groups.size
    val hero = when (user.role) {
        "doctor" -> Hero("Ready for the next consultation?", "Choose a care group, then speak or type.", if (n == 1) "1 care group" else "$n care groups", com.careloop.app.R.drawable.signup_art)
        "patient" -> Hero("Your care plan for today", "Next dose, what to do and when to call.", groups.firstOrNull()?.name ?: "No group yet", com.careloop.app.R.drawable.landing_art)
        "pharmacy" -> Hero("Prescriptions to dispense", "Open a group to see what is waiting.", if (n == 1) "1 care group" else "$n care groups", com.careloop.app.R.drawable.signup_art)
        "nurse" -> Hero("Doses to give today", "Open a patient's group and mark each dose given.", if (n == 1) "1 care group" else "$n care groups", com.careloop.app.R.drawable.signup_art)
        else -> Hero("How is your person doing?", "See today's plan and what to watch for.", groups.firstOrNull()?.name ?: "No group yet", com.careloop.app.R.drawable.landing_art)
    }

    LazyColumn(Modifier.fillMaxSize().background(Page), contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(com.careloop.app.R.drawable.iqoo_logo), "iQOO", Modifier.height(15.dp), colorFilter = ColorFilter.tint(Ink))
                Spacer(Modifier.weight(1f))
                Box {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Ink).clickable { menu = true }, contentAlignment = Alignment.Center) {
                        Text(greetingName(user.name).take(1).uppercase(), color = Page, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    DropdownMenu(menu, { menu = false }, containerColor = Color.White) {
                        Text("${user.name.removeSuffix("(demo)").trim()}, ${roleLabel(user.role)}", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Ink, fontSize = 13.sp)
                        DropdownMenuItem({ Text("Settings", color = Ink) }, { menu = false; model.go(Screen.Settings) })
                        DropdownMenuItem({ Text("Sign out", color = Ink) }, { menu = false; model.signOut() })
                    }
                }
            }
        }
        item {
            Column {
                Text("Welcome back", color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 36.sp)
                Text(greetingName(user.name) + "!", color = Ink, fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 36.sp)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                quick.forEachIndexed { i, q ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { q.go() }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val first = i == 0
                        Box(Modifier.size(56.dp).clip(CircleShape).background(if (first) IqooOrange else Color.White).border(BorderStroke(1.dp, if (first) IqooOrange else Line), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(q.icon, null, Modifier.size(24.dp), tint = if (first) Color.White else Ink)
                        }
                        Text(q.label, Modifier.padding(top = 6.dp), color = Ink, fontSize = 12.sp, maxLines = 1, fontWeight = if (first) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(IqooBlue).clickable { if (user.role == "doctor") model.openGroups() else openMine() }.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(hero.art), null, Modifier.size(104.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(hero.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp)
                        Text(hero.detail, Modifier.padding(top = 6.dp), color = Color.White.copy(alpha = .85f), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(hero.tag, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, "Open", tint = IqooBlue)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Your care groups", Modifier.weight(1f), color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("View all", Modifier.clickable { model.openGroups() }.padding(4.dp), color = Ink.copy(alpha = .65f), fontSize = 13.sp)
            }
        }
        item {
            if (groups.isEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(BorderStroke(1.dp, Line), RoundedCornerShape(24.dp)).background(Color.White).clickable { model.openGroups() }.padding(20.dp)) {
                    Text("No groups yet", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(if (user.role == "doctor") "Create a group for your patient, then invite the care team." else "Paste the invite link your doctor sent you.",
                        Modifier.padding(top = 4.dp), color = Ink.copy(alpha = .65f), fontSize = 13.sp)
                }
            } else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(groups, key = { it.id }) { g ->
                    val color = if (groups.indexOf(g) % 2 == 0) IqooOrange else Ink
                    Column(Modifier.width(172.dp).height(156.dp).clip(RoundedCornerShape(24.dp)).background(color).clickable { model.go(Screen.Group(g.id)) }.padding(16.dp)) {
                        Text(g.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 3)
                        Text(g.patientName, Modifier.padding(top = 4.dp), color = Color.White.copy(alpha = .85f), fontSize = 12.sp, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(roleLabel(g.myRole) + if (g.closed != 0) ", closed" else "", Modifier.weight(1f), color = Color.White, fontSize = 12.sp, maxLines = 1)
                            Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Open", Modifier.size(18.dp), tint = color)
                            }
                        }
                    }
                }
            }
        }
        if (data.plans.isNotEmpty()) {
            item { SectionTitle("Care plans on this phone") }
            items(data.plans, key = { "p" + it.id }) { p ->
                LightRow(p.rx.patient.ifBlank { "Care plan" }, (if (p.caregiver) "Caregiver view, " else "") + count(p.rx.medicines.size)) { model.go(Screen.PlanScreen(p.id)) }
            }
        }
        if (data.cases.isNotEmpty()) {
            item { SectionTitle("Approved prescriptions") }
            items(data.cases, key = { "c" + it.id }) { c ->
                LightRow(c.rx.patient.ifBlank { "Unnamed patient" }, count(c.rx.medicines.size) + ", " + ago(c.rx.approvedAt)) { model.go(Screen.Share(c.id)) }
            }
        }
    }
}

@Composable private fun SectionTitle(text: String) = Text(text, color = Ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)

@Composable private fun LightRow(title: String, detail: String, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(BorderStroke(1.dp, Line), RoundedCornerShape(20.dp)).background(Color.White).clickable(onClick = onClick).padding(16.dp)) {
        Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(detail, color = Ink.copy(alpha = .65f), fontSize = 13.sp)
    }
