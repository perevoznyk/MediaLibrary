package eu.belgium.valeriya.book

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import eu.belgium.valeriya.book.ui.LibraryRoot
import eu.belgium.valeriya.book.ui.LibraryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val theme = (application as LibraryApp).theme
        setContent {
            val dark = theme.isDark()
            // The clock and other system icons must stay readable when the app's theme differs from the phone's.
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
                onDispose {}
            }
            LibraryTheme(dark) { LibraryRoot() }
        }
    }
}
