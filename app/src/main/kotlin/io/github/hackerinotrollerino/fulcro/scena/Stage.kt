package io.github.hackerinotrollerino.fulcro.scena

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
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
import io.github.hackerinotrollerino.fulcro.core.Exercise
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Palco 3D: mostra un esercizio in ciclo, ruotabile con un dito e ingrandibile con due. */
@SuppressLint("ViewConstructor")
class Stage(context: Context) : TextureView(context), Choreographer.FrameCallback {
    var speed = 1f
    var playing = true

    /** Vero quando la scena dell'esercizio richiesto e' davvero sullo schermo. */
    var ready by mutableStateOf(false)
        private set

    private val engine = Engine.create()
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private val sun = EntityManager.get().create()
    private val ambient = Ambient(context, engine)
    private val muscles = Muscles(context, engine)
    private val tones = ColorGrading.Builder().toneMapper(ToneMapper.PBRNeutral()).build(engine)
    private val materials = UbershaderProvider(engine)
    private val loader = AssetLoader(engine, materials, EntityManager.get())
    private val ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null
    private var released = false

    private val files = ResourceLoader(engine)
    private var loading = true
    private var painted = false
    private var drawn = 0
    private var wanted: Exercise? = null
    private val painter = Executors.newSingleThreadExecutor()
    private val asset = run {
        val bytes = context.assets.open("fulcro.glb").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { flip() }
        checkNotNull(loader.createAsset(buffer)) { "Modello 3D non leggibile" }.also {
            check(files.asyncBeginLoad(it)) { "Texture 3D non leggibili" }
        }
    }
    private val animator = asset.instance.animator
    private val clips = (0 until animator.animationCount).associateBy { animator.getAnimationName(it) }

    private var clip = 0
    private var time = 0f
    private var lastFrame = 0L
    private var framing = Framing(30f, floatArrayOf(0f, 0.9f, 0f), 1f, 0f)
    private var yaw = 30f
    private var pitch = 14f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoom = (zoom / detector.scaleFactor).coerceIn(0.45f, 1.6f)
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
        view.setShadowType(View.ShadowType.PCSS)
        renderer.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = doubleArrayOf(0.62, 0.59, 0.54, 1.0)
        }
        camera.setExposure(1f)
        scene.indirectLight = ambient.light
        LightManager.Builder(LightManager.Type.DIRECTIONAL).color(1f, 0.93f, 0.84f).intensity(1.7f)
            .direction(0.62f, -0.72f, -0.32f).castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowFar = 9f
                shadowBulbRadius = 0.05f
            })
            .build(engine, sun)
        scene.addEntity(sun)
        val renderables = engine.renderableManager
        for (e in asset.renderableEntities) {
            val r = renderables.getInstance(e)
            // Il riquadro della mesh e' quello della posa di partenza: con lo scheletro in moto taglierebbe pezzi.
            renderables.setCulling(r, false)
            // Le pareti non fanno ombra: la luce entra da una stanza vista in sezione.
            val room = (0 until renderables.getPrimitiveCount(r)).any { renderables.getMaterialInstanceAt(r, it).name == "PARQUET" }
            renderables.setCastShadows(r, !room && !asset.getName(e).orEmpty().startsWith("Stanza"))
            renderables.setReceiveShadows(r, true)
        }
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

    fun show(exercise: Exercise) {
        clip = clips.getValue(exercise.id)
        time = 0f
        framing = Views.of(context, exercise.id)
        resetView()
        // Negli esercizi al muro ruota tutta la stanza: la luce della finestra la segue.
        val a = Math.toRadians(framing.room.toDouble())
        val (x, z) = 0.62 to -0.32
        engine.lightManager.setDirection(
            engine.lightManager.getInstance(sun),
            (x * cos(a) + z * sin(a)).toFloat(), -0.72f, (-x * sin(a) + z * cos(a)).toFloat(),
        )
        ambient.turn(framing.room)
        if (wanted?.id == exercise.id) return
        wanted = exercise
        painted = false
        drawn = 0
        ready = false
        painter.execute {
            val images = muscles.prepare(exercise)
            post {
                if (released || wanted?.id != exercise.id) return@post
                muscles.apply(images, asset.instance.materialInstances)
                painted = true
            }
        }
    }

    fun resetView() {
        yaw = framing.yaw
        pitch = 14f
        zoom = 1f
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrame = 0
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    override fun doFrame(now: Long) {
        if (released) return
        Choreographer.getInstance().postFrameCallback(this)
        val delta = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceAtMost(0.1f)
        lastFrame = now
        if (loading) {
            files.asyncUpdateLoad()
            if (files.asyncGetLoadProgress() < 1f) return
            loading = false
            asset.releaseSourceData()
            scene.addEntities(asset.entities)
        }
        if (!painted) return
        if (playing) time = (time + delta * speed) % animator.getAnimationDuration(clip)
        animator.applyAnimation(clip, time)
        animator.updateBoneMatrices()
        aim()
        val target = swapChain ?: return
        if (ui.isReadyToRender && renderer.beginFrame(target, now)) {
            renderer.render(view)
            renderer.endFrame()
            drawn++
        }
    }

    private fun aim() {
        val aspect = if (height > 0) width.toFloat() / height else 1f
        val half = tan(Math.toRadians(FOV / 2.0)).toFloat() * minOf(1f, aspect)
        val distance = framing.radius / half * 0.98f * zoom
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        val c = framing.center
        camera.lookAt(
            c[0] + distance * sin(y) * cos(p), c[1] + distance * sin(p), c[2] + distance * cos(y) * cos(p),
            c[0].toDouble(), c[1].toDouble(), c[2].toDouble(), 0.0, 1.0, 0.0,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        pinch.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1 && !pinch.isInProgress) {
                val scale = 0.35f / resources.displayMetrics.density
                yaw -= (event.x - lastX) * scale * 1.4f
                pitch = (pitch + (event.y - lastY) * scale).coerceIn(-2f, 85f)
            }
            MotionEvent.ACTION_UP -> performClick()
        }
        lastX = event.x
        lastY = event.y
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    fun release() {
        if (released) return
        released = true
        Choreographer.getInstance().removeFrameCallback(this)
        ui.detach()
        painter.shutdownNow()
        files.asyncCancelLoad()
        files.destroy()
        loader.destroyAsset(asset)
        materials.destroyMaterials()
        materials.destroy()
        loader.destroy()
        ambient.destroy()
        muscles.destroy()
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

        init { Utils.init() }
    }
}
