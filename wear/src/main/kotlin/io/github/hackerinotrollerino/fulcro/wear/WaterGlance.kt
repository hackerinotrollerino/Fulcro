package io.github.hackerinotrollerino.fulcro.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.ProgressIndicatorColors
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.circularProgressIndicator
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.modifiers.loadAction
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.EventBuilders
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.tile
import androidx.wear.tiles.timeline
import androidx.wear.tiles.timelineEntry
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import io.github.hackerinotrollerino.fulcro.core.Water
import java.time.LocalDate
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.launch

private const val TOCCO = "bevuto-"

/** Il riquadro da scorrere accanto al quadrante: a che punto sei, e un tasto per segnare un bicchiere senza aprire l'app. */
class WaterTile : Material3TileService() {
    override suspend fun MaterialScope.tileResponse(requestParams: RequestBuilders.TileRequest): TileBuilders.Tile {
        requestParams.currentState.lastClickableId.takeIf { it.startsWith(TOCCO) }?.let { id -> WaterWatch.plan.value?.let { WaterWatch.tapped(id, it.glass) } }
        // Ogni ora si ridisegna comunque: a mezzanotte la giornata riparte da zero.
        return tile(timeline(timelineEntry(layout())), 1.hours)
    }

    override fun onTileAddEvent(requestParams: EventBuilders.TileAddEvent) { WaterWatch.scope.launch { WaterWatch.look() } }

    override fun onTileRemoveEvent(requestParams: EventBuilders.TileRemoveEvent) { WaterWatch.scope.launch { WaterWatch.look() } }

    private fun MaterialScope.layout(): LayoutElement {
        val p = WaterWatch.plan.value
        val open = clickable(ActionBuilders.LaunchAction.Builder().setAndroidActivity(
            ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(WatchActivity::class.java.name).build()).build(), "apri")
        if (p == null) return primaryLayout(titleSlot = { text("Acqua".layoutString) }, mainSlot = { text("Apri Fulcro sul telefono: la giornata arriva qui da sola.".layoutString, typography = Typography.BODY_MEDIUM, maxLines = 4) }, onClick = open)
        val today = LocalDate.now()
        val drunk = p.drunk(today)
        val goal = p.goal(today)
        return primaryLayout(
            titleSlot = { text("Acqua".layoutString) },
            mainSlot = {
                Box.Builder().setWidth(expand()).setHeight(expand())
                    .addContent(circularProgressIndicator(staticProgress = (drunk.toFloat() / goal).coerceIn(0f, 1f), size = expand(), colors = ProgressIndicatorColors(colorScheme.primary, colorScheme.surfaceContainerHigh),
                        modifier = LayoutModifier.contentDescription("${Water.litres(drunk)} di ${Water.amount(goal)}")))
                    .addContent(Column.Builder()
                        .addContent(text(Water.litres(drunk).layoutString, typography = Typography.NUMERAL_SMALL, color = colorScheme.onBackground))
                        .addContent(text("di ${Water.litres(goal)} L".layoutString, typography = Typography.BODY_SMALL, color = colorScheme.onSurfaceVariant)).build()).build()
            },
            bottomSlot = {
                textEdgeButton(onClick = clickable(loadAction(), "$TOCCO${System.currentTimeMillis()}"), modifier = LayoutModifier.contentDescription("Segna ${Water.amount(p.glass)}")) { text("+${p.glass} ml".layoutString) }
            },
            onClick = open,
        )
    }
}

/** Il dato sul quadrante: quanto hai bevuto, con l'arco che si riempie dove il quadrante lo permette. */
class WaterComplication : SuspendingComplicationDataSourceService() {
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val p = WaterWatch.plan.value
        val today = LocalDate.now()
        return data(request.complicationType, p?.drunk(today) ?: 0, p?.goal(today) ?: 2000)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(type, 1250, 2000)

    private fun data(type: ComplicationType, drunk: Int, goal: Int): ComplicationData? {
        val number = PlainComplicationText.Builder(Water.litres(drunk)).build()
        val said = PlainComplicationText.Builder("Acqua: ${Water.litres(drunk)} di ${Water.amount(goal)}").build()
        val drop = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_acqua)).build()
        val open = PendingIntent.getActivity(this, 4, Intent(this, WatchActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(drunk.coerceAtMost(goal).toFloat(), 0f, goal.toFloat(), said).setText(number).setMonochromaticImage(drop).setTapAction(open).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder("${Water.litres(drunk)} L").build(), said).setMonochromaticImage(drop).setTapAction(open).build()
            else -> null
        }
    }
}
