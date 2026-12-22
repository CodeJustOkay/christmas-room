package com.alma.christmasroom.content

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 圣诞空间奇境 v7 · MR 魔法层
 * 真实房间当舞台（StageStyle.Mixed 透传），three.js 级圣诞魔法叠层：
 * 纹理圣诞树 + 发光拱门 + 壁炉 + 礼物堆 + 5 金铃铛 + 圣诞老人飞入 + 飘雪
 */
private val BELL_SPOTS = listOf(
    Triple(-1.6f, 5.4f, -2.2f),
    Triple(0.85f, 2.5f, -1.6f),
    Triple(2.1f, 1.35f, -2.3f),
    Triple(-2.0f, 0.45f, -2.0f),
    Triple(1.2f, 2.0f, -3.9f),
)
private val GIFT_SPOTS = listOf(
    Triple(-2.0f, 0.2f, -2.0f),
    Triple(-1.6f, 0.2f, -2.4f),
    Triple(-1.2f, 0.2f, -1.9f),
    Triple(-1.8f, 0.2f, -1.7f),
    Triple(-1.4f, 0.55f, -2.1f),
    Triple(-1.1f, 0.2f, -2.5f),
)

@Composable
fun HomeStage() {
    val sceneState = remember { SceneState() }
    val context = LocalContext.current

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(16)
        }
    }

    SpatialView(
        modifier = Modifier
            .pointerInput(Unit) {
                detectSpatialTapGesture(
                    context,
                    targetedToEntity = TargetEntity.any { hit -> sceneState.isTappable(hit) },
                ) { event -> sceneState.onTap(event.targetEntity) }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { sceneState.tapScreen() },
                    onDoubleTap = { sceneState.flameFlare = 1f },
                )
            },
        initial = { content, _ ->
            sceneState.build(content, context)
        },
        update = { content, _ ->
            sceneState.animate(content)
            tick
        },
    )
}

private class SceneState {
    private lateinit var content: SpatialViewContent
    private var root: Entity? = null

    var bellsCollected = 0
        private set
    var giftsOpened = 0
        private set
    var flameFlare = 0f

    private val collectedBells = mutableListOf<Entity>()
    private val openedGifts = mutableListOf<Entity>()
    private var santa: Entity? = null
    private var santaT = -1f
    private var built = false
    private var loadTries = 0
    private var bgm: android.media.MediaPlayer? = null
    private var testStep = 0

    private val SANTA_START = Vector3(0f, 2.5f, -6.5f)
    private val SANTA_END = Vector3(-1.6f, 0.3f, -2.8f)

    fun isTappable(hit: Entity?): Boolean = true

    fun build(c: SpatialViewContent, context: android.content.Context) {
        if (built) return
        content = c
        built = true
        // 背景音乐循环
        try {
            val af = context.assets.openFd("bgm_song1.mp3")
            bgm = android.media.MediaPlayer().apply {
                setDataSource(af.fileDescriptor, af.startOffset, af.length)
                setVolume(0.35f, 0.35f)
                isLooping = true
                prepare()
                start()
                println("BGM started")
            }
        } catch (t: Throwable) {
            println("BGM FAIL: " + t)
        }
        loadAsync(context)
    }

