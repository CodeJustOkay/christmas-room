package com.alma.christmasroom.content

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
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

/**
 * 圣诞空间奇境 · 雪夜之窗
 * 1:1 复刻 Apple Vision Pro 发布演示「Virtual Window」的空间体验：
 * 真实房间里出现一扇大窗，窗外是活的雪夜圣诞世界——
 * 远山、极光、月光、松林、亮灯小屋、雪原分层排布，
 * 各层以不同速度漂移产生自然视差，雪在窗内飘落，
 * 窗框与烛台可点击互动。全部程序化几何体。
 */
@Composable
fun HomeStage() {
    val sceneState = remember { SceneState() }
    val context = LocalContext.current

    // PICO SpatialView 的 update 回调由 Compose 重组驱动（非逐帧循环），
    // 用一个 Compose 状态时钟（tick）让 update 持续重跑，实现逐帧动画。
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            kotlinx.coroutines.delay(16)
        }
    }

    SpatialView(
        modifier = Modifier
            .pointerInput(Unit) {
                detectSpatialTapGesture(
                    context,
                    targetedToEntity = TargetEntity.any { hit -> sceneState.hitTest(hit) },
                ) { event ->
                    sceneState.onTap(event.targetEntity)
                }
            }
            .pointerInput(Unit) {
                // 常规触摸点击兜底（模拟器/触屏调试用；真机走空间手势）
                detectTapGestures(
                    onTap = { sceneState.tapPrimary() },
                    onDoubleTap = { sceneState.tapSecondary() },
                )
            },
        initial = { content, _ ->
            sceneState.build(content)
        },
        update = { content, _ ->
            sceneState.animate(content)
            tick // 读取 Compose 状态 → 重组时重跑本回调
        },
    )
}

// ---------------------------------------------------------------- 材质
private fun pbr(
    hex: String,
    roughness: Float = 0.8f,
    metallic: Float = 0f,
    emissive: String? = null,
): PhysicallyBasedMaterial =
    PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4.fromSRGBHex(hex))
        setRoughness(roughness)
        setMetallic(metallic)
        if (emissive != null) setEmissiveColor(Color4.fromSRGBHex(emissive))
    }

