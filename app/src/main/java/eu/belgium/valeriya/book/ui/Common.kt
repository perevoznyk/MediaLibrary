package eu.belgium.valeriya.book.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.belgium.valeriya.book.LibraryCover
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.MediaType
import eu.belgium.valeriya.book.data.hasOwnPhoto
import eu.belgium.valeriya.book.data.secureUrl

val MediaType.icon: ImageVector
    get() = when (this) {
        MediaType.BOOK -> Icons.Outlined.Book
        MediaType.GAME -> Icons.Outlined.SportsEsports
        MediaType.CD -> Icons.Outlined.Album
    }

/**
 * The cover image on top of a drawn placeholder, which stays visible while loading, offline or without a URL.
 * A [preview] is not kept on the phone: it may never become part of the library.
 */
@Composable
fun Cover(item: Item, modifier: Modifier = Modifier, showTitle: Boolean = true, preview: Boolean = false) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Column(
            Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(item.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (showTitle) {
                Spacer(Modifier.height(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.coverUrl.isNotBlank()) {
            AsyncImage(
                model = if (preview && !item.hasOwnPhoto) secureUrl(item.coverUrl) else LibraryCover(item.coverUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun ColorDot(color: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).background(Color(color), CircleShape))
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