    private fun loadAsync(context: android.content.Context) {
        Thread {
            try {
                val e = Entity.load("asset://models/mc.glb")
                println("MC LOAD OK: entity=" + e)
                root = e
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    content.addEntity(e)
                    // 圣诞老人：远处高空 → 飞入
                    santa = findEntityNear(0f, 0.5f, -6.5f, 1.5f)
                    santaT = System.nanoTime() / 1e9f
                }
            } catch (t: Throwable) {
                loadTries++
                println("MC LOAD FAIL try=" + loadTries + ": " + t)
                if (loadTries < 3) {
                    try { Thread.sleep(800) } catch (_: InterruptedException) {}
                    loadAsync(context)
                }
            }
        }.start()
    }

    fun tapScreen() {
        // 模拟器试玩通道：屏幕点击轮流触发交互（真机走 detectSpatialTapGesture）
        testStep++
        when (testStep % 4) {
            1 -> { collectBell(0); println("TEST: bell collected=" + bellsCollected) }
            2 -> { collectBell(1); println("TEST: bell collected=" + bellsCollected) }
            3 -> { openGift(0); println("TEST: gift opened=" + giftsOpened) }
            else -> { flameFlare = 1f; println("TEST: flame flare") }
        }
    }

    fun onTap(hit: Entity?) {
        val p = hit?.let {
            var c: Entity? = it
            while (c != null) {
                val tc = c.components[TransformComponent::class.java] ?: return@let null
                val pos = tc.position
                return@let Vector3(pos.x, pos.y, pos.z)
            }
            null
        } ?: return
        for ((i, spot) in BELL_SPOTS.withIndex()) {
            if (abs(p.x - spot.first) < 0.35f && abs(p.y - spot.second) < 0.45f && abs(p.z - spot.third) < 0.45f) {
                collectBell(i)
                return
            }
        }
        for ((i, spot) in GIFT_SPOTS.withIndex()) {
            if (abs(p.x - spot.first) < 0.28f && abs(p.y - spot.second) < 0.3f && abs(p.z - spot.third) < 0.28f) {
                openGift(i)
                return
            }
        }
        // 烛火/壁炉区域
        if (abs(p.x - 2.1f) < 0.45f && abs(p.y - 0.42f) < 0.5f) {
            flameFlare = 1f
        }
    }

    private fun findEntityNear(x: Float, y: Float, z: Float, r: Float): Entity? {
        return root?.let { search(it, x, y, z, r) }
    }

    private fun search(e: Entity, x: Float, y: Float, z: Float, r: Float): Entity? {
        val tc = e.components[TransformComponent::class.java] ?: return null
        val p = tc.position
        if (abs(p.x - x) < r && abs(p.y - y) < r && abs(p.z - z) < r) return e
        for (child in e.getChildren()) {
            val found = search(child, x, y, z, r)
            if (found != null) return found
        }
        return null
    }

    private fun collectBell(i: Int) {
        val spot = BELL_SPOTS[i]
        val bell = findEntityNear(spot.first, spot.second, spot.third, 0.3f) ?: return
        collectedBells.add(bell)
        bellsCollected++
        if (bellsCollected >= 5) {
            // 集齐：圣诞老人降落在树旁送礼
            santaT = System.nanoTime() / 1e9f
        }
    }

    private fun openGift(i: Int) {
        val spot = GIFT_SPOTS[i]
        val gift = findEntityNear(spot.first, spot.second, spot.third, 0.25f) ?: return
        openedGifts.add(gift)
        giftsOpened++
    }

    fun animate(content: SpatialViewContent) {
        val t = System.nanoTime() / 1e9f

        // 圣诞老人飞入：5 秒从远处俯冲到树旁，之后悬浮摆动
        santa?.components?.get(TransformComponent::class.java)?.let { tc ->
            val age = t - santaT
            if (age < 5f) {
                val k = min(1f, age / 5f)
                val ease = 1 - (1 - k) * (1 - k) * (1 - k)
                tc.setPosition(Vector3(
                    SANTA_START.x + (SANTA_END.x - SANTA_START.x) * ease,
                    SANTA_START.y + (SANTA_END.y - SANTA_START.y) * ease - sin(k * 3.14f) * 0.5f,
                    SANTA_START.z + (SANTA_END.z - SANTA_START.z) * ease,
                ))
                tc.setEulerAngles(com.pico.spatial.core.math.EulerAngles(-0.25f + (0.1f - 0.1f) * k, 0f, 0f))
            } else {
                tc.setPosition(Vector3(
                    SANTA_END.x + sin(t * 1.2f) * 0.08f,
                    SANTA_END.y + sin(t * 1.6f) * 0.05f,
                    SANTA_END.z + cos(t * 1.2f) * 0.08f,
                ))
            }
        }

        // 铃铛：收集后飞向壁炉架并摆动
        collectedBells.forEachIndexed { i, b ->
            b.components[TransformComponent::class.java]?.let { tc ->
                val target = Vector3(1.75f + i * 0.24f, 1.2f, -2.3f)
                val p = tc.position
                tc.setPosition(Vector3(
                    p.x + (target.x - p.x) * 0.06f,
                    p.y + (target.y - p.y) * 0.06f,
                    p.z + (target.z - p.z) * 0.06f))
                tc.setEulerAngles(com.pico.spatial.core.math.EulerAngles(sin(t * 2f + i) * 15f, 0f, 0f))
            }
        }

        // 礼物：拆开变扁
        openedGifts.forEach { g ->
            g.components[TransformComponent::class.java]?.let { tc ->
                tc.setScaleVector(Vector3(1.25f, 0.55f, 1.25f))
            }
        }

        flameFlare = max(0f, flameFlare - 0.02f)
    }
}

private fun pbr(
    hex: String,
    roughness: Float = 0.8f,
    metallic: Float = 0f,
    emissive: String? = null,
    blending: BlendingMode = BlendingMode.OPAQUE,
): PhysicallyBasedMaterial =
    PhysicallyBasedMaterial.create(blending).apply {
        setBaseColor(Color4.fromSRGBHex(hex))
        setRoughness(roughness)
        setMetallic(metallic)
        if (emissive != null) setEmissiveColor(Color4.fromSRGBHex(emissive))
    }

private fun sph(
    content: SpatialViewContent, r: Float, mat: PhysicallyBasedMaterial,
    x: Float, y: Float, z: Float,
): Entity {
    val e = com.pico.spatial.core.ecs.ModelEntity(
        mesh = MeshResource.createSphere(r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    return e
}
