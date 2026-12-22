package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Carta, inchiostro e petrolio. L'arancio e' solo per i muscoli al lavoro, il rosso solo per la sicurezza.
val Arancio = Color(0xFFE0702A)

private val light = lightColorScheme(
    primary = Color(0xFF1F5560), onPrimary = Color.White, primaryContainer = Color(0xFFD3E4E4), onPrimaryContainer = Color(0xFF0E343C),
    secondary = Color(0xFF6B5B45), onSecondary = Color.White, secondaryContainer = Color(0xFFE9E1D1), onSecondaryContainer = Color(0xFF3A3021),
    tertiary = Color(0xFFB4531A), onTertiary = Color.White,
    background = Color(0xFFF6F3EC), onBackground = Color(0xFF1D2A2E), surface = Color(0xFFF6F3EC), onSurface = Color(0xFF1D2A2E),
    surfaceVariant = Color(0xFFE9E4D8), onSurfaceVariant = Color(0xFF515B5C), surfaceContainer = Color(0xFFEFEBE1),
    surfaceContainerLow = Color(0xFFFBF9F4), surfaceContainerHigh = Color(0xFFE9E4D8), surfaceContainerHighest = Color(0xFFE3DDCF),
    outline = Color(0xFF8A8F8B), outlineVariant = Color(0xFFD5CFC1), error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF7DAD6), onErrorContainer = Color(0xFF5E120D),
)
private val dark = darkColorScheme(
    primary = Color(0xFF8FC7CE), onPrimary = Color(0xFF07333B), primaryContainer = Color(0xFF1F4A53), onPrimaryContainer = Color(0xFFD3E9EB),
    secondary = Color(0xFFD5C5A9), onSecondary = Color(0xFF3A3021), secondaryContainer = Color(0xFF3B3629), onSecondaryContainer = Color(0xFFEDE1CB),
    tertiary = Color(0xFFF2A26B), onTertiary = Color(0xFF4B1F04),
    background = Color(0xFF12191B), onBackground = Color(0xFFE8E5DD), surface = Color(0xFF12191B), onSurface = Color(0xFFE8E5DD),
    surfaceVariant = Color(0xFF2A3437), onSurfaceVariant = Color(0xFFB6BDBB), surfaceContainer = Color(0xFF1B2427),
    surfaceContainerLow = Color(0xFF172022), surfaceContainerHigh = Color(0xFF243033), surfaceContainerHighest = Color(0xFF2E3A3D),
    outline = Color(0xFF7F8A89), outlineVariant = Color(0xFF39464A), error = Color(0xFFF2B8B2), onError = Color(0xFF601410),
    errorContainer = Color(0xFF7A221B), onErrorContainer = Color(0xFFFBDDD9),
)

@Composable
fun FulcroTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
