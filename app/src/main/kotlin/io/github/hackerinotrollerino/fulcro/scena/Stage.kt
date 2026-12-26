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
import androidx.compose.runtime.mutableIntStateOf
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
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import io.github.hackerinotrollerino.fulcro.core.Limb
import io.github.hackerinotrollerino.fulcro.core.Plate
import io.github.hackerinotrollerino.fulcro.core.Side
import java.nio.ByteBuffer
import java.nio.channels.Channels
import kotlin.concurrent.thread
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Cosa mostrare: l'animazione, i muscoli accesi, il lato per quelli che lavorano da una parte sola, e se il corpo sta fermo e gira soltanto. */
data class Look(val clip: String, val tints: Map<Plate, Int>, val sides: Map<Plate, Side> = emptyMap(), val still: Boolean = false)

/** Dove si trova un muscolo sullo schermo, in pixel, e se si vede. */
data class Mark(val x: Float, val y: Float, val seen: Boolean)

/** I colori del palco, presi dal tema: il pavimento sfuma nella schermata, che si vede dietro. */
data class Paint(val floor: Int, val wall: Int, val mat: Int, val band: Int)

/** Palco 3D: mostra un esercizio in ciclo, ruotabile con un dito e ingrandibile con due. */
@SuppressLint("ViewConstructor")
class Stage(context: Context) : TextureView(context), Choreographer.FrameCallback {
    var speed = 1f
    var playing = true
        set(value) { if (value != field) { field = value; wake() } }

    /** Vero durante la sessione: il telefono resta acceso mezz'ora, e trenta fotogrammi al secondo bastano. */
    var thrifty = false

    /** Vero quando la scena dell'esercizio richiesto e' davvero sullo schermo. */
    var ready by mutableStateOf(false)
        private set

    /** Vero: il movimento prosegue fino alla posa più riconoscibile e lì si ferma, per guardare i muscoli. */
    var hold = false
        set(value) { if (value != field) { field = value; wake() } }

    /** I muscoli da indicare, un punto per gruppo, e dove si trovano a ogni fotogramma. */
    var marked: List<Set<Plate>> = emptyList()
        set(value) { if (value != field) { field = value; marks = emptyList(); wake() } }
    var marks by mutableStateOf(emptyList<Mark>())
        private set

    /** Cresce ogni volta che corpo e vista si fermano: è il momento di sistemare le etichette. Vale 0 mentre si muovono. */
    var settled by mutableIntStateOf(0)
        private set
    private var calm = 0

    /** I muscoli verso cui girare la vista appena il corpo è in posa, con quanto conta ognuno. */
    private var wish: Map<Set<Plate>, Float>? = null
    /** Gli stessi, finché la vista resta quella scelta da sola: se il palco viene riagganciato, torna a cercarla. */
    private var faced: Map<Set<Plate>, Float>? = null

    /** Pixel in alto e in basso coperti da comandi: il corpo si centra nello spazio che resta. */
    var coveredTop = 0
        set(value) { if (value != field) { field = value; wake() } }
    var coveredBottom = 0
        set(value) { if (value != field) { field = value; wake() } }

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
    /** Attaccato alla finestra, e la finestra si vede. */
    private var attached = false
    private var visible = false
    /** Vero se il prossimo fotogramma è già prenotato. */
    private var running = false
    /** Quanti fotogrammi restano da disegnare anche se niente si muove: quando arriva a zero il palco si ferma. */
    private var pending = 0
    private var lastDraw = 0L

    private val files = ResourceLoader(engine)
    private var loading = true
    private var compiling = 0
    private var drawn = 0
    private var wanted: Look? = null
    private var paint: Paint? = null

