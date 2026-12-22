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
import com.pico.spatial.core.ecs.InteractableComponent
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


/**
 * 圣诞空间奇境 · 雪夜客厅（three.js 高质量场景 + Spatial Editor USDZ 打包）
 *
 * 场景：three.js 程序化纹理 + 有机几何（LatheGeometry 铃铛/噪声树冠）+ PBR 光照，
 * 经 GLB → Spatial Editor → USDZ，最终由 SDK Entity.load("asset://...") 加载——
 * 几何体与材质全部是"浇筑"级，不再是 SDK 基本体堆叠。
 *
 * 玩法（位置匹配交互）：
 *  - 寻铃铛：5 颗金铃铛（场景坐标确定），手势点击收集 → 飞上壁炉架 → 集齐放烟花
 *  - 拆礼物：桌上 5 个礼物盒，点击拆开 → 彩带粒子
 *  - 装饰圣诞树：篮子里的彩球点击 → 自动挂上最近的树挂点 → 挂满 12 颗顶星点亮
 *  - 雪球投掷：窗台雪球点击 → 飞向窗外雪人 → 爆雪
 */
private val BELL_SPOTS = listOf(
    Triple(-2.2f, 2.42f, -2.8f),
    Triple(-1.1f, 0.78f, -2.2f),
    Triple(3.6f, 2.62f, -2.35f),
    Triple(0.4f, 0.06f, -1.0f),
    Triple(-2.45f, 1.95f, -4.02f),
)
private val GIFT_SPOTS = listOf(
    Triple(0.16f, 0.10f, -1.2f),
    Triple(0.40f, 0.10f, -1.2f),
    Triple(0.64f, 0.10f, -1.2f),
    Triple(0.16f, 0.10f, -0.94f),
    Triple(0.64f, 0.10f, -0.94f),
)
private val ORN_SPOTS = listOf(
    Triple(-1.1f, 0.42f, -2.2f),
)
private val SNOWBALL_SPOTS = listOf(
    Triple(-1.5f, 0.28f, -3.8f),
)
private val TREE_HOOKS = List(12) { i ->
    val ang = i * 60f * kotlin.math.PI.toFloat() / 180f
    val ring = i / 4
    val r = 0.72f - ring * 0.16f
    Vector3(-2.2f + kotlin.math.cos(ang) * r, 0.62f + ring * 0.5f, -2.8f + kotlin.math.sin(ang) * r)
}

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
    var treeHung = 0
        private set
    var snowHits = 0
        private set
    var flameFlare = 0f

    private val collectedBells = mutableListOf<Entity>()
    private val openedGifts = mutableListOf<Entity>()
    private val confetti = mutableListOf<Triple<Entity, FloatArray, Float>>()
    
    private var fireworksT = -1f
    private var fireworks: List<Entity> = emptyList()
    private var starScale = 0.8f
    private var starEntity: Entity? = null
    private var built = false
    private var loadTries = 0

    fun isTappable(hit: Entity?): Boolean = true // 整个场景都可点，位置匹配决定动作

    fun build(c: SpatialViewContent, context: android.content.Context) {
        if (built) return
        content = c
        built = true
        loadAsync(context)
    }

    private fun loadAsync(context: android.content.Context) {
        Thread {
            try {
                val e = Entity.load("asset://models/scene.usdz")
                println("USDZ LOAD OK: entity=" + e)
                root = e
                // addEntity 必须主线程
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    content.addEntity(e)
                }
            } catch (t: Throwable) {
                loadTries++
                println("USDZ LOAD FAIL try=" + loadTries + ": " + t)
                if (loadTries < 3) {
                    try { Thread.sleep(800) } catch (_: InterruptedException) {}
                    loadAsync(context)
                }
            }
        }.start()
    }

    fun tapScreen() {
        // 模拟器兜底：没有命中信息时，按屏幕中心附近的世界点近似处理——
        // 真机走 detectSpatialTapGesture 的精确命中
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
        // 铃铛
        for ((i, spot) in BELL_SPOTS.withIndex()) {
            if (kotlin.math.abs(p.x - spot.first) < 0.35f &&
                kotlin.math.abs(p.y - spot.second) < 0.45f &&
                kotlin.math.abs(p.z - spot.third) < 0.45f
            ) {
                collectBell(i)
                return
            }
        }
        // 礼物
        for ((i, spot) in GIFT_SPOTS.withIndex()) {
            if (kotlin.math.abs(p.x - spot.first) < 0.3f &&
                kotlin.math.abs(p.y - spot.second) < 0.3f &&
                kotlin.math.abs(p.z - spot.third) < 0.3f
            ) {
                openGift(i)
                return
            }
        }
        // 雪球
        for (spot in SNOWBALL_SPOTS) {
            if (kotlin.math.abs(p.x - spot.first) < 0.35f &&
                kotlin.math.abs(p.y - spot.second) < 0.35f &&
                kotlin.math.abs(p.z - spot.third) < 0.35f
            ) {
                throwSnowball()
                return
            }
        }
        // 彩球（篮子里）→ 挂树
        if (kotlin.math.abs(p.x + 1.1f) < 0.5f && kotlin.math.abs(p.y - 0.42f) < 0.5f && kotlin.math.abs(p.z + 2.2f) < 0.5f) {
            hangOrnament()
            return
        }
        // 烛火
        if (kotlin.math.abs(p.x - 1.7f) < 0.4f && kotlin.math.abs(p.y - 0.68f) < 0.5f) {
            flameFlare = 1f
        }
    }

    private fun findEntityNear(x: Float, y: Float, z: Float, radius: Float): Entity? {
        root?.let { search(it, x, y, z, radius) }
        return null
    }

    private fun search(e: Entity, x: Float, y: Float, z: Float, r: Float): Entity? {
        val tc = e.components[TransformComponent::class.java] ?: return null
        val p = tc.position
        if (kotlin.math.abs(p.x - x) < r && kotlin.math.abs(p.y - y) < r && kotlin.math.abs(p.z - z) < r) return e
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
    }

    private fun openGift(i: Int) {
        val spot = GIFT_SPOTS[i]
        val gift = findEntityNear(spot.first, spot.second, spot.third, 0.25f) ?: return
        openedGifts.add(gift)
        giftsOpened++
        // 彩带粒子
        val p = spot
        for (k in 0..14) {
            val c = sph(
                content, 0.02f,
                pbr(if (k % 2 == 0) "#E8B4C8" else "#A8D8EA", 0.5f),
                p.first + (k % 7 - 3) * 0.05f, p.second + 0.1f + (k % 5) * 0.06f, p.third + (k % 3 - 1) * 0.05f)
            confetti.add(Triple(c, floatArrayOf(p.first + (k % 7 - 3) * 0.05f, p.second + 0.1f + (k % 5) * 0.06f, p.third + (k % 3 - 1) * 0.05f), 0f))
        }
        if (giftsOpened >= 5 && bellsCollected < 5) { /* 进度 */ }
    }

    private fun hangOrnament() {
        treeHung++
    }

    private fun throwSnowball() {
        snowHits++
    }

    private fun launchFireworks() {
        fireworksT = System.nanoTime() / 1e9f
        val cols = listOf("#FF6B81", "#FFD166", "#8FD694", "#7EC8E3", "#C792EA", "#FF9F68")
        fireworks = (0..5).flatMap { b ->
            (0..12).map { i ->
                sph(content, 0.05f, pbr(cols[b], 0.4f, emissive = cols[b]),
                    -3.5f + b * 1.4f, 3.2f, -7.5f)
            }
        }
    }

    fun animate(content: SpatialViewContent) {
        val t = System.nanoTime() / 1e9f

        // 铃铛：收集后飞到壁炉架并摆动
        collectedBells.forEachIndexed { i, b ->
            b.components[TransformComponent::class.java]?.let { tc ->
                val target = Vector3(3.2f + i * 0.22f, 2.58f, -2.35f)
                val p = tc.position
                tc.setPosition(Vector3(
                    p.x + (target.x - p.x) * 0.06f,
                    p.y + (target.y - p.y) * 0.06f,
                    p.z + (target.z - p.z) * 0.06f))
                tc.setEulerAngles(com.pico.spatial.core.math.EulerAngles(kotlin.math.sin(t * 2f + i) * 15f, 0f, 0f))
            }
        }
        if (collectedBells.size >= 5 && fireworksT < 0f) launchFireworks()

        // 礼物：拆开变扁
        openedGifts.forEach { g ->
            g.components[TransformComponent::class.java]?.let { tc ->
                tc.setScaleVector(Vector3(1.2f, 0.55f, 1.2f))
            }
        }

        // 彩带粒子
        val alive = mutableListOf<Triple<Entity, FloatArray, Float>>()
        for ((e, base, age) in confetti) {
            val ny = base[1] - age * 1.2f
            if (ny > 0.1f) {
                e.components[TransformComponent::class.java]?.setPosition(Vector3(base[0], ny, base[2]))
                alive.add(Triple(e, base, age + 0.016f))
            }
        }
        confetti.clear()
        confetti.addAll(alive)

        // 顶星：挂满 12 颗点亮（懒查找场景里的星）
        if (starEntity == null) {
            starEntity = findEntityNear(-2.2f, 2.24f, -2.8f, 0.35f)
        }
        val target = if (treeHung >= 12) 2.2f else 0.8f
        starScale += (target - starScale) * 0.05f
        starEntity?.components?.get(TransformComponent::class.java)?.setScaleVector(Vector3(starScale, starScale, starScale))

        // 烟花
        if (fireworksT > 0f) {
            val age = t - fireworksT
            if (age < 4f) {
                fireworks.forEachIndexed { idx, f ->
                    f.components[TransformComponent::class.java]?.let { tc ->
                        val burst = (age * 2f) % 1f
                        val ang = idx * 30f * kotlin.math.PI.toFloat() / 180f
                        val r = burst * 1.2f
                        val bx = -3.5f + (idx / 5) * 1.4f
                        tc.setPosition(Vector3(bx + kotlin.math.cos(ang) * r, 3.2f - burst * 1.5f, -7.5f + kotlin.math.sin(ang) * r))
                        tc.setScaleVector(Vector3(1f + burst * 2f, 1f + burst * 2f, 1f + burst * 2f))
                    }
                }
            }
        }

        flameFlare = kotlin.math.max(0f, flameFlare - 0.02f)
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
