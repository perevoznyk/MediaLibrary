package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.belgium.valeriya.book.data.computeStats
import java.time.LocalDate

@Composable
fun StatsScreen(vm: LibraryViewModel) {
    val items by vm.items.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val entries = items ?: return
    val year = LocalDate.now().year
    val stats = remember(entries, year) { computeStats(entries, year) }

    Column(
        Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Stats", style = MaterialTheme.typography.headlineMedium)
        GoalCard(year, stats.finishedBooks, goals.find { it.year == year }?.target) { vm.setGoal(year, it) }

        StatCard("In my collection", "${stats.ownedTotal} items, without wishlist and borrowed") {
            Bars(stats.ownedByType.map { Bar(it.first, it.second) })
        }
        StatCard("By status", "My own items and wishlist") {
            if (stats.byStatus.isEmpty()) Nothing("Add items to see them here.")
            else Bars(stats.byStatus.map { Bar(it.first, it.second) })
        }
        StatCard("Top tags") {
            if (stats.topTags.isEmpty()) Nothing("Tag your items to see your favourites here.")
            else Bars(stats.topTags.map { (tag, count) -> Bar(tag.name, count, tag.color) })
        }
        StatCard("Active loans") {
            Row {
                Figure(stats.lentOut, "Lent out")
                Figure(stats.borrowed, "Borrowed")
            }
        }
    }
}

@Composable
private fun GoalCard(year: Int, done: Int, target: Int?, onSet: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    StatCard("$year reading goal") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$done", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                when {
                    target != null -> " of $target books"
                    done == 1 -> " book finished"
                    else -> " books finished"
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton({ editing = true }) { Text(if (target == null) "Set goal" else "Edit goal") }
        }
        if (target != null) {
            LinearProgressIndicator(
                progress = { (done.toFloat() / target).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(10.dp),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Text(
                if (done >= target) "Goal reached!" else "${done * 100 / target}% · ${target - done} to go",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (editing) GoalDialog(year, target ?: 12, { onSet(it); editing = false }) { editing = false }
}

@Composable
private fun GoalDialog(year: Int, initial: Int, onSave: (Int) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("$initial") }
    val value = text.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Books to finish in $year") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton({ value?.let { text = "${it - 1}" } }, enabled = (value ?: 0) > 1) {
                    Icon(Icons.Default.Remove, contentDescription = "One less")
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(4) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FilledTonalIconButton({ text = "${(value ?: 0) + 1}" }) {
                    Icon(Icons.Default.Add, contentDescription = "One more")
                }
            }
        },
        confirmButton = { TextButton({ value?.let(onSave) }, enabled = value != null) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
private fun StatCard(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.padding(top = 12.dp), content = content)
        }
    }
}

@Composable
private fun Nothing(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Figure(value: Int, label: String) {
    Column(Modifier.width(120.dp).semantics(mergeDescendants = true) {}) {
        Text("$value", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class Bar(val label: String, val value: Int, val dot: Int? = null)

/** One hue for magnitude and a number on every row, so no legend or axis is needed. */
@Composable
private fun Bars(bars: List<Bar>) {
    val max = bars.maxOf { it.value }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bars.forEach { bar ->
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.width(112.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (bar.dot != null) ColorDot(bar.dot)
                    Text(
                        bar.label,
                        Modifier.padding(start = if (bar.dot != null) 8.dp else 0.dp, end = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.weight(1f).height(14.dp)) {
                    if (bar.value > 0) Box(
                        Modifier.fillMaxHeight().fillMaxWidth(bar.value.toFloat() / max)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                    )
                }
                Text(
                    "${bar.value}",
                    Modifier.width(44.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
