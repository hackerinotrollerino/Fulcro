package io.github.hackerinotrollerino.fulcro.scena

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.VelocityTracker
import android.view.ViewConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.Material.UserVariantFilterBit as Variant
import com.google.android.filament.Renderer
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import io.github.hackerinotrollerino.fulcro.core.Plate
import java.nio.ByteBuffer
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tan

/** Cosa mostrare: l'animazione, i muscoli accesi, e se il corpo sta fermo e gira soltanto. */
data class Look(val clip: String, val tints: Map<Plate, Int>, val still: Boolean = false)

/** I colori del palco, presi dal tema: il pavimento sfuma nella schermata, che si vede dietro. */
data class Paint(val floor: Int, val wall: Int, val mat: Int, val band: Int)

/** Palco 3D: mostra un esercizio in ciclo, ruotabile con un dito e ingrandibile con due. */
@SuppressLint("ViewConstructor")
class Stage(context: Context) : TextureView(context), Choreographer.FrameCallback {
    var speed = 1f
    var playing = true

    /** Vero quando la scena dell'esercizio richiesto e' davvero sullo schermo. */
    var ready by mutableStateOf(false)
        private set

    /** Pixel in alto e in basso coperti da comandi: il corpo si centra nello spazio che resta. */
    var coveredTop = 0
    var coveredBottom = 0

    /** Chiamato la prima volta che la vista viene girata con le dita. */
    var onTurn: (() -> Unit)? = null

    private val engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private val sun = EntityManager.get().create()
    private val ambient = Ambient(context, engine)
    private val tones = ColorGrading.Builder().toneMapper(ToneMapper.PBRNeutral()).build(engine)
    private val materials = UbershaderProvider(engine)
    private val loader = AssetLoader(engine, materials, EntityManager.get())
    private val ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private var released = false
    private var shown = false

    private val files = ResourceLoader(engine)
    private var loading = true
    private var compiling = 0
    private var drawn = 0
    private var wanted: Look? = null
    private var paint: Paint? = null
    private val asset = run {
        val bytes = context.assets.open("fulcro.glb").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { flip() }
        checkNotNull(loader.createAsset(buffer)) { "Modello 3D non leggibile" }.also {
            check(files.asyncBeginLoad(it)) { "Texture 3D non leggibili" }
        }
    }
    private val glow = Glow(context, asset.instance.materialInstances)
    private val animator = asset.instance.animator
    private val clips = (0 until animator.animationCount).associateBy { animator.getAnimationName(it) }

