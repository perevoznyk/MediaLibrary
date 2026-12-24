package eu.belgium.valeriya.book.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel

private enum class Screen(val label: String, val icon: ImageVector) {
    LIBRARY("Library", Icons.Outlined.CollectionsBookmark),
    STATS("Stats", Icons.Outlined.BarChart),
    SETTINGS("Settings", Icons.Outlined.Settings),
}

@Composable
fun LibraryRoot(vm: LibraryViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf(Screen.LIBRARY) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { message ->
            // The edit sheet covers the snackbar.
            if (vm.draft != null && message.action == null) {
                Toast.makeText(context, message.text, Toast.LENGTH_LONG).show()
                return@collect
            }
            val result = snackbar.showSnackbar(
                message.text,
                message.action,
                duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.onAction()
        }
    }

    LaunchedEffect(vm) {
        vm.finishedReports.collect { uri ->
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                context.startActivity(view)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "PDF saved", Toast.LENGTH_LONG).show()
            }
        }
    }

    val csv = vm.csv
    if (csv != null) {
        BackHandler { vm.closeCsv() }
        CsvImportScreen(csv, onCancel = vm::closeCsv, onImport = vm::importCsv)
        return
    }

    BackHandler(enabled = screen != Screen.LIBRARY) { screen = Screen.LIBRARY }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Screen.entries.forEach {
                    NavigationBarItem(
                        selected = it == screen,
                        onClick = { screen = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when (screen) {
                Screen.LIBRARY -> LibraryScreen(vm)
                Screen.STATS -> StatsScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
            }
        }
    }

    vm.draft?.let { EditSheet(it, vm) }
}
