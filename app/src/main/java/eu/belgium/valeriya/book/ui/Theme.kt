package eu.belgium.valeriya.book.ui

import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** The chosen theme. A preference of this phone, so it is not part of a backup. */
class ThemeSetting(private val preferences: SharedPreferences) {
    var mode by mutableStateOf(ThemeMode.entries.find { it.name == preferences.getString(KEY, null) } ?: ThemeMode.SYSTEM)
        private set

    fun choose(new: ThemeMode) {
        mode = new
        preferences.edit().putString(KEY, new.name).apply()
    }

    @Composable
    fun isDark() = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    private companion object {
        const val KEY = "theme"
    }
}

private val Dark = darkColorScheme(
    primary = Color(0xFFF28B8B), onPrimary = Color(0xFF3B0A0D),
    primaryContainer = Color(0xFF6E2C30), onPrimaryContainer = Color(0xFFFFDAD9),
    secondary = Color(0xFFD9C1C0), onSecondary = Color(0xFF3C2D2D),
    secondaryContainer = Color(0xFF4A3838), onSecondaryContainer = Color(0xFFF6DDDC),
    tertiary = Color(0xFF8FC7E8), onTertiary = Color(0xFF00344B),
    tertiaryContainer = Color(0xFF1D4C64), onTertiaryContainer = Color(0xFFC6E7FF),
    background = Color(0xFF181818), onBackground = Color(0xFFE4E2E1),
    surface = Color(0xFF181818), onSurface = Color(0xFFE4E2E1),
    surfaceVariant = Color(0xFF3A3838), onSurfaceVariant = Color(0xFFBDB8B7),
    surfaceContainerLowest = Color(0xFF111111), surfaceContainerLow = Color(0xFF202124),
    surfaceContainer = Color(0xFF232428), surfaceContainerHigh = Color(0xFF2B2C30),
    surfaceContainerHighest = Color(0xFF36373B),
    outline = Color(0xFF8A8584), outlineVariant = Color(0xFF474444),
)

private val Light = lightColorScheme(
    primary = Color(0xFFA83A41), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD9), onPrimaryContainer = Color(0xFF5A1219),
    secondary = Color(0xFF775656), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFADCDB), onSecondaryContainer = Color(0xFF4A3030),
    tertiary = Color(0xFF2A6582), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC6E7FF), onTertiaryContainer = Color(0xFF064C68),
    background = Color(0xFFFCF9F8), onBackground = Color(0xFF1C1B1B),
    surface = Color(0xFFFCF9F8), onSurface = Color(0xFF1C1B1B),
    surfaceVariant = Color(0xFFEDE4E3), onSurfaceVariant = Color(0xFF534948),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F2F1),
    surfaceContainer = Color(0xFFF2ECEB), surfaceContainerHigh = Color(0xFFECE6E5),
    surfaceContainerHighest = Color(0xFFE6E0DF),
    outline = Color(0xFF857473), outlineVariant = Color(0xFFD8C9C8),
)

@Composable
fun LibraryTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
