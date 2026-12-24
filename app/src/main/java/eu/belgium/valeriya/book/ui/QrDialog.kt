package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.ItemQr
import eu.belgium.valeriya.book.data.hasOwnPhoto
import kotlin.math.floor

@Composable
fun QrDialog(item: Item, onClose: () -> Unit) {
    var includeNote by rememberSaveable { mutableStateOf(true) }
    val code = remember(item, includeNote) { ItemQr.encode(item, includeNote) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QrImage(code.text)
                Text("On the other phone, open this app and tap the scan button next to the search bar.")
                if (item.note.isNotBlank()) {
                    Row(Modifier.fillMaxWidth().clickable { includeNote = !includeNote }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Include the note", Modifier.weight(1f))
                        Switch(includeNote, { includeNote = it })
                    }
                }
                val limits = listOfNotNull(
                    "The note is too long for a QR code, so only the beginning is sent.".takeIf { code.noteShortened },
                    "Your own cover photo does not fit in a QR code and is not sent.".takeIf { item.hasOwnPhoto },
                )
                if (limits.isNotEmpty()) Text(limits.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClose) { Text("Close") } },
    )
}

/** Always black on white, also in the dark theme: many scanners cannot read inverted codes. */
@Composable
private fun QrImage(text: String) {
    val matrix = remember(text) { ItemQr.matrix(text) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "QR code" }) {
        drawRect(Color.White)
        // Whole pixels per square keep the edges sharp.
        val square = floor(size.width / matrix.width).coerceAtLeast(1f)
        val start = floor((size.width - square * matrix.width) / 2)
        for (y in 0 until matrix.height) {
            var x = 0
            while (x < matrix.width) {
                val from = x
                while (x < matrix.width && matrix[x, y]) x++
                if (x > from) drawRect(Color.Black, Offset(start + from * square, start + y * square), Size((x - from) * square, square))
                x++
            }
        }
    }
}
