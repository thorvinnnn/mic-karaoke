@file:OptIn(ExperimentalMaterial3Api::class)

package com.karaoke.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 22.dp, bottom = 8.dp),
)

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Card(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
) { Column(Modifier.padding(16.dp), content = content) }

@Composable
fun StatusLine(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
    Spacer(Modifier.width(8.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Meter(level: Float, modifier: Modifier = Modifier) = LinearProgressIndicator(
    progress = { sqrt(level.coerceIn(0f, 1f)) },
    modifier = modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
    color = if (level > 0.8f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
    trackColor = MaterialTheme.colorScheme.background,
)

@Composable
fun BigButton(text: String, active: Boolean, onClick: () -> Unit) = Button(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().height(60.dp),
    shape = RoundedCornerShape(30.dp),
    colors = ButtonDefaults.buttonColors(
        containerColor = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        contentColor = if (active) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
    ),
) { Text(text, style = MaterialTheme.typography.titleMedium) }

private fun fmt(p: Param): String {
    val v = p.value
    val s = if (abs(p.max) >= 100f) "%.0f".format(v) else if (p.unit.isEmpty()) "%.2f".format(v) else "%.1f".format(v)
    return s + p.unit
}

@Composable
fun ParamRow(p: Param) {
    val opts = p.options
    if (opts != null) {
        Text(p.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            opts.forEachIndexed { i, o ->
                FilterChip(selected = p.value.toInt() == i, onClick = { p.set(i.toFloat()) }, label = { Text(o) })
            }
        }
    } else {
        Text("${p.label}: ${fmt(p)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        Slider(value = p.value, onValueChange = { p.set(it) }, valueRange = p.min..p.max)
    }
}

@Composable
fun FxCard(u: FxUnit) = AppCard(Modifier.padding(bottom = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(u.title, style = MaterialTheme.typography.titleMedium)
            Text(u.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = u.enabled, onCheckedChange = { u.setEnabled(it) })
    }
    AnimatedVisibility(visible = u.enabled) {
        Column { u.params.forEach { ParamRow(it) } }
    }
}
