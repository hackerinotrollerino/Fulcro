package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icone di Fulcro: tratto da 2 con estremi tondi, come l'asta del marchio. */
object Segni {
    private fun icon(line: String? = null, fill: String? = null) = ImageVector.Builder("segno", 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        if (fill != null) addPath(addPathNodes(fill), fill = ink)
        if (line != null) addPath(addPathNodes(line), stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

    /** Il marchio: una leva in equilibrio, che è anche una persona. */
    val Leva = icon("M4 13.4L20 9.8", "M12 13.6L16.8 21H7.2Z M12 2.8a2.7 2.7 0 1 0 0 5.4a2.7 2.7 0 1 0 0-5.4Z")
    val Manubrio = icon("M6.5 7v10M17.5 7v10M6.5 12h11M3 9.8v4.4M21 9.8v4.4")
    val Colonne = icon("M5 20v-6M12 20V5M19 20V10")
    val Persona = icon("M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8M4.5 20.2c.9-3.4 3.8-5.2 7.5-5.2s6.6 1.8 7.5 5.2")
    val Pausa = icon("M8.5 6v12M15.5 6v12")
    val Avvia = icon("M8.5 6.2l9 5.8l-9 5.8Z", "M8.5 6.2l9 5.8l-9 5.8Z")
    val Vista = icon("M5.6 9.4A7 7 0 1 1 5 12M5 4.6v5h5")
    val Voce = icon("M4 10v4h3l4.5 3.6V6.4L7 10ZM15.4 9.4a3.8 3.8 0 0 1 0 5.2M18 6.8a7.4 7.4 0 0 1 0 10.4")
    val Muto = icon("M4 10v4h3l4.5 3.6V6.4L7 10ZM16 9.8l4.6 4.6M20.6 9.8L16 14.4")
    val Chiudi = icon("M6.5 6.5l11 11M17.5 6.5l-11 11")
    val Indietro = icon("M19.5 12H5M11 6l-6 6l6 6")
    val Avanti = icon("M9.5 6l6 6l-6 6")
    val Fatto = icon("M5 12.6l4.6 4.6L19 7.4")
    val Gira = icon("M4 8.5h14.5L15 5M20 15.5H5.5L9 19")
    val Meno = icon("M6 12h12")
    val Piu = icon("M6 12h12M12 6v12")
    val Cuore = icon(fill = "M12 20.4C5.8 15.9 3 12.8 3 9.2C3 6.4 5.1 4.4 7.7 4.4C9.4 4.4 11 5.3 12 6.8C13 5.3 14.6 4.4 16.3 4.4C18.9 4.4 21 6.4 21 9.2C21 12.8 18.2 15.9 12 20.4Z")
}
