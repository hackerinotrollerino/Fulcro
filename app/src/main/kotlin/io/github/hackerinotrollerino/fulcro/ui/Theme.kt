package io.github.hackerinotrollerino.fulcro.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.hackerinotrollerino.fulcro.R

/*
 * Due inchiostri, come nei vecchi manuali di ginnastica: il petrolio disegna la struttura, l'arancio segna il lavoro
 * (muscoli attivi, fatica, il tasto che fa partire). Il rosso è solo per la sicurezza.
 * inverseSurface è la "copertina" petrolio, tertiary l'arancio pieno, onTertiaryContainer l'arancio per i testi.
 */
private val light = lightColorScheme(
    primary = Color(0xFF0F5563), onPrimary = Color.White, primaryContainer = Color(0xFFD3E5E7), onPrimaryContainer = Color(0xFF0B3843),
    secondary = Color(0xFF4C6066), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE6E5), onSecondaryContainer = Color(0xFF10272D),
    tertiary = Color(0xFFF07B3A), onTertiary = Color(0xFF10272D), tertiaryContainer = Color(0xFFFBE3D4), onTertiaryContainer = Color(0xFF9A3B08),
    background = Color(0xFFEEF2F0), onBackground = Color(0xFF10272D), surface = Color(0xFFEEF2F0), onSurface = Color(0xFF10272D),
    surfaceVariant = Color(0xFFDFE6E4), onSurfaceVariant = Color(0xFF4C6066),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFF7F9F8),
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFDFE6E4),
    outline = Color(0xFF7D8E91), outlineVariant = Color(0xFFD2DBD9),
    inverseSurface = Color(0xFF0E3F4A), inverseOnSurface = Color(0xFFEEF5F3), inversePrimary = Color(0xFFA9CCD0),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFF7DAD6), onErrorContainer = Color(0xFF5E120D),
)
private val dark = darkColorScheme(
    primary = Color(0xFF8FD0D8), onPrimary = Color(0xFF06262D), primaryContainer = Color(0xFF1D4B55), onPrimaryContainer = Color(0xFFD3EBEE),
    secondary = Color(0xFFA3B9BB), onSecondary = Color(0xFF0A1E23), secondaryContainer = Color(0xFF1E3D45), onSecondaryContainer = Color(0xFFE8F0EE),
    tertiary = Color(0xFFFF9A62), onTertiary = Color(0xFF10272D), tertiaryContainer = Color(0xFF4A2A18), onTertiaryContainer = Color(0xFFFFB48A),
    background = Color(0xFF0A1E23), onBackground = Color(0xFFE8F0EE), surface = Color(0xFF0A1E23), onSurface = Color(0xFFE8F0EE),
    surfaceVariant = Color(0xFF1E3D45), onSurfaceVariant = Color(0xFFA3B9BB),
    surfaceContainerLowest = Color(0xFF08191D), surfaceContainerLow = Color(0xFF112B31), surfaceContainer = Color(0xFF0E252B),
    surfaceContainerHigh = Color(0xFF16343B), surfaceContainerHighest = Color(0xFF1E3D45),
    outline = Color(0xFF6F8A8E), outlineVariant = Color(0xFF244149),
    inverseSurface = Color(0xFF174853), inverseOnSurface = Color(0xFFEEF5F3), inversePrimary = Color(0xFFA9CCD0),
    error = Color(0xFFF2B8B2), onError = Color(0xFF601410), errorContainer = Color(0xFF7A221B), onErrorContainer = Color(0xFFFBDDD9),
)

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(R.font.archivo, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)))

private val Testo = FontFamily(archivo(400, 100f), archivo(500, 100f), archivo(600, 100f), archivo(700, 100f))
private val Titoli = FontFamily(archivo(700, 110f))

private fun title(size: Int, line: Int, tight: Float = -0.01f) =
    TextStyle(fontFamily = Titoli, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (size * tight).sp, fontFeatureSettings = "tnum")
private fun text(size: Int, line: Int, weight: Int = 400) =
    TextStyle(fontFamily = Testo, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp, fontFeatureSettings = "tnum")

/** Le cifre "display" si leggono a due metri, con il telefono a terra. */
private val type = Typography(
    displayLarge = title(136, 128, -0.03f), displayMedium = title(72, 72, -0.02f), displaySmall = title(44, 46, -0.02f),
    headlineLarge = title(34, 38), headlineMedium = title(27, 32), headlineSmall = title(22, 27),
    titleLarge = title(19, 24, 0f), titleMedium = text(17, 22, 600), titleSmall = text(15, 20, 600),
    bodyLarge = text(17, 25), bodyMedium = text(15, 21), bodySmall = text(13, 18),
    labelLarge = text(15, 20, 600), labelMedium = text(13, 17, 500), labelSmall = text(12, 15, 500),
)

@Composable
fun FulcroTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = type, content = content)

/** Le schede si leggono in verticale; palco, sessione e test seguono invece il telefono, che a terra spesso sta di lato. */
@Composable
fun UprightOnly() {
    val activity = LocalView.current.context as Activity
    DisposableEffect(Unit) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

/** In orizzontale lo schermo è basso: la barra di stato lascia il posto al palco. */
@Composable
fun NoStatusBar() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val bars = WindowCompat.getInsetsController((view.context as Activity).window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { bars.show(WindowInsetsCompat.Type.statusBars()) }
    }
}

/** Sopra il palco 3D, che è sempre una stanza chiara, l'ora e le icone di sistema restano scure anche con il tema scuro. */
@Composable
fun DarkStatusIcons(on: Boolean = true) {
    val view = LocalView.current
    val night = isSystemInDarkTheme()
    DisposableEffect(on, night) {
        val bars = WindowCompat.getInsetsController((view.context as Activity).window, view)
        bars.isAppearanceLightStatusBars = on || !night
        onDispose { bars.isAppearanceLightStatusBars = !night }
    }
}
