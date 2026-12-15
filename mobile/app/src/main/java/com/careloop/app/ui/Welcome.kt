package com.careloop.app.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.careloop.app.*

// The welcome and sign-up pages follow the "Book Club" reference: a peach page, a big serif title, a deep green pill button,
// and a white rounded card under the illustration. The rest of the app keeps its dark theme.
val Peach = Color(0xFFEEC3B3)
val Forest = Color(0xFF17432E)
private val Field = Color(0xFFF1F1EE)
private val Cream = Color(0xFFFBF3EA)
private val ROLES = listOf("doctor" to "Doctor", "patient" to "Patient", "pharmacy" to "Pharmacy", "nurse" to "Nurse", "caregiver" to "Caregiver")

/** Dark status-bar icons while a light page is showing. */
@Composable internal fun LightStatusBars() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = true
        onDispose { }
    }
}

@Composable private fun IqooBadge(modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Image(painterResource(com.careloop.app.R.drawable.iqoo_logo), "iQOO", Modifier.height(16.dp))
    Text("  Builders Cup", color = Forest, fontSize = 12.sp)
}

@Composable private fun PillButton(text: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false) = Button(
    onClick, Modifier.fillMaxWidth().height(56.dp), enabled = enabled && !busy, shape = CircleShape,
    colors = ButtonDefaults.buttonColors(containerColor = Forest, contentColor = Cream, disabledContainerColor = Forest.copy(alpha = .35f), disabledContentColor = Cream),
) {
    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Cream) else Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

@Composable private fun SmallDemoButton(onClick: () -> Unit) =
    TextButton(onClick) { Text("Try the demo", color = Forest, fontSize = 13.sp) }

/** The landing page. */
@Composable fun WelcomeScreen(model: AppModel) {
    var demo by remember { mutableStateOf(false) }
    LightStatusBars()
    Column(Modifier.fillMaxSize().background(Peach).padding(horizontal = 28.dp, vertical = 12.dp)) {
        IqooBadge(Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(28.dp))
        Text("Welcome to", color = Forest, fontSize = 26.sp, fontWeight = FontWeight.Light)
        Text("CareLoop", color = Forest, fontSize = 46.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, lineHeight = 48.sp)
        Image(painterResource(com.careloop.app.R.drawable.landing_art), null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
        Text("The doctor speaks, approves and shares. The patient understands, follows and can repeat it back.", Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            color = Forest, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
        Spacer(Modifier.height(24.dp))
        PillButton("Get Started", { model.go(Screen.Login) })
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SmallDemoButton { demo = true } }
    }
    if (demo) DemoDialog(model) { demo = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DemoDialog(model: AppModel, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Cream, titleContentColor = Forest, textContentColor = Forest,
    confirmButton = { TextButton(onDismiss) { Text("Close", color = Forest) } },
    title = { Text("Try the demo", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("One tap, no typing. Made-up people and a sample prescription. Pick who you want to be.", fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ROLES.forEach { (r, label) ->
                    OutlinedButton({ onDismiss(); model.signIn { demo(r) } }, enabled = !model.busy, colors = ButtonDefaults.outlinedButtonColors(contentColor = Forest)) { Text(label) }
                }
            }
        }
    },
)

@Composable private fun Labeled(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType = KeyboardType.Text, hint: String = "") {
    Text(label, color = Forest, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    TextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape, placeholder = { if (hint.isNotEmpty()) Text(hint, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Forest.copy(alpha = .45f)) },
        textStyle = TextStyle(textAlign = TextAlign.Center, fontSize = 16.sp), keyboardOptions = KeyboardOptions(keyboardType = type),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Field, unfocusedContainerColor = Field, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = Forest, unfocusedTextColor = Forest, cursorColor = Forest))
}

/** Sign up and sign in: the doctor illustration, with a white card rising over its lower edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun LoginScreen(model: AppModel) {
    var signUp by remember { mutableStateOf(true) }
    var demo by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var reg by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("patient") }
    LightStatusBars()
    val minCard = LocalConfiguration.current.screenHeightDp.dp - 210.dp
    Box(Modifier.fillMaxSize().background(Peach)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth()) {
                Image(painterResource(com.careloop.app.R.drawable.signup_art), null, Modifier.fillMaxWidth().height(290.dp), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                Column(Modifier.fillMaxWidth().padding(top = 250.dp).defaultMinSize(minHeight = minCard).background(Color.White, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (signUp) "Sign up" else "Sign in", color = Forest, fontSize = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    if (signUp) {
                        Text("I am a", color = Forest, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ROLES.forEach { (r, label) ->
                                FilterChip(role == r, { role = r }, { Text(label) }, colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Field, labelColor = Forest, selectedContainerColor = Forest, selectedLabelColor = Cream), border = null)
                            }
                        }
                        Labeled("Your name", name, { name = it })
                        if (role == "doctor") Labeled("Registration number", reg, { reg = it })
                    }
                    Labeled("Mobile number", phone, { phone = it }, KeyboardType.Phone, "98765 43210")
                    Labeled("6-digit code", code, { code = it.take(6) }, KeyboardType.NumberPassword, "123456")
                    Text("Prototype: no SMS is sent. Use code 123456.", color = Forest.copy(alpha = .6f), fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    PillButton("Next", { model.signIn { login(phone, code, role, if (signUp) name else "", reg) } },
                        enabled = phone.length >= 8 && code.length == 6 && (!signUp || name.isNotBlank()), busy = model.busy)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (signUp) "Already have an account?" else "New here?", color = Forest, fontSize = 13.sp)
                        TextButton({ signUp = !signUp }) { Text(if (signUp) "Sign in." else "Sign up.", color = Forest, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SmallDemoButton { demo = true } }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(model::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Forest) }
            Spacer(Modifier.weight(1f))
            IqooBadge(Modifier.padding(end = 12.dp))
        }
    }
    if (demo) DemoDialog(model) { demo = false }
}