private fun box(
    content: SpatialViewContent,
    w: Float, h: Float, d: Float,
    mat: PhysicallyBasedMaterial,
    x: Float, y: Float, z: Float,
    name: String = "box",
): Entity {
    val e = ModelEntity(mesh = MeshResource.createBox(Vector3(w, h, d)), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    return e
}

private fun cyl(
    content: SpatialViewContent,
    h: Float, r: Float,
    mat: PhysicallyBasedMaterial,
    x: Float, y: Float, z: Float,
    name: String = "cyl",
): Entity {
    val e = ModelEntity(mesh = MeshResource.createCylinder(h, r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    return e
}

private fun sph(
    content: SpatialViewContent,
    r: Float,
    mat: PhysicallyBasedMaterial,
    x: Float, y: Float, z: Float,
    name: String = "sph",
): Entity {
    val e = ModelEntity(mesh = MeshResource.createSphere(r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    return e
}

private fun cone(
    content: SpatialViewContent,
    h: Float, r: Float,
    mat: PhysicallyBasedMaterial,
    x: Float, y: Float, z: Float,
    name: String = "cone",
): Entity {
    val e = ModelEntity(mesh = MeshResource.createCone(h, r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    return e
}

private fun pine(
    content: SpatialViewContent,
    x: Float, z: Float,
    h: Float,
    trunkMat: PhysicallyBasedMaterial,
    folMat: PhysicallyBasedMaterial,
): List<Entity> {
    fun t(mesh: () -> MeshResource, mat: PhysicallyBasedMaterial, px: Float, py: Float, pz: Float): Entity {
        val e = ModelEntity(mesh = mesh(), material = mat)
        content.addEntity(e)
        e.components[TransformComponent::class.java]?.setPosition(Vector3(px, py, pz))
        return e
    }
    return listOf(
        t({ MeshResource.createCylinder(h * 0.22f, 0.08f) }, trunkMat, x, -0.02f, z),
        t({ MeshResource.createCone(h * 0.55f, h * 0.20f) }, folMat, x, h * 0.30f, z),
        t({ MeshResource.createCone(h * 0.42f, h * 0.155f) }, folMat, x, h * 0.52f, z),
        t({ MeshResource.createCone(h * 0.30f, h * 0.11f) }, folMat, x, h * 0.68f, z),
    )
}

// ---------------------------------------------------------------- 场景
private class Layer(
    val members: List<Entity>,
    val depth: Float,     // 视差深度：越远漂移越慢
    val speed: Float,     // 漂移速度
    val phase: Float,     // 相位错开
)

private class Snowflake(
    val e: Entity,
    var y: Float,
    var speed: Float,
    var sway: Float,
    var phase: Float,
)

private class SceneState {
    private lateinit var content: SpatialViewContent

    private val layers = mutableListOf<Layer>()
    private val snow = mutableListOf<Snowflake>()
    private val stars = mutableListOf<Entity>()
    private val aurora = mutableListOf<Entity>()
    private val treeLights = mutableListOf<Entity>()
    private var moonGlow: Entity? = null
    private var flame: Entity? = null
    private var flameCore: Entity? = null
    private val cabinWindows = mutableListOf<Entity>()
    private val mountains = mutableListOf<Pair<Entity, Entity>>() // 山体 + 雪顶
    private val interactables = mutableMapOf<String, Entity>()

    private var auroraSurge = 0f   // 点击窗户后的极光增强
    private var flameSurge = 0f    // 点击烛台后的火苗增强
    private var built = false

    /** 命中测试：窗户框 / 烛台可点 */
    fun hitTest(hit: Entity?): Boolean {
        var c = hit
        while (c != null) {
            if (interactables.containsValue(c)) return true
            c = c.getParent()
        }
        return false
    }

    fun onTap(hit: Entity?) {
        var c = hit
        while (c != null) {
            when {
                interactables["windowFrame"]?.id == c.id -> auroraSurge = 1f
                interactables["candle"]?.id == c.id -> flameSurge = 1f
            }
            return
        }
    }

    // 模拟器调试通道：单击=窗户互动，双击=烛台互动
    fun tapPrimary() { auroraSurge = 1f }
    fun tapSecondary() { flameSurge = 1f }

    fun build(c: SpatialViewContent) {
        if (built) return
        content = c
        built = true

        // ---------------- 材质 ----------------
        val matFloor = pbr("#8A6A4A", roughness = 0.9f)
        val matWall = pbr("#3A2E26", roughness = 1f)
        val matCeil = pbr("#2E241C", roughness = 1f)
        val matWood = pbr("#7A5636", roughness = 0.7f)
        val matWoodDark = pbr("#5C3F26", roughness = 0.8f)
        val matRug = pbr("#A63D40", roughness = 1f)
        val matRugDark = pbr("#832E31", roughness = 1f)
        val matGlass = pbr("#0A1440", roughness = 0.15f, metallic = 0.1f, emissive = "#12205C")
        val matSnow = pbr("#F2F6FB", roughness = 0.85f)
        val matSnowDeep = pbr("#C9D6E6", roughness = 0.9f)
        val matPine = pbr("#1E5A34", roughness = 0.85f)
        val matPineDark = pbr("#174A2A", roughness = 0.85f)
        val matTrunk = pbr("#5C4033", roughness = 0.9f)
        val matMoon = pbr("#FBF6E3", roughness = 0.4f, emissive = "#F3E9C0")
        val matMoonGlow = pbr("#FFF8DC", roughness = 0.5f, emissive = "#FFF2C0")
        val matStar = pbr("#FFFFFF", roughness = 0.3f, emissive = "#FFFFFF")
        val matAurora = pbr("#3DF0B0", roughness = 0.4f, emissive = "#2BE89E")
        val matAurora2 = pbr("#7AC8FF", roughness = 0.4f, emissive = "#5FB6FF")
        val matAurora3 = pbr("#C58CFF", roughness = 0.4f, emissive = "#B07CFF")
        val matMountain = pbr("#3E4A63", roughness = 1f)
        val matMountainSnow = pbr("#E9F0F8", roughness = 0.95f)
        val matCabin = pbr("#6E4A32", roughness = 0.85f)
        val matCabinRoof = pbr("#4E3222", roughness = 0.9f)
        val matCabinWin = pbr("#FFD98A", roughness = 0.3f, emissive = "#FFC35C")
        val matChimney = pbr("#7A5040", roughness = 0.9f)
        val matFlame = pbr("#FFB84D", roughness = 0.3f, emissive = "#FF9B2E")
        val matFlameCore = pbr("#FFF3C4", roughness = 0.3f, emissive = "#FFE9A8")
        val matOrnament = pbr("#E8B93C", roughness = 0.25f, metallic = 0.7f, emissive = "#FFD75E")
        val matFence = pbr("#8A6A4A", roughness = 0.8f)
        val matBerry = pbr("#D63B45", roughness = 0.5f, emissive = "#A02030")

        // ---------------- 房间（暖色小客厅） ----------------
        box(content, 10f, 0.3f, 10f, matFloor, 0f, -0.65f, 0f, "floor")
        box(content, 10f, 4.5f, 0.3f, matWall, 0f, 1.5f, -4.2f, "backWall")
        box(content, 0.3f, 4.5f, 10f, matWall, -4.2f, 1.5f, 0f, "wallL")
        box(content, 0.3f, 4.5f, 10f, matWall, 4.2f, 1.5f, 0f, "wallR")
        box(content, 10f, 0.3f, 10f, matCeil, 0f, 3.3f, 0f, "ceiling")
        sph(content, 1.4f, pbr("#FFE9B8", roughness = 0.6f, emissive = "#FFD98A"), 0f, 3.12f, -1.2f, "lampGlow")

        // 地毯（双层圆）
        cyl(content, 0.04f, 2.1f, matRug, 0f, -0.42f, -2.2f, "rug")
        cyl(content, 0.045f, 1.5f, matRugDark, 0f, -0.415f, -2.2f, "rugInner")

        // ---------------- 窗（矩形木框 + 窗台） ----------------
        box(content, 2.4f, 2.0f, 0.06f, matGlass, 0f, 1.05f, -3.98f, "glass")
        val frame = box(content, 2.56f, 0.16f, 0.16f, matWood, 0f, 2.13f, -3.92f, "windowFrame")
        frame.components.set(InteractableComponent())
        interactables["windowFrame"] = frame
        box(content, 2.56f, 0.16f, 0.16f, matWood, 0f, -0.03f, -3.92f, "frameBottom")
        box(content, 0.16f, 2.0f, 0.16f, matWood, -1.2f, 1.05f, -3.92f, "frameL")
        box(content, 0.16f, 2.0f, 0.16f, matWood, 1.2f, 1.05f, -3.92f, "frameR")
        box(content, 0.08f, 2.0f, 0.14f, matWoodDark, 0f, 1.05f, -3.94f, "mullionV")
        box(content, 2.4f, 0.06f, 0.14f, matWoodDark, 0f, 1.05f, -3.94f, "mullionH")
        box(content, 2.8f, 0.12f, 0.34f, matWood, 0f, -0.14f, -3.86f, "sill")
        // 窗台小圣诞红
        cyl(content, 0.16f, 0.14f, matTrunk, -0.95f, -0.02f, -3.78f, "pot")
        cone(content, 0.30f, 0.36f, matPine, -0.95f, 0.14f, -3.78f, "bush")
        sph(content, 0.07f, matBerry, -0.95f, 0.30f, -3.78f, "berry")
        // 窗旁圣诞袜
        for (i in 0..1) {
            val sx = -1.95f + i * 0.42f
            box(content, 0.22f, 0.34f, 0.08f, pbr("#C0392B", roughness = 0.9f), sx, 1.62f, -4.02f, "stocking")
            box(content, 0.26f, 0.08f, 0.10f, pbr("#F2F2F2", roughness = 0.9f), sx, 1.80f, -4.02f, "cuff")
        }

        // ---------------- 窗外世界（分层视差） ----------------
        // L0 天空
        val skyFar = box(content, 14f, 6.5f, 0.1f, pbr("#0A1230", roughness = 1f), 0f, 2.6f, -8.2f, "skyFar")
        val skyNear = box(content, 14f, 5.2f, 0.1f, pbr("#14264F", roughness = 1f), 0f, 1.35f, -7.4f, "skyNear")
        layers += Layer(listOf(skyFar, skyNear), 8.0f, 0.10f, 0f)

        // 星星
        for (i in 0..21) {
            val sx = -5.5f + kotlin.random.Random.nextFloat() * 11f
            val sy = 2.2f + kotlin.random.Random.nextFloat() * 3.2f
            val sz = -7.0f - kotlin.random.Random.nextFloat() * 1.6f
            stars.add(sph(content, 0.03f + kotlin.random.Random.nextFloat() * 0.03f, matStar, sx, sy, sz, "star")) }
        // 月亮 + 光晕
        sph(content, 0.55f, matMoon, -1.6f, 2.75f, -6.8f, "moon")
        moonGlow = sph(content, 0.95f, matMoonGlow, -1.6f, 2.75f, -6.85f, "moonGlow")

        // 极光（三条发光带）
        for (i in 0..2) {
            val col = listOf(matAurora, matAurora2, matAurora3)[i]
            aurora.add(box(content, 5.5f, 0.55f, 0.06f, col, (i - 1) * 1.2f, 2.9f + i * 0.28f, -5.2f - i * 0.5f, "aurora${i}")) }
        val auroraMembers = aurora.toList()
        layers += Layer(auroraMembers, 5.2f, 0.12f, 3.1f)

        // L1 雪山
        for (i in 0..3) {
            val mx = -4.5f + i * 3.0f
            val mh = 1.4f + kotlin.random.Random.nextFloat() * 0.9f
            val body = cone(content, mh, 1.9f + kotlin.random.Random.nextFloat() * 0.8f, matMountain, mx, -0.1f + mh / 2, -5.6f, "mtn${i}")
            val cap = cone(content, mh * 0.38f, 0.62f, matMountainSnow, mx, -0.1f + mh * 0.72f, -5.56f, "mtnSnow${i}")
            mountains.add(Pair(body, cap))
        }
        val mtnMembers = mountains.flatMap { listOf(it.first, it.second) }
        layers += Layer(mtnMembers, 5.6f, 0.22f, 0.9f)

        // L2 松林（三行深度）
        val forestMembers = mutableListOf<Entity>()
        for (row in 0..2) {
            val z = -4.55f + row * 0.42f
            val scale = 1f - row * 0.22f
            for (i in 0..7) {
                val x = -4.2f + i * 1.22f + (if (row % 2 == 1) 0.6f else 0f)
                val h = (1.5f + kotlin.random.Random.nextFloat() * 0.7f) * scale
                forestMembers += pine(content, x, z, h, matTrunk, if (row == 2) matPineDark else matPine)
            }
        }
        layers += Layer(forestMembers, 4.55f, 0.42f, 2.3f)

        // 亮灯小屋
        val winL = box(content, 0.32f, 0.42f, 0.06f, matCabinWin, 1.62f, 0.62f, -3.68f, "winL")
        val winR = box(content, 0.32f, 0.42f, 0.06f, matCabinWin, 2.28f, 0.62f, -3.68f, "winR")
        val winD = box(content, 0.5f, 0.5f, 0.5f, matCabinWin, 1.95f, 0.35f, -3.68f, "winDoor")
        val cabinWall = box(content, 1.5f, 1.15f, 1.3f, matCabin, 1.95f, 0.58f, -4.35f, "cabinWall")
        cone(content, 0.85f, 1.35f, matCabinRoof, 1.95f, 1.62f, -4.35f, "cabinRoof")
        box(content, 0.28f, 0.55f, 0.28f, matChimney, 2.42f, 1.55f, -4.6f, "chimney")
        cabinWindows += listOf(winL, winR, winD)
        layers += Layer(listOf(winL, winR, winD, cabinWall), 4.35f, 0.5f, 1.1f)

        // 小屋外小圣诞树（带闪烁彩灯）
        val treeMembers = mutableListOf<Entity>()
        treeMembers += pine(content, -1.15f, -3.95f, 1.5f, matTrunk, matPine)
        for (i in 0..7) {
            val ang = (i * (kotlin.math.PI * 2 / 8)).toFloat()
            val r = 0.22f
            val light = sph(content, 0.045f, matOrnament,
                -1.15f + kotlin.math.cos(ang) * r, 0.35f + i * 0.13f, -3.95f + kotlin.math.sin(ang) * r * 0.5f, "treeLight${i}")
            treeLights.add(light)
            treeMembers.add(light)
        }
        layers += Layer(treeMembers, 3.95f, 0.62f, 4.2f)

        // L3 雪原（近）
        val snowMembers = mutableListOf<Entity>()
        snowMembers += box(content, 12f, 0.5f, 2.6f, matSnow, 0f, -0.62f, -3.45f, "snowGround")
        snowMembers += box(content, 12f, 0.18f, 0.8f, matSnowDeep, 0f, -0.38f, -3.05f, "snowRidge")
        for (i in 0..5) {
            snowMembers += sph(content, 0.22f + kotlin.random.Random.nextFloat() * 0.15f, matSnow, -4.5f + i * 1.8f, -0.42f, -3.3f + kotlin.random.Random.nextFloat() * 0.4f, "drift${i}") }
        for (i in 0..4) {
            snowMembers += box(content, 0.07f, 0.55f, 0.07f, matFence, -2.6f + i * 0.55f, -0.12f, -2.95f, "fence${i}") }
        snowMembers += box(content, 2.4f, 0.06f, 0.06f, matFence, -0.52f, 0.12f, -2.95f, "railH")
        snowMembers += box(content, 2.4f, 0.06f, 0.06f, matFence, -0.52f, -0.12f, -2.95f, "railL")
        layers += Layer(snowMembers, 3.45f, 0.85f, 0.4f)

        // 窗内飘雪
        for (i in 0..46) {
            val e = sph(content, 0.018f + kotlin.random.Random.nextFloat() * 0.022f, matSnow,
                -1.7f + kotlin.random.Random.nextFloat() * 3.4f, 2.3f - kotlin.random.Random.nextFloat() * 3.6f, -3.6f - kotlin.random.Random.nextFloat() * 2.8f, "snow")
            snow += Snowflake(e, 2.3f - kotlin.random.Random.nextFloat() * 3.6f,
                0.35f + kotlin.random.Random.nextFloat() * 0.5f, 0.25f + kotlin.random.Random.nextFloat() * 0.4f, kotlin.random.Random.nextFloat() * 6.28f) }

        // ---------------- 室内：小桌 + 烛台 ----------------
        cyl(content, 0.7f, 0.35f, matWood, 2.6f, 0.02f, -2.4f, "table")
        cyl(content, 0.06f, 0.5f, matWoodDark, 2.6f, 0.32f, -2.4f, "candlestick")
        val candle = cyl(content, 0.07f, 0.14f, pbr("#F5EFE0", roughness = 0.8f), 2.6f, 0.62f, -2.4f, "candle")
        candle.components.set(InteractableComponent())
        interactables["candle"] = candle
        flame = sph(content, 0.055f, matFlame, 2.6f, 0.79f, -2.4f, "flame")
        flameCore = sph(content, 0.028f, matFlameCore, 2.6f, 0.80f, -2.4f, "flameCore")
    }

    fun animate(content: SpatialViewContent) {
        val t = System.nanoTime() / 1e9f

        // 分层视差漂移（近快远慢）
        for (layer in layers) {
            val dx = kotlin.math.sin(t * layer.speed + layer.phase) * 0.55f / layer.depth
            val dy = kotlin.math.cos(t * layer.speed * 0.7f + layer.phase) * 0.12f / layer.depth
            for (m in layer.members) {
                val p = m.components[TransformComponent::class.java]?.position ?: Vector3(0f, 0f, 0f)
                m.components[TransformComponent::class.java]?.setPosition(Vector3(
                    p.x + dx * layer.depth / 4f,
                    p.y + dy * layer.depth / 4f,
                    p.z))
            }
        }

        // 极光：呼吸 + 点击增强
        val surge = auroraSurge
        for (i in 0..2) {
            val band = aurora.getOrNull(i) ?: continue
            val pulse = 0.75f + kotlin.math.sin(t * 0.6f + i * 1.3f) * 0.25f + surge * (0.5f + kotlin.math.sin(t * 3f + i) * 0.3f)
            band.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, pulse * (1f + surge * 0.4f), 1f))
            val p = band.components[TransformComponent::class.java]?.position ?: Vector3(0f, 0f, 0f)
            band.components[TransformComponent::class.java]?.setPosition(Vector3(p.x, p.y + kotlin.math.sin(t * 0.4f + i * 2f) * 0.1f + surge * 0.15f, p.z))
        }
        auroraSurge = kotlin.math.max(0f, auroraSurge - 0.012f)

        // 月亮光晕呼吸
        moonGlow?.components?.get(TransformComponent::class.java)?.let {
            val s = 1f + kotlin.math.sin(t * 0.5f) * 0.05f
            it.setScaleVector(Vector3(s, s, s))
        }

        // 星星闪烁
        for (i in 0..21) {
            val s = stars.getOrNull(i) ?: continue
            val tw = 0.75f + kotlin.math.sin(t * (1.2f + (i % 5) * 0.4f) + i) * 0.35f
            s.components[TransformComponent::class.java]?.setScaleVector(Vector3(tw, tw, tw))
        }

        // 小屋窗户灯火呼吸
        for (w in cabinWindows) {
            val glow = 0.8f + kotlin.math.sin(t * 0.8f + w.id % 7) * 0.2f
            w.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, glow * 0.9f + 0.1f, 1f))
        }

        // 圣诞树彩灯轮闪
        for (i in 0..7) {
            val light = treeLights.getOrNull(i) ?: continue
            val on = kotlin.math.sin(t * 2.2f - i * 0.9f)
            val s = if (on > 0.2f) 1.4f else 0.6f
            light.components[TransformComponent::class.java]?.setScaleVector(Vector3(s, s, s))
        }

        // 烛火：摇曳 + 点击增强
        val fs = flameSurge
        flame?.components?.get(TransformComponent::class.java)?.let {
            val flick = 0.9f + kotlin.math.sin(t * 9f) * 0.12f + kotlin.math.sin(t * 23f) * 0.06f + fs * 0.5f
            it.setScaleVector(Vector3(flick, flick * (1f + kotlin.math.sin(t * 7f) * 0.15f), flick))
            val p = it.position
            it.setPosition(Vector3(p.x + kotlin.math.sin(t * 11f) * 0.008f, p.y, p.z + kotlin.math.cos(t * 9f) * 0.008f))
        }
        flameCore?.components?.get(TransformComponent::class.java)?.let {
            val s = 0.9f + kotlin.math.sin(t * 13f) * 0.1f + fs * 0.4f
            it.setScaleVector(Vector3(s, s, s))
        }
        flameSurge = kotlin.math.max(0f, flameSurge - 0.015f)

        // 飘雪
        for (f in snow) {
            f.y -= f.speed * 0.016f
            if (f.y < -2.6f) {
                f.y = 2.3f
            }
            val p = f.e.components[TransformComponent::class.java]?.position ?: Vector3(0f, 0f, 0f)
            f.e.components[TransformComponent::class.java]?.setPosition(Vector3(
                p.x + kotlin.math.sin(t * f.sway + f.phase) * 0.004f,
                f.y,
                p.z))
        }
    }
}