    /** Il robot, una volta letto dal file. */
    private class Actor(context: Context, val asset: FilamentAsset, engine: Engine) {
        val glow = Glow(context, asset.instance.materialInstances)
        val body = Body(context, asset, engine)
        val animator: Animator = asset.instance.animator
        val clips = (0 until animator.animationCount).associateBy { animator.getAnimationName(it) }
    }
    private var actor: Actor? = null
    private val main = Handler(Looper.getMainLooper())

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
    /** Da dove guarda la camera, e la distanza a cui sta. */
    private val eye = FloatArray(3)
    /** Il punto che la camera guarda, e quello verso cui si sta spostando. */
    private val center = FloatArray(3)
    private var goalCenter = FloatArray(3)
    /** Il muscolo in primo piano: la camera lo segue mentre il corpo si muove. */
    private var close: FloatArray? = null

    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            zoom = (zoom / detector.scaleFactor).coerceIn(0.3f, 1.2f)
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
        // Il modello pesa 25 MB: si legge fuori dal thread principale, direttamente nel posto definitivo.
        thread(name = "modello") {
            val buffer = context.assets.open("fulcro.glb").use { input ->
                val all = ByteBuffer.allocateDirect(input.available())
                val channel = Channels.newChannel(input)
                while (all.hasRemaining() && channel.read(all) >= 0) Unit
                all.apply { flip() }
            }
            main.post { if (!released) born(buffer) }
        }
        ui.isOpaque = false
        ui.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let(engine::destroySwapChain)
                swapChain = engine.createSwapChain(surface, ui.swapChainFlags)
                wake()
            }

            override fun onDetachedFromSurface() {
                swapChain?.let(engine::destroySwapChain)
                swapChain = null
                engine.flushAndWait()
            }

            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                camera.setProjection(Framing.FOV.toDouble(), width.toDouble() / height, 0.05, 40.0, Camera.Fov.VERTICAL)
                wake()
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

    /** Mette al mondo il robot, con l'aspetto chiesto mentre si leggeva il file. */
    private fun born(buffer: ByteBuffer) {
        val asset = checkNotNull(loader.createAsset(buffer)) { "Modello 3D non leggibile" }
        check(files.asyncBeginLoad(asset)) { "Texture 3D non leggibili" }
        val renderables = engine.renderableManager
        for (e in asset.renderableEntities) {
            val r = renderables.getInstance(e)
            // Il riquadro della mesh e' quello della posa di partenza: con lo scheletro in moto taglierebbe pezzi.
            renderables.setCulling(r, false)
            renderables.setCastShadows(r, asset.getName(e) !in setOf("Pavimento", "Parete"))
            renderables.setReceiveShadows(r, true)
        }
        actor = Actor(context, asset, engine).also { a ->
            paint?.let { color(a, it) }
            wanted?.let { cast(a, it, true) }
        }
        wake()
    }

    /** Da adesso il palco disegna di nuovo. Senza movimento si ferma da solo dopo pochi fotogrammi. */
    private fun wake() {
        pending = SETTLE
        if (running || released || !attached || !visible) return
        running = true
        lastFrame = 0
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun rest() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    private fun cast(a: Actor, look: Look, fresh: Boolean) {
        clip = a.clips.getValue(look.clip)
        a.glow.aim(look.tints, look.sides, fresh)
    }

    fun show(look: Look) {
        if (look == wanted) return
        val first = wanted?.clip != look.clip
        wanted = look
        wake()
        actor?.let { cast(it, look, first) }
        if (!first) return
        framing = Views.of(context, look.clip)
        time = opening()
        faced = null
        startView()
        // La luce da studio sta sempre nello stesso posto rispetto a chi guarda.
        val a = Math.toRadians(yaw.toDouble())
        val (x, z) = 0.52 to -0.42
        engine.lightManager.setDirection(
            engine.lightManager.getInstance(sun),
            (x * cos(a) + z * sin(a)).toFloat(), -0.74f, (-x * sin(a) + z * cos(a)).toFloat(),
        )
        ambient.turn(yaw)
        if (drawn == 0) ready = false
    }

    /** Colora il palco con i colori del tema. */
    fun dress(colors: Paint) {
        if (colors == paint) return
        paint = colors
        actor?.let { color(it, colors) }
        wake()
    }

    private fun color(a: Actor, colors: Paint) {
        for (m in a.asset.instance.materialInstances) {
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
        zoom = Framing.THUMB_ZOOM
        wake()
    }

    /** Si parte dalla posa della miniatura che c'era al suo posto, così lo stacco non si vede. Il corpo fermo sta in piedi. */
    private fun opening() = if (wanted?.still == true) 0f else framing.pose

    private fun startView() {
        yaw = if (wanted?.still == true) 0f else framing.yaw
        pitch = if (wanted?.still == true) 4f else Framing.PITCH
        zoom = 1f
        spin = 0f
        goal = null
        close = null
        wish = faced
        framing.center.copyInto(center)
    }

    /** Torna con un movimento morbido all'inquadratura di partenza. */
    fun resetView() {
        spin = 0f
        close = null
        faced = null
        goalCenter = framing.center
        goal = floatArrayOf(framing.yaw, Framing.PITCH, 1f)
        wake()
    }

    /** Gira da sola dove i muscoli si vedono meglio. I numeri dicono quanto conta ognuno. */
    fun face(muscles: Map<Set<Plate>, Float>) { wish = muscles; faced = muscles; wake() }

    /** Prova tutte le viste attorno al corpo. A parità sceglie quella più vicina all'inquadratura dell'esercizio. */
    private fun seek(body: Body, muscles: Map<Set<Plate>, Float>): FloatArray {
        spin = 0f
        val total = muscles.values.sum()
        val sides = wanted!!.sides
        var best = -9f
        var view = floatArrayOf(framing.yaw, Framing.PITCH, 1f)
        for (p in listOf(4f, 14f, 30f, 50f)) for (i in 0 until 24) {
            val y = framing.yaw + i * 15f
            val d = toward(y, p)
            val seen = muscles.entries.sumOf { (plates, weight) -> (body.best(plates, d, sides).second.let { if (it > 0f) 0.2f + 0.8f * it else 0f } * weight).toDouble() }.toFloat() / total
            val turn = cos(Math.toRadians((y - framing.yaw).toDouble())).toFloat()
            val score = seen + 0.24f * abs(turn) + 0.04f * turn - 0.003f * abs(p - Framing.PITCH)
            if (score > best) { best = score; view = floatArrayOf(y, p, 1f) }
        }
        close = muscles.keys.singleOrNull()?.let { body.best(it, toward(view[0], view[1]), sides).first }
        view[2] = fit(body, view[0], view[1])
        return view
    }

    /** Avvicina la camera: tutto il corpo com'è in questa posa, con lo spazio per i nomi attorno, oppure il primo piano di un punto. */
    private fun fit(body: Body, yaw: Float, pitch: Float): Float {
        val half = Framing.HALF
        val free = free()
        close?.let { goalCenter = it; return CLOSE / (half * free) / reach() }
        val back = toward(yaw, pitch)
        val side = floatArrayOf(back[2], 0f, -back[0]).unit()
        val up = floatArrayOf(back[1] * side[2] - back[2] * side[1], back[2] * side[0] - back[0] * side[2], back[0] * side[1] - back[1] * side[0])
        // I limiti del corpo in larghezza e in altezza, visti da qui.
        val box = floatArrayOf(9f, -9f, 9f, -9f)
        for ((a, b, r) in body.tubes()) for (p in listOf(a, b)) {
            val x = p[0] * side[0] + p[1] * side[1] + p[2] * side[2]
            val y = p[0] * up[0] + p[1] * up[1] + p[2] * up[2]
            box[0] = minOf(box[0], x - r); box[1] = maxOf(box[1], x + r); box[2] = minOf(box[2], y - r); box[3] = maxOf(box[3], y + r)
        }
        val (x, y) = (box[0] + box[1]) / 2 to (box[2] + box[3]) / 2
        val depth = framing.center.let { it[0] * back[0] + it[1] * back[1] + it[2] * back[2] }
        goalCenter = FloatArray(3) { side[it] * x + up[it] * y + back[it] * depth }
        val wide = (box[1] - box[0]) / 2
        val tall = (box[3] - box[2]) / 2
        // Chi è disteso lascia posto sopra e sotto, chi è in piedi ai lati.
        return (maxOf(wide / (half * width / height * 0.90f), tall / (half * free * if (tall > wide) 0.94f else 0.62f)) + 0.15f) / reach()
    }

    private fun toward(yaw: Float, pitch: Float): FloatArray {
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        return floatArrayOf((sin(y) * cos(p)).toFloat(), sin(p).toFloat(), (cos(y) * cos(p)).toFloat())
    }

    private fun mark(body: Body, still: Boolean) {
        if (marked.isEmpty()) { if (settled != 0) settled = 0; return }
        marks = marked.map { plates ->
            val (at, sight) = body.best(plates, toward(yaw, pitch), wanted!!.sides)
            val (x, y) = project(at)
            Mark(x, y, sight > 0f)
        }
        val quiet = still && goal == null && wish == null && spin == 0f && !turning
        if (!quiet) settled = 0 else if (settled == 0) settled = ++calm
    }

    /** Il corpo sullo schermo a grandi linee: le etichette gli stanno attorno. */
    fun limbs(): List<Limb> = actor?.body?.tubes().orEmpty().map { (a, b, r) ->
        val (x0, y0, k0) = project(a)
        val (x1, y1, k1) = project(b)
        Limb(x0, y0, x1, y1, r * (k0 + k1) / 2)
    }

    /** Da metri a pixel: x, y e quanti pixel è largo un metro a quella distanza. */
    private fun project(p: FloatArray): FloatArray {
        val c = center
        val f = floatArrayOf(c[0] - eye[0], c[1] - eye[1], c[2] - eye[2]).unit()
        val r = floatArrayOf(-f[2], 0f, f[0]).unit()
        val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        val v = floatArrayOf(p[0] - eye[0], p[1] - eye[1], p[2] - eye[2])
        fun dot(a: FloatArray) = a[0] * v[0] + a[1] * v[1] + a[2] * v[2]
        val scale = height / 2f / (Framing.HALF * dot(f).coerceAtLeast(0.05f))
        return floatArrayOf(width / 2f + dot(r) * scale, height / 2f - dot(u) * scale - (coveredBottom - coveredTop) / 2f, scale)
    }

    private fun FloatArray.unit() = also { val n = sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]); for (i in 0..2) it[i] /= n }

    /** Mezzo giro: davanti e dietro. */
    fun flip() {
        spin = 0f
        goalCenter = framing.center
        val half = Math.round(yaw / 180f) + 1
        goal = floatArrayOf(half * 180f, 4f, 1f)
        wake()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        visible = windowVisibility == VISIBLE
        time = opening()
        startView()
        wake()
    }

    override fun onDetachedFromWindow() {
        attached = false
        rest()
        super.onDetachedFromWindow()
    }

    /** Fuori dall'app non si disegna niente: nessuno guarda, e il telefono scalderebbe lo stesso. */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        visible = visibility == VISIBLE
        if (visible) wake() else rest()
    }

    override fun doFrame(now: Long) {
        // Se la vista viene tolta durante questo stesso fotogramma, la rimozione arriva tardi: senza controllo il ciclo ripartirebbe da solo.
        if (released || !running) return
        Choreographer.getInstance().postFrameCallback(this)
        val a = actor ?: return
        if (loading) {
            files.asyncUpdateLoad()
            engine.flush()
            if (files.asyncGetLoadProgress() < 1f) return
            loading = false
            a.asset.releaseSourceData()
            prepare(a)
        }
        if (compiling > 0) return engine.flush()
        // Ogni comando mandato al motore senza poi disegnare resta in coda, e la coda piena fa cadere l'app.
        val target = swapChain
        if (wanted == null || target == null || !ui.isReadyToRender) return
        // Lo schermo può andare a 120 Hz, il robot no: sessanta fotogrammi quando lo si gira, trenta durante la sessione.
        val calm = thrifty && !turning && spin == 0f && goal == null
        if (now - lastDraw < (if (calm) SLOW_NS else FAST_NS) - SLACK_NS) return
        lastDraw = now
        val delta = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1e9f).coerceAtMost(0.1f)
        lastFrame = now
        val body = a.body
        val length = a.animator.getAnimationDuration(clip)
        val posed = hold && time == framing.pose
        if (hold) {
            // Verso la posa per la strada più corta, avanti o indietro, in mezzo secondo.
            val left = (framing.pose - time).IEEErem(length)
            time = if (abs(left) < 0.01f) framing.pose else (time + left * (1 - exp(-7f * delta)) + length) % length
        } else if (playing && wanted?.still != true) time = (time + delta * speed) % length
        wish?.let {
            // La vista si sceglie sulla posa d'arrivo, così camera e corpo si muovono insieme.
            pose(a, if (hold) framing.pose else time)
            body.refresh(it.keys.flatten().toSet())
            goal = seek(body, it)
            wish = null
        }
        val moved = move(delta)
        val lit = a.glow.step(delta)
        pose(a, time)
        if (marked.isNotEmpty()) body.refresh(marked.flatten().toSet())
        aim()
        mark(body, posed || !hold)
        val animated = if (hold) !posed else playing && wanted?.still != true
        if (animated || moved || lit || turning) pending = SETTLE
        if (renderer.beginFrame(target, now)) {
            renderer.render(view)
            renderer.endFrame()
            if (++drawn == TIDY) ambient.tidy()
            // Niente si muove e lo schermo mostra già tutto: ci si ferma finché qualcosa non cambia.
            if (ready && --pending <= 0) rest()
        } else engine.flush()
    }

    private fun pose(a: Actor, at: Float) {
        a.animator.applyAnimation(clip, at)
        a.animator.updateBoneMatrices()
    }

    /** Compila tutti i programmi grafici e solo dopo mette in scena il robot: farlo al primo fotogramma blocca la schermata. */
    private fun prepare(a: Actor) {
        val all = a.asset.instance.materialInstances.map { it.material }.distinctBy { it.nativeObject }
        compiling = all.size
        for (m in all) m.compile(Material.CompilerPriorityQueue.HIGH, VARIANTS, main) {
            if (--compiling == 0 && !released) scene.addEntities(a.asset.entities)
        }
    }

    /** Inerzia del dito e ritorno alla vista iniziale. Vero se la camera si è mossa. */
    private fun move(delta: Float): Boolean {
        val before = floatArrayOf(yaw, pitch, zoom, center[0], center[1], center[2])
        goal?.let { (y, p, z) ->
            val k = 1 - exp(-7f * delta)
            // Per la strada più corta, anche dopo molti giri.
            val turn = if (wanted?.still == true) y - yaw else (y - yaw).IEEErem(360f)
            yaw += turn * k
            pitch += (p - pitch) * k
            zoom += (z - zoom) * k
            for (i in 0..2) center[i] += (goalCenter[i] - center[i]) * k
            if (abs(turn) < 0.2f && abs(p - pitch) < 0.2f && abs(z - zoom) < 0.003f && (0..2).all { abs(goalCenter[it] - center[it]) < 0.003f }) goal = null
        }
        if (goal == null) close?.let { for (i in 0..2) center[i] += (it[i] - center[i]) * (1 - exp(-7f * delta)) }
        if (!turning && spin != 0f) {
            yaw += spin * delta
            spin *= exp(-4f * delta)
            if (abs(spin) < 2f) spin = 0f
        }
        val after = floatArrayOf(yaw, pitch, zoom, center[0], center[1], center[2])
        return goal != null || spin != 0f || before.indices.any { abs(before[it] - after[it]) > 1e-4f }
    }

    /** La parte di altezza che i comandi lasciano libera. */
    private fun free() = if (height > 0) (height - coveredTop - coveredBottom).coerceAtLeast(height / 3).toFloat() / height else 1f

    /** La distanza che inquadra tutto il movimento dell'esercizio, senza ingrandimento. */
    private fun reach(): Float = framing.reach(if (height > 0) width.toFloat() / height else 1f, free(), if (wanted?.still == true) 4f else Framing.PITCH)

    private fun aim() {
        // Metà della differenza fra i margini, in frazione dell'altezza intera.
        camera.setShift(0.0, if (height > 0) (coveredBottom - coveredTop) / 2.0 / height else 0.0)
        val distance = reach() * zoom
        val y = Math.toRadians(yaw.toDouble())
        val p = Math.toRadians(pitch.toDouble())
        val c = center
        eye[0] = (c[0] + distance * sin(y) * cos(p)).toFloat()
        eye[1] = (c[1] + distance * sin(p)).toFloat()
        eye[2] = (c[2] + distance * cos(y) * cos(p)).toFloat()
        camera.lookAt(
            eye[0].toDouble(), eye[1].toDouble(), eye[2].toDouble(),
            c[0].toDouble(), c[1].toDouble(), c[2].toDouble(), 0.0, 1.0, 0.0,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val still = wanted?.still == true
        wake()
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
            MotionEvent.ACTION_POINTER_UP -> {
                // Resta un dito solo, e può non essere il primo: si riparte da dove sta lui, altrimenti la vista fa un salto.
                val left = if (event.actionIndex == 0) 1 else 0
                velocity.clear()
                lastX = event.getX(left)
                lastY = event.getY(left)
                return true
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
        rest()
        released = true
        ui.detach()
        velocity.recycle()
        files.asyncCancelLoad()
        files.destroy()
        actor?.let { loader.destroyAsset(it.asset) }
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
        /** Fotogrammi disegnati dopo che tutto si è fermato: il primo può non arrivare allo schermo. */
        const val SETTLE = 4
        /** Dopo quanti fotogrammi la scheda grafica ha di sicuro finito di preparare la luce. */
        const val TIDY = 60
        const val FAST_NS = 16_666_667L
        const val SLOW_NS = 33_333_333L
        /** Lo schermo non batte mai esattamente al tempo giusto. */
        const val SLACK_NS = 6_000_000L
        /** Mezza altezza del primo piano su un muscolo, in metri. */
        const val CLOSE = 0.40f
        const val VARIANTS = Variant.DIRECTIONAL_LIGHTING or Variant.SHADOW_RECEIVER or Variant.SKINNING

        init { Utils.init() }
    }
}
