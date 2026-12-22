package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.android.TextureHelper
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Muscle

/** Tinge pelle e vestiti sopra i muscoli che lavorano, con le maschere sfumate preparate in Blender. */
class Muscles(private val context: Context, private val engine: Engine) {
    private class Skin(val material: String, val image: String, val atlas: String)

    private val skins = listOf(
        Skin("PELLE", "pelle", "PELLE"), Skin("MAGLIA", "maglia", "STOFFA"), Skin("PANTALONI", "pantaloni", "STOFFA"),
    )
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
        .apply { anisotropy = 4f }
    private val available = context.assets.list("muscoli").orEmpty().toSet()
    private val textures = skins.associateWith {
        Texture.Builder().width(SIZE).height(SIZE).levels(12).format(Texture.InternalFormat.SRGB8_A8)
            .sampler(Texture.Sampler.SAMPLER_2D).usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE).build(engine)
    }

    /** Prepara le immagini nell'ordine di [skins]: lento, va chiamato fuori dal thread principale. */
    fun prepare(exercise: Exercise): List<Bitmap> {
        val options = BitmapFactory.Options().apply { inMutable = true }
        return skins.map { skin ->
            val image = context.assets.open("tinte/${skin.image}.jpg").use { checkNotNull(BitmapFactory.decodeStream(it, null, options)) }
            val canvas = Canvas(image)
            for (m in exercise.secondary) dye(canvas, skin.atlas, m, SECONDARY)
            for (m in exercise.primary) dye(canvas, skin.atlas, m, PRIMARY)
            image
        }
    }

    fun apply(images: List<Bitmap>, materials: Array<MaterialInstance>) {
        for ((skin, image) in skins.zip(images)) {
            val texture = textures.getValue(skin)
            TextureHelper.setBitmap(engine, texture, 0, image)
            texture.generateMipmaps(engine)
            materials.filter { it.name == skin.material }.forEach { it.setParameter("baseColorMap", texture, sampler) }
        }
    }

    private fun dye(canvas: Canvas, atlas: String, muscle: Muscle, tint: Int) {
        val name = "${atlas}_${muscle.name}.png"
        if (name !in available) return
        val gray = context.assets.open("muscoli/$name").use(BitmapFactory::decodeStream)
        val row = IntArray(gray.width * gray.height)
        gray.getPixels(row, 0, gray.width, 0, 0, gray.width, gray.height)
        // Il grigio della maschera diventa opacita' della tinta.
        val strength = Color.alpha(tint)
        for (i in row.indices) row[i] = (((row[i] and 0xFF) * strength / 255) shl 24) or (tint and 0xFFFFFF)
        val stain = Bitmap.createBitmap(row, gray.width, gray.height, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(stain, null, Rect(0, 0, canvas.width, canvas.height), Paint(Paint.FILTER_BITMAP_FLAG))
        gray.recycle()
        stain.recycle()
    }

    fun destroy() = textures.values.forEach(engine::destroyTexture)

    private companion object {
        const val SIZE = 2048

        // Gli stessi colori di tools/blender/meta.py.
        val PRIMARY = Color.argb(0.88f, 0.91f, 0.36f, 0.09f)
        val SECONDARY = Color.argb(0.72f, 0.94f, 0.66f, 0.34f)
    }
}
