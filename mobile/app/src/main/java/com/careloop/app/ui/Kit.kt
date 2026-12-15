package com.careloop.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.careloop.core.Slot

// The iQOO look: warm white page, black pills, white rounded cards, iQOO blue and orange for the things that matter.
val Yellow = Color(0xFFFF6A2B) // the accent; the name is kept from the old dark theme
val Good = Color(0xFF1E9E57)
val Bad = Color(0xFFD93025)
private val BadSurface = Color(0xFFFDE8E6)
private val BadText = Color(0xFF7A1410)

private val colors = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    secondaryContainer = Ink, onSecondaryContainer = Color.White,
    background = Page, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFEFEADC), onSurfaceVariant = Color(0xFF6B675E),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEFEADC), surfaceContainerHighest = Color(0xFFEFEADC), surfaceContainerLow = Page,
    outline = Color(0xFFB9B2A1), outlineVariant = Color(0xFFE3DDCF), error = Bad, onError = Color.White,
)

@Composable fun CareTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, shapes = Shapes(extraSmall = RoundedCornerShape(16.dp)), content = content)

val muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val type @Composable get() = MaterialTheme.typography

/** Round back button, centred title with a quiet second line, one optional round action. */
@Composable fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, onMenu: (() -> Unit)? = null, action: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val round = Modifier.size(44.dp).clip(CircleShape).background(Color.White).border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape)
        val lead = onBack ?: onMenu
        if (lead != null) Box(round.clickable(onClick = lead), contentAlignment = Alignment.Center) { Icon(if (onBack != null) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Menu, if (onBack != null) "Back" else "Menu", Modifier.size(22.dp)) }
        else Spacer(Modifier.width(44.dp))
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = type.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = type.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { action() }
    }

data class Step(val label: String, val unlocked: Boolean, val icon: ImageVector? = null)

/** iQForge's pill steps. A locked step shows a lock until the one before it is done. */
@Composable fun Pills(steps: List<Step>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(selected) { scroll.animateScrollTo(if (steps.size > 1) scroll.maxValue * selected / (steps.size - 1) else 0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { i, s ->
            val on = i == selected
            Surface(
                onClick = { onSelect(i) }, enabled = s.unlocked, shape = CircleShape,
                color = if (on) MaterialTheme.colorScheme.primary else Color.White,
                contentColor = if (on) Color.White else if (s.unlocked) MaterialTheme.colorScheme.onBackground else muted.copy(alpha = .6f),
                border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = if (s.unlocked) s.icon else Icons.Default.Lock
                    if (icon != null) { Icon(icon, if (s.unlocked) null else "Locked", Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
                    Text(s.label, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val body: @Composable () -> Unit = { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) }
    val edge = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) Surface(onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = edge, content = body)
    else Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = edge, content = body)
}

@Composable fun DangerPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = BadSurface, contentColor = BadText) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }

@Composable fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false) =
    Button(onClick, modifier.heightIn(min = 56.dp), enabled = enabled && !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = muted) else if (icon != null) Icon(icon, null, Modifier.size(22.dp))
        if (busy || icon != null) Spacer(Modifier.width(10.dp))
        Text(text, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
    }

@Composable fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    OutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = type.titleMedium)
    }

@Composable fun Tag(text: String, color: Color = MaterialTheme.colorScheme.onSurface) =
    Text(text, Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp), color = color, style = type.bodyLarge)

@Composable fun StatusLine(text: String, good: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(if (good) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null, tint = if (good) Good else Bad, modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(8.dp))
    Text(text, style = type.bodyLarge, color = if (good) Good else Bad)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun <T> Choice(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, onSelect: (T) -> Unit) =
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(value == selected, { onSelect(value) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) { Text(label, maxLines = 1) }
        }
    }

val Slot.icon get() = when (this) {
    Slot.MORNING -> Icons.Default.WbTwilight
    Slot.NOON -> Icons.Default.WbSunny
    Slot.EVENING -> Icons.Default.WbCloudy
    Slot.NIGHT -> Icons.Default.Bedtime
}
val Slot.tint get() = when (this) {
    Slot.MORNING -> Color(0xFFFFB267)
    Slot.NOON -> Yellow
    Slot.EVENING -> Color(0xFFE79AC0)
    Slot.NIGHT -> Color(0xFF9DB2FF)
}

/** The black pill at the bottom: Home, Groups, the role's main action, Settings. */
@Composable fun BottomNav(items: List<Triple<ImageVector, String, Boolean>>, onPick: (Int) -> Unit) =
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(Ink).padding(6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, (icon, label, on) ->
                Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent).clickable { onPick(i) }, contentAlignment = Alignment.Center) {
                    Icon(icon, label, Modifier.size(24.dp), tint = if (on) Ink else Color.White.copy(alpha = .8f))
                }
            }
        }
    }