    private var clip = 0
    private var time = 0f
    private var lastFrame = 0L
    private var framing = Framing(30f, floatArrayOf(0f, 0.9f, 0f), 0.5f, 0.9f, 0f)
    private var yaw = 30f
    private var pitch = 14f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var turning = false
    /** Giro che continua dopo aver lasciato il dito, in gradi al secondo. */
    private var spin = 0f
    /** Vista verso cui la camera sta tornando da sola. */
    private var goal: FloatArray? = null

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoom = (zoom / detector.scaleFactor).coerceIn(0.45f, 1.2f)
            return true
        }
    })

    init {
        view.scene = scene
        view.camera = camera
        view.colorGrading = tones
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply { enabled = true }
        view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
            enabled = true
            radius = 0.25f
            intensity = 1.1f
            quality = View.QualityLevel.MEDIUM
            upsampling = View.QualityLevel.HIGH
        }
        // Le ombre morbide (PCSS, DPCF, VSM) fanno cadere Filament 1.82 quando c'e' un materiale trasparente come il pavimento.
        view.setShadowType(View.ShadowType.PCF)
        renderer.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        }
        view.blendMode = View.BlendMode.TRANSLUCENT
        camera.setExposure(1f)
        scene.indirectLight = ambient.light
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(1f, 0.985f, 0.96f).intensity(1.9f)
            .direction(0.52f, -0.74f, -0.42f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 1024
                shadowFar = 9f
            })
            .build(engine, sun)
        scene.addEntity(sun)
        val renderables = engine.renderableManager
        for (e in asset.renderableEntities) {
            val r = renderables.getInstance(e)
            // Il riquadro della mesh e' quello della posa di partenza: con lo scheletro in moto taglierebbe pezzi.
            renderables.setCulling(r, false)
            renderables.setCastShadows(r, asset.getName(e) !in setOf("Pavimento", "Parete"))
            renderables.setReceiveShadows(r, true)
        }
        ui.isOpaque = false
        ui.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let(engine::destroySwapChain)
                swapChain = engine.createSwapChain(surface, ui.swapChainFlags)
            }

            override fun onDetachedFromSurface() {
                swapChain?.let(engine::destroySwapChain)
                swapChain = null
                engine.flushAndWait()
            }

            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                camera.setProjection(FOV.toDouble(), width.toDouble() / height, 0.05, 40.0, Camera.Fov.VERTICAL)
            }
        }
        ui.attachTo(this)
        // Disegnare non basta: al primo avvio la scheda grafica compila per qualche secondo. Conta il fotogramma arrivato.
        val inner = checkNotNull(surfaceTextureListener)
        surfaceTextureListener = object : SurfaceTextureListener by inner {
            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                inner.onSurfaceTextureUpdated(surface)
                if (drawn > 1) ready = true
            }
        }
    }

    fun show(look: Look) {
        if (look == wanted) return
        val first = wanted?.clip != look.clip
        wanted = look
        clip = clips.getValue(look.clip)
        time = 0f
        framing = Views.of(context, look.clip)
        startView()
        // La luce da studio sta sempre nello stesso posto rispetto a chi guarda.
        val a = Math.toRadians(yaw.toDouble())
        val (x, z) = 0.52 to -0.42
        engine.lightManager.setDirection(
            engine.lightManager.getInstance(sun),
            (x * cos(a) + z * sin(a)).toFloat(), -0.74f, (-x * sin(a) + z * cos(a)).toFloat(),
        )
        ambient.turn(yaw)
        glow.aim(look.tints, first)
        if (first && drawn == 0) ready = false
    }

    /** Colora il palco con i colori del tema. */
    fun dress(colors: Paint) {
        if (colors == paint) return
        paint = colors
        for (m in asset.instance.materialInstances) {
            val c = when (m.name) {
                "PAVIMENTO" -> colors.floor
                "PARETE" -> colors.wall
                "TAPPETO" -> colors.mat
                "ELASTICO" -> colors.band
                else -> continue
            }
            m.setParameter("baseColorFactor", Glow.linear(Color.red(c)), Glow.linear(Color.green(c)), Glow.linear(Color.blue(c)), 1f)
        }
    }

    /** Ferma il movimento nell'istante più riconoscibile: serve per le miniature. */
    fun strike() {
        playing = false
        time = framing.pose
        zoom = 0.97f
    }

    private fun startView() {
        yaw = if (wanted?.still == true) 0f else framing.yaw
        pitch = if (wanted?.still == true) 4f else 14f
        zoom = 1f
        spin = 0f
        goal = null
    }

    /** Torna con un movimento morbido all'inquadratura di partenza. */
    fun resetView() {
        spin = 0f
        goal = floatArrayOf(framing.yaw, 14f, 1f)
    }

    /** Mezzo giro: davanti e dietro. */
    fun flip() {
        spin = 0f
        val half = Math.round(yaw / 180f) + 1
        goal = floatArrayOf(half * 180f, 4f, 1f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        shown = true
        lastFrame = 0
        time = 0f
        startView()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        shown = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    override fun doFrame(now: Long) {
        // Se la vista viene tolta durante questo stesso fotogramma, la rimozione arriva tardi: senza controllo il ciclo ripartirebbe da solo.
        if (released || !shown) return
        Choreographer.getInstance().postFrameCallback(this)
        val delta = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceAtMost(0.1f)
        lastFrame = now
        if (loading) {
            files.asyncUpdateLoad()
            engine.flush()
            if (files.asyncGetLoadProgress() < 1f) return
            loading = false
            asset.releaseSourceData()
            prepare()
        }
        if (compiling > 0) return engine.flush()
        // Ogni comando mandato al motore senza poi disegnare resta in coda, e la coda piena fa cadere l'app.
        val target = swapChain
        if (wanted == null || target == null || !ui.isReadyToRender) return
        if (playing && wanted?.still != true) time = (time + delta * speed) % animator.getAnimationDuration(clip)
        move(delta)
        glow.step(delta)
        animator.applyAnimation(clip, time)
        animator.updateBoneMatrices()
        aim()
        if (renderer.beginFrame(target, now)) {
            renderer.render(view)
            renderer.endFrame()
            drawn++
        } else engine.flush()
    }

    /** Compila tutti i programmi grafici e solo dopo mette in scena il robot: farlo al primo fotogramma blocca la schermata. */
    private fun prepare() {
        val all = asset.instance.materialInstances.map { it.material }.distinctBy { it.nativeObject }
        compiling = all.size
        val main = Handler(Looper.getMainLooper())
        for (m in all) m.compile(Material.CompilerPriorityQueue.HIGH, VARIANTS, main) {
            if (--compiling == 0 && !released) scene.addEntities(asset.entities)
        }
    }

    /** Inerzia del dito e ritorno alla vista iniziale. */
    private fun move(delta: Float) {
        goal?.let { (y, p, z) ->
            val k = 1 - exp(-7f * delta)
            // Per la strada più corta, anche dopo molti giri.
            val turn = if (wanted?.still == true) y - yaw else (y - yaw).IEEErem(360f)
            yaw += turn * k
            pitch += (p - pitch) * k
            zoom += (z - zoom) * k
            if (abs(turn) < 0.2f && abs(p - pitch) < 0.2f && abs(z - zoom) < 0.005f) goal = null
        }
        if (!turning && spin != 0f) {
            yaw += spin * delta
            spin *= exp(-4f * delta)
            if (abs(spin) < 2f) spin = 0f
        }
    }

    private fun aim() {
        val aspect = if (height > 0) width.toFloat() / height else 1f
        val free = if (height > 0) (height - coveredTop - coveredBottom).coerceAtLeast(height / 3).toFloat() / height else 1f
        camera.setShift(0.0, if (height > 0) (coveredBottom - coveredTop).toDouble() / height else 0.0)
        val half = tan(Math.toRadians(FOV / 2.0)).toFloat()
        val y = Math.toRadians(yaw.toDouble())
        // Distanza misurata sulla vista iniziale: inclinando la camera il corpo non si allontana.
        val p0 = Math.toRadians(if (wanted?.still == true) 4.0 else 14.0)
        // Chi si alza di solito non è anche disteso: della larghezza conta solo una parte.
        val tall = framing.tall * cos(p0).toFloat() + framing.wide * sin(p0).toFloat() * 0.5f
        val distance = (maxOf(framing.wide / (half * aspect), tall * 1.08f / (half * free)) + framing.wide * 0.4f) * zoom
        val p = Math.toRadians(pitch.toDouble())
        val c = framing.center
        camera.lookAt(
            c[0] + distance * sin(y) * cos(p), c[1] + distance * sin(p), c[2] + distance * cos(y) * cos(p),
            c[0].toDouble(), c[1].toDouble(), c[2].toDouble(), 0.0, 1.0, 0.0,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val still = wanted?.still == true
        // Dentro un elenco che scorre il corpo si gira solo in orizzontale: in verticale scorre la pagina.
        if (!still) {
            parent?.requestDisallowInterceptTouchEvent(true)
            pinch.onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; spin = 0f; goal = null; turning = !still; velocity.clear() }
            MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1 && !pinch.isInProgress) {
                val dx = abs(event.x - downX)
                if (!turning && dx > slop && dx > abs(event.y - downY)) { turning = true; parent?.requestDisallowInterceptTouchEvent(true) }
                if (turning) {
                    val scale = 0.35f / resources.displayMetrics.density
                    yaw -= (event.x - lastX) * scale * 1.4f
                    if (!still) pitch = (pitch + (event.y - lastY) * scale).coerceIn(-2f, 85f)
                    if (dx > slop) onTurn?.also { onTurn = null }?.invoke()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (turning && !pinch.isInProgress) {
                    velocity.addMovement(event)
                    velocity.computeCurrentVelocity(1000)
                    spin = (-velocity.xVelocity * 0.49f / resources.displayMetrics.density).coerceIn(-420f, 420f)
                }
                turning = false
                performClick()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> { velocity.clear(); if (event.actionMasked == MotionEvent.ACTION_CANCEL) turning = false }
        }
        velocity.addMovement(event)
        lastX = event.x
        lastY = event.y
        return true
    }

    private val velocity = VelocityTracker.obtain()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun performClick(): Boolean = super.performClick()

    fun release() {
        if (released) return
        released = true
        Choreographer.getInstance().removeFrameCallback(this)
        ui.detach()
        velocity.recycle()
        files.asyncCancelLoad()
        files.destroy()
        loader.destroyAsset(asset)
        materials.destroyMaterials()
        materials.destroy()
        loader.destroy()
        ambient.destroy()
        engine.destroyColorGrading(tones)
        engine.destroyEntity(sun)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        EntityManager.get().destroy(sun)
        engine.destroy()
    }

    private companion object {
        const val FOV = 32f
        const val VARIANTS = Variant.DIRECTIONAL_LIGHTING or Variant.SHADOW_RECEIVER or Variant.SKINNING

        init { Utils.init() }
    }
}
