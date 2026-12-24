package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.ItemWithTags
import eu.belgium.valeriya.book.data.Suggestion
import eu.belgium.valeriya.book.data.seriesText
import eu.belgium.valeriya.book.data.suggestNext

@Composable
fun SuggestSheet(items: List<ItemWithTags>, onOpen: (ItemWithTags) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) { SuggestionList(items, onOpen) }
}

@Composable
fun SuggestionList(items: List<ItemWithTags>, onOpen: (ItemWithTags) -> Unit) {
    val suggestions = remember(items) { suggestNext(items) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text("What to read next", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        suggestions.seriesWithoutNext.forEach {
            Text(
                "You are reading ${it.seriesText}. Your library has no next volume to read.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (suggestions.books.isEmpty()) {
            Text("Give a book the status To Read to see suggestions here.", Modifier.padding(16.dp))
        }
        suggestions.books.forEach { SuggestionRow(it) { onOpen(it.entry) } }
    }
}

@Composable
private fun SuggestionRow(suggestion: Suggestion, onOpen: () -> Unit) {
    val item = suggestion.entry.item
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(item, Modifier.width(60.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)), showTitle = false)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.creator.isNotBlank()) {
                Text(item.creator, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            suggestion.reasons.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
