package io.github.hackerinotrollerino.fulcro

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.hackerinotrollerino.fulcro.core.Anatomy
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.scena.Glow
import io.github.hackerinotrollerino.fulcro.scena.Look
import io.github.hackerinotrollerino.fulcro.scena.Paint
import io.github.hackerinotrollerino.fulcro.scena.Stage
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Solo nella versione di prova: scatta le miniature con lo stesso palco dell'app. Vedi tools/miniature.sh. */
class PhotoActivity : ComponentActivity() {
    private val stage by lazy { Stage(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { addView(stage, SIDE, SIDE) })
        val folder = File(filesDir, "miniature").apply { mkdirs() }
        val only = intent.getStringExtra("solo")?.split(",")
        // Sfondo trasparente e palco neutro: le miniature stanno bene con ogni tema.
        stage.dress(Paint(0xFFC4C7CF.toInt(), 0xFFDDDFE6.toInt(), 0xFF6F86A6.toInt(), 0xFF76546F.toInt()))
        // createScaledBitmap vorrebbe un altro thread, ma qui non c'è nessuna schermata da tenere fluida.
        @SuppressLint("ThreadConstraint")
        fun small() = Bitmap.createScaledBitmap(checkNotNull(stage.getBitmap(SIDE, SIDE)), SIDE / 2, SIDE / 2, true)
        lifecycleScope.launch {
            for (e in Catalog.all) {
                if (only != null && e.id !in only) continue
                stage.show(Look(e.id, Glow.of(e), Anatomy.sides(e.id, true)))
                stage.strike()
                delay(100)
                while (!stage.ready) delay(50)
                stage.strike()
                delay(350)
                // Disegnata al doppio e ridotta: bordi più puliti.
                File(folder, "${e.id}.webp").outputStream().use { small().compress(Bitmap.CompressFormat.WEBP_LOSSY, 86, it) }
            }
            Log.i("Fulcro", "MINIATURE pronte")
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stage.release()
    }

    private companion object { const val SIDE = 1024 }
}
