@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.hackerinotrollerino.fulcro.R

/** Google Sans Flex: [round] arrotonda i terminali, come nei titoli e nell'orologio dei Pixel. */
@OptIn(ExperimentalTextApi::class)
private fun flex(weight: Int, round: Float, optical: Float) = Font(R.font.google_sans_flex, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.Setting("ROND", round), FontVariation.Setting("opsz", optical)))

private val Testo = FontFamily(flex(400, 0f, 18f), flex(500, 0f, 18f), flex(600, 0f, 18f), flex(700, 0f, 18f))
private val Titoli = FontFamily(flex(400, 100f, 48f), flex(500, 100f, 48f), flex(600, 100f, 48f), flex(700, 100f, 48f))

private fun TextStyle.title(weight: Int) = copy(fontFamily = Titoli, fontWeight = FontWeight(weight), letterSpacing = 0.sp)
private fun TextStyle.text(weight: Int) = copy(fontFamily = Testo, fontWeight = FontWeight(weight), letterSpacing = 0.sp, fontFeatureSettings = "tnum")

/** Le misure sono quelle di Material 3; le varianti "Emphasized" sono più pesanti. */
private val type = Typography().run {
    Typography(
        displayLarge = displayLarge.title(500), displayMedium = displayMedium.title(500), displaySmall = displaySmall.title(500),
        headlineLarge = headlineLarge.title(500), headlineMedium = headlineMedium.title(500), headlineSmall = headlineSmall.title(500),
        titleLarge = titleLarge.title(500), titleMedium = titleMedium.text(600), titleSmall = titleSmall.text(600),
        bodyLarge = bodyLarge.text(400), bodyMedium = bodyMedium.text(400), bodySmall = bodySmall.text(400),
        labelLarge = labelLarge.text(600), labelMedium = labelMedium.text(500), labelSmall = labelSmall.text(500),
        displayLargeEmphasized = displayLarge.title(700), displayMediumEmphasized = displayMedium.title(700), displaySmallEmphasized = displaySmall.title(700),
        headlineLargeEmphasized = headlineLarge.title(700), headlineMediumEmphasized = headlineMedium.title(700), headlineSmallEmphasized = headlineSmall.title(700),
        titleLargeEmphasized = titleLarge.title(600), titleMediumEmphasized = titleMedium.text(700), titleSmallEmphasized = titleSmall.text(700),
        bodyLargeEmphasized = bodyLarge.text(600), bodyMediumEmphasized = bodyMedium.text(600), bodySmallEmphasized = bodySmall.text(600),
        labelLargeEmphasized = labelLarge.text(700), labelMediumEmphasized = labelMedium.text(700), labelSmallEmphasized = labelSmall.text(700),
    )
}

/** Cifre grandi: quelle della sessione si leggono a due metri, con il telefono a terra. */
fun figures(size: Int) = TextStyle(fontFamily = Titoli, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = size.sp, letterSpacing = (-0.02 * size).sp, fontFeatureSettings = "tnum")

/** Le stesse cifre dentro una forma di misura fissa: non seguono il testo ingrandito di Android, perché la forma non può crescere con loro. */
@Composable
fun figures(size: Dp): TextStyle = with(LocalDensity.current) { size.toSp() }.let { figures(1).copy(fontSize = it, lineHeight = it, letterSpacing = (-0.02).em) }

/** Lo schermo resta acceso finché questa schermata è aperta: mentre ci si allena il telefono sta a terra e nessuno lo tocca. */
@Composable
fun KeepAwake() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Stile dei Pixel: Material 3 Expressive con i colori presi dallo sfondo del telefono. */
@Composable
fun FulcroTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    MaterialExpressiveTheme(if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context), MotionScheme.expressive(), typography = type, content = content)
}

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
