package eu.belgium.valeriya.book.ui

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.belgium.valeriya.book.data.Item
import eu.belgium.valeriya.book.data.MediaType

/** The ways to set a cover: Open Library (books), an existing photo, or a new one. */
@Composable
fun CoverActions(item: Item, vm: LibraryViewModel) {
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        vm.photoPicked(uri)
    }.orToast("No photo app available on this device")
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        vm.photoTaken(taken)
    }.orToast("No camera app available on this device")
    // Android refuses to open the camera app while this app's own camera permission, used for scanning, is not granted.
    val context = LocalContext.current
    val askForCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto(vm.cameraTarget()) else Toast.makeText(context, CAMERA_REFUSED, Toast.LENGTH_LONG).show()
    }

    var open by remember { mutableStateOf(false) }

    @Composable
    fun Option(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = { open = false; onClick() },
    )

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            OutlinedButton({ open = true }) {
                Icon(Icons.Outlined.Image, contentDescription = null, Modifier.size(18.dp))
                Text("Cover image", Modifier.padding(horizontal = 8.dp))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, Modifier.size(18.dp))
            }
            DropdownMenu(open, { open = false }) {
                if (item.type == MediaType.BOOK) Option("Open Library", Icons.Default.Search, onClick = vm::searchCovers)
                Option("Choose photo", Icons.Outlined.PhotoLibrary) {
                    vm.keepDraft()
                    pickPhoto(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Option("Take photo", Icons.Outlined.PhotoCamera) {
                    vm.keepDraft()
                    askForCamera.launch(Manifest.permission.CAMERA)
                }
                Option("Remove", Icons.Default.Close, enabled = item.coverUrl.isNotBlank()) { vm.updateItem { it.copy(coverUrl = "") } }
            }
        }
        if (vm.importingPhoto) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }

    if (vm.coverSearch != CoverSearch.Closed) CoverSearchDialog(item, vm)
}

@Composable
private fun CoverSearchDialog(item: Item, vm: LibraryViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeCoverSearch,
        title = { Text("Choose a cover") },
        text = {
            when (val state = vm.coverSearch) {
                is CoverSearch.Found -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(76.dp),
                    modifier = Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.urls, key = { _, url -> url }) { i, url ->
                        Cover(
                            // Medium size is enough to choose from.
                            item.copy(coverUrl = url.replace("-L.jpg", "-M.jpg")),
                            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp))
                                .clickable { vm.chooseCover(url) }
                                .semantics { contentDescription = "Cover ${i + 1}" },
                            showTitle = false,
                            preview = true,
                        )
                    }
                }
                is CoverSearch.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
                else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        },
        confirmButton = { TextButton(vm::closeCoverSearch) { Text("Close") } },
    )
}
