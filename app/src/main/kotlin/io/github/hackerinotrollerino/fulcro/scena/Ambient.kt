package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.IndirectLight
import com.google.android.filament.utils.HDRLoader
import com.google.android.filament.utils.IBLPrefilterContext
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

/** Luce ambientale presa dalla fotografia panoramica di una stanza vera, preparata sul telefono all'avvio. */
class Ambient(context: Context, private val engine: Engine) {
    /** Gli attrezzi usati per preparare la luce. Buttarli via subito ferma l'app finché la scheda grafica non ha finito: più di mezzo secondo. */
    private var leftovers: (() -> Unit)? = null
    private val reflections = run {
        val bytes = context.assets.open("luce.hdr").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { flip() }
        val panorama = checkNotNull(HDRLoader.createTexture(engine, buffer)) { "Luce ambientale non leggibile" }
        val filters = IBLPrefilterContext(engine)
        val toCube = IBLPrefilterContext.EquirectangularToCubemap(filters)
        val blur = IBLPrefilterContext.SpecularFilter(filters)
        val cube = toCube.run(panorama)
        leftovers = {
            engine.destroyTexture(cube)
            engine.destroyTexture(panorama)
            blur.destroy()
            toCube.destroy()
            filters.destroy()
        }
        blur.run(cube)
    }
    val light: IndirectLight = IndirectLight.Builder().reflections(reflections).intensity(1.05f).build(engine)

    fun turn(degrees: Float) {
        val a = Math.toRadians(degrees.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        light.setRotation(floatArrayOf(c, 0f, -s, 0f, 1f, 0f, s, 0f, c))
    }

    /** Da chiamare quando il robot è già sullo schermo: a quel punto non c'è più niente da aspettare. */
    fun tidy() {
        leftovers?.invoke()
        leftovers = null
    }

    fun destroy() {
        tidy()
        engine.destroyIndirectLight(light)
        engine.destroyTexture(reflections)
    }
}
