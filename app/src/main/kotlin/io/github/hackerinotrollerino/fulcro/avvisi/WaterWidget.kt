package io.github.hackerinotrollerino.fulcro.avvisi

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import io.github.hackerinotrollerino.fulcro.MainActivity
import io.github.hackerinotrollerino.fulcro.R
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import io.github.hackerinotrollerino.fulcro.fulcro
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin

/** Il widget dell'acqua: a che punto sei e un tasto per segnare un bicchiere, senza aprire l'app. */
class WaterWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, WaterNudges.plan(context.fulcro.diary.data))

    companion object {
        fun refresh(context: Context, plan: WaterPlan) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, WaterWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, view(context, plan))
        }

        private fun view(context: Context, plan: WaterPlan): RemoteViews {
            val today = LocalDate.now()
            val drunk = plan.drunk(today)
            val goal = plan.goal(today)
            return RemoteViews(context.packageName, R.layout.widget_acqua).apply {
                setImageViewBitmap(R.id.livello, drop(context, drunk.toFloat() / goal))
                setTextViewText(R.id.bevuto, "${Water.litres(drunk)} L")
                setTextViewText(R.id.obiettivo, if (drunk >= goal) "obiettivo raggiunto" else "di ${Water.amount(goal)}")
                setContentDescription(R.id.aggiungi, "Segna ${Water.amount(plan.glass)}")
                setOnClickPendingIntent(R.id.aggiungi, WaterNudges.drunk(context, 4, plan.glass))
                setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 11,
                    Intent(context, MainActivity::class.java).setAction(MainActivity.APRI_ACQUA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.ACQUA, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }

        /** Un cerchio che si riempie, con il pelo dell'acqua mosso. */
        private fun drop(context: Context, share: Float): Bitmap {
            val size = 168
            val out = createBitmap(size, size)
            val c = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            c.clipPath(Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) })
            c.drawColor(context.getColor(R.color.acqua_vuoto))
            paint.color = context.getColor(R.color.acqua_pieno)
            val level = size * (1 - share.coerceIn(0f, 1f))
            if (share > 0) c.drawPath(Path().apply {
                moveTo(0f, size.toFloat())
                for (x in 0..size step 4) lineTo(x.toFloat(), level + if (share < 1) 5 * sin(x * 2 * PI / size * 1.5).toFloat() else 0f)
                lineTo(size.toFloat(), size.toFloat())
                close()
            }, paint)
            return out
        }
    }
}
