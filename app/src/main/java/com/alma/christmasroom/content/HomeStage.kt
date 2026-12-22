package com.alma.christmasroom.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

/**
 * 圣诞空间奇境 · 雪夜客厅（对标《掉进客厅的兔子洞》精品水准）
 *
 * 玩法（全部用手做）：
 *  1. 寻铃铛：5 颗金铃铛藏在房间各处，手势点击收集 → 窗外烟花
 *  2. 拆礼物：桌上 5 个礼物盒，拖向自己拆开（盒盖掀开+礼物弹出+彩带粒子）
 *  3. 装饰圣诞树：12 颗彩球拖到树上挂点吸附 → 挂满树灯全亮+星星点亮
 *  4. 雪球投掷：窗台雪球拖拽抛出，命中窗外雪人 → 爆雪计分
 *  5. 环境：拉窗帘、点烛火
 *
 * 质感：AI 写实雪夜全景（窗外）+ 程序化木纹/壁纸纹理 + 体积月光 + 雪花贴图 + 彩灯闪烁。
 */
@Composable
fun HomeStage() {
    val sceneState = remember { SceneState() }
    val context = LocalContext.current

    // Compose 状态时钟：SpatialView update 由重组驱动，需要 tick 逐帧动画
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
                detectSpatialDragGesture(
                    context,
                    TargetEntity.any { hit -> sceneState.isDraggable(hit) },
                    onDrag = { dv -> sceneState.onDrag(dv.dragAmount) },
                    onDragStart = { offset, dv -> sceneState.onDragStart(dv.targetEntity) },
                    onDragEnd = { dv -> sceneState.onDragEnd() },
                )
            }
            .pointerInput(Unit) {
                detectSpatialTapGesture(
                    context,
                    targetedToEntity = TargetEntity.any { hit -> sceneState.isTappable(hit) },
                ) { event -> sceneState.onTap(event.targetEntity) }
            }
            .pointerInput(Unit) {
                // 模拟器/触屏兜底：单击=互动，双击=烛火
                detectTapGestures(
                    onTap = { sceneState.tapPrimary() },
                    onDoubleTap = { sceneState.tapSecondary() },
                )
            },
        initial = { content, _ -> sceneState.build(content, context) },
        update = { content, _ ->
            sceneState.animate(content)
            tick
        },
    )
}

// ---------------------------------------------------------------- 纹理（assets PNG，运行时 Canvas 纹理上传会失败）
private object Tex {
    private fun load(context: android.content.Context, name: String): Bitmap? =
        try {
            context.assets.open(name).use { android.graphics.BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }

    fun panorama(context: android.content.Context): Bitmap =
        load(context, "snowy_night.png") ?: Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRect(0f, 0f, 1024f, 512f, Paint().apply { color = 0xFF0B1738.toInt() })
        }

    fun woodFloor(context: android.content.Context): Bitmap =
        load(context, "wood.png") ?: Bitmap.createBitmap(16, 16, Bitmap.Config.RGB_565).apply { setPixel(0, 0, 0xFF8A6A4A.toInt()) }

    fun wallpaper(context: android.content.Context): Bitmap =
        load(context, "wall.png") ?: Bitmap.createBitmap(16, 16, Bitmap.Config.RGB_565).apply { setPixel(0, 0, 0xFF4A3A2C.toInt()) }

    fun foliage(context: android.content.Context): Bitmap =
        load(context, "foliage.png") ?: Bitmap.createBitmap(16, 16, Bitmap.Config.RGB_565).apply { setPixel(0, 0, 0xFF1B4D2E.toInt()) }

    fun snowflake(context: android.content.Context): Bitmap =
        load(context, "snowflake.png") ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, 0xCCFFFFFF.toInt()) }

    fun glow(context: android.content.Context): Bitmap =
        load(context, "glow.png") ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, 0xFFFFFFFF.toInt()) }
}
// ---------------------------------------------------------------- 材质工具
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

private fun texMat(bmp: Bitmap, hex: String, roughness: Float = 0.85f,
                   emissiveHex: String? = null, blending: BlendingMode = BlendingMode.OPAQUE,
                   opacity: Float = 1f): PhysicallyBasedMaterial {
    val m = PhysicallyBasedMaterial.create(blending).apply {
        setBaseColor(Color4.fromSRGBHex(hex))
        setRoughness(roughness)
        setOpacity(opacity)
    }
    return try {
        val t = TextureResource.create(bmp)
        m.setBaseColorTexture(t)
        if (emissiveHex != null) {
            m.setEmissiveColor(Color4.fromSRGBHex(emissiveHex))
            m.setEmissiveTexture(t)
        }
        m
    } catch (_: Exception) {
        pbr(hex, roughness, emissive = emissiveHex, blending = blending)
    }
}

private fun box(content: SpatialViewContent, w: Float, h: Float, d: Float, mat: PhysicallyBasedMaterial,
                x: Float, y: Float, z: Float, name: String = "box"): Entity {
    val e = ModelEntity(mesh = MeshResource.createBox(Vector3(w, h, d)), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    e.setName(name)
    return e
}

private fun cyl(content: SpatialViewContent, h: Float, r: Float, mat: PhysicallyBasedMaterial,
                x: Float, y: Float, z: Float, name: String = "cyl"): Entity {
    val e = ModelEntity(mesh = MeshResource.createCylinder(h, r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    e.setName(name)
    return e
}

private fun sph(content: SpatialViewContent, r: Float, mat: PhysicallyBasedMaterial,
                x: Float, y: Float, z: Float, name: String = "sph"): Entity {
    val e = ModelEntity(mesh = MeshResource.createSphere(r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    e.setName(name)
    return e
}

private fun cone(content: SpatialViewContent, h: Float, r: Float, mat: PhysicallyBasedMaterial,
                 x: Float, y: Float, z: Float, name: String = "cone"): Entity {
    val e = ModelEntity(mesh = MeshResource.createCone(h, r), material = mat)
    content.addEntity(e)
    e.components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
    e.setName(name)
    return e
}

// ---------------------------------------------------------------- 场景对象
private class Bell(val e: Entity, var collected: Boolean = false)
private class Gift(val box: Entity, val lid: Entity, var opened: Boolean = false, val color: String)
private class Ornament(val e: Entity, var hung: Boolean = false, val color: String)
private class Snowball(val e: Entity, var thrown: Boolean = false)

private class SceneState {
    private lateinit var content: SpatialViewContent

    var bellsCollected = 0
        private set
    var giftsOpened = 0
        private set
    var treeHung = 0
        private set
    var snowHits = 0
        private set

    private val bells = mutableListOf<Bell>()
    private val gifts = mutableListOf<Gift>()
    private val ornaments = mutableListOf<Ornament>()
    private val snowballs = mutableListOf<Snowball>()
    private val treeHooks = mutableListOf<Vector3>()
    private val flakes = mutableListOf<Pair<Entity, FloatArray>>()
    private val confetti = mutableListOf<Triple<Entity, FloatArray, Float>>()
    private var flame: Entity? = null
    private var curtainL: Entity? = null
    private var curtainR: Entity? = null
    private var curtainOpen = 0f
    private var fireworks: List<Entity> = emptyList()
    private var fireworksT = -1f
    private var treeLightsOn = false
    private var starOn = false
    private var dragging: Entity? = null
    private var dragKind = ""
    private var treeLights: List<Entity> = emptyList()
    private var treeStar: Entity? = null
    private var starScale = 0.8f

    private var built = false

    fun isDraggable(hit: Entity?): Boolean {
        var c = hit
        while (c != null) {
            val n = c.getName()
            if (n.startsWith("gift") || n.startsWith("orn") || n.startsWith("snowball")) return true
            c = c.getParent()
        }
        return false
    }

    fun isTappable(hit: Entity?): Boolean {
        var c = hit
        while (c != null) {
            val n = c.getName()
            if (n.startsWith("bell") || n.startsWith("gift") || n.startsWith("orn") ||
                n.startsWith("snowball") || n == "flame" || n == "curtainL" || n == "curtainR") return true
            c = c.getParent()
        }
        return false
    }

    fun onTap(hit: Entity?) {
        var c = hit
        while (c != null) {
            val n = c.getName()
            when {
                n.startsWith("bell") -> collectBell(c)
                n.startsWith("gift") -> openGift(c)
                n.startsWith("orn") -> hangOrnament(c)
                n.startsWith("snowball") -> throwSnowball(c)
                n == "flame" -> flameFlare = 1f
                n == "curtainL" || n == "curtainR" -> curtainOpen = 1f
            }
            return
        }
    }

    fun tapPrimary() { onTap(null); curtainOpen = 1f }
    fun tapSecondary() { flameFlare = 1f }

    private var flameFlare = 0f

    fun onDragStart(hit: Entity?) {
        var c = hit
        while (c != null) {
            val n = c.getName()
            if (n.startsWith("gift")) { dragging = c; dragKind = "gift"; return }
            if (n.startsWith("orn")) { dragging = c; dragKind = "orn"; return }
            if (n.startsWith("snowball")) { dragging = c; dragKind = "snowball"; return }
            c = c.getParent()
        }
    }

    fun onDrag(offset: com.pico.spatial.ui.geometry.Offset3D) {
        val e = dragging ?: return
        e.components[TransformComponent::class.java]?.let { tc ->
            val p = tc.position
            tc.setPosition(Vector3(p.x + offset.x * 0.01f, p.y + offset.y * 0.01f, p.z + offset.z * 0.01f))
        }
    }

    fun onDragEnd() {
        val e = dragging ?: return
        dragging = null
        val tc = e.components[TransformComponent::class.java] ?: return
        val p = tc.position
        when (dragKind) {
            "gift" -> if (p.z > -2.2f) openGift(e)
            "orn" -> {
                // 靠近圣诞树（x≈-2.2, z≈-2.8）→ 吸附最近挂点
                if (kotlin.math.abs(p.x + 2.2f) < 1.6f && p.z < -1.6f) {
                    hangOrnament(e)
                } else {
                    tc.setPosition(Vector3(-1.1f, 0.35f, -2.2f)) // 放回篮子
                }
            }
            "snowball" -> throwSnowball(e)
        }
        dragKind = ""
    }

    private fun collectBell(e: Entity) {
        val b = bells.find { it.e.id == e.id } ?: return
        if (b.collected) return
        b.collected = true
        bellsCollected++
        // 铃铛飞到壁炉上方展示
        e.components[TransformComponent::class.java]?.setPosition(Vector3(3.4f, 2.3f, -2.6f))
        e.components[TransformComponent::class.java]?.setScaleVector(Vector3(0.7f, 0.7f, 0.7f))
        if (bellsCollected >= 5) launchFireworks()
    }

    private fun openGift(e: Entity) {
        val g = gifts.find { it.box.id == e.id || it.lid.id == e.id } ?: return
        if (g.opened) return
        g.opened = true
        giftsOpened++
        // 盒盖掀开动画（ animate 里做旋转）
        g.lid.let { it.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-70f, 0f, 0f)) }
        // 礼物弹出
        sph(content, 0.09f, pbr(g.color, 0.4f, emissive = g.color), 0f, 0.95f, 0f, "present")
        // 彩带粒子
        for (i in 0..14) {
            val c = sph(content, 0.02f, pbr(if (i % 2 == 0) "#E8B4C8" else "#A8D8EA", 0.5f),
                    (i % 7 - 3) * 0.06f, 1.0f + (i % 5) * 0.08f, (i % 3 - 1) * 0.06f, "confetti")
            confetti.add(Triple(c, floatArrayOf((i % 7 - 3) * 0.06f, 1.0f + (i % 5) * 0.08f, (i % 3 - 1) * 0.06f), 0f))
        }
        // 盒子变扁（空盒）
        g.box.components[TransformComponent::class.java]?.setScaleVector(Vector3(1.2f, 0.5f, 1.2f))
    }

    private fun hangOrnament(e: Entity) {
        val o = ornaments.find { it.e.id == e.id } ?: return
        if (o.hung) return
        // 找最近空闲挂点
        val hook = treeHooks.minByOrNull { kotlin.math.abs(it.x - e.components[TransformComponent::class.java]!!.position.x) }
            ?: return
        o.hung = true
        treeHung++
        e.components[TransformComponent::class.java]?.setPosition(Vector3(hook.x, hook.y, hook.z))
        if (treeHung >= 12) {
            treeLightsOn = true
            starOn = true
        }
    }

    private fun throwSnowball(e: Entity) {
        val s = snowballs.find { it.e.id == e.id } ?: return
        if (s.thrown) return
        s.thrown = true
        // 抛物线飞向窗外雪人（animate 里插值）
        e.setName("thrownSnow")
    }

    private fun launchFireworks() {
        fireworksT = System.nanoTime() / 1e9f
        fireworks = (0..5).flatMap { burst ->
            (0..12).map { i ->
                val ang = i * 30f + burst * 60f
                val col = listOf("#FF6B81", "#FFD166", "#8FD694", "#7EC8E3", "#C792EA", "#FF9F68")[burst]
                sph(content, 0.05f, pbr(col, 0.4f, emissive = col),
                    -3.5f + burst * 1.4f, 3.2f, -7.5f, "fw$burst$i")
            }
        }
    }

    fun build(c: SpatialViewContent, context: android.content.Context) {
        if (built) return
        content = c
        built = true

        // ---------------- 材质 ----------------
        val matFloor = texMat(Tex.woodFloor(context), "#8A6A4A", 0.8f)
        val matWall = texMat(Tex.wallpaper(context), "#4A3A2C", 0.95f)
        val matCeil = pbr("#3E3327", 0.95f)
        val matWood = pbr("#7A5636", 0.55f)
        val matWoodDark = pbr("#54381F", 0.65f)
        val matGlass = pbr("#0E1B3A", 0.1f, blending = BlendingMode.TRANSPARENT)
        matGlass.setOpacity(0.12f)
        val matSnow = pbr("#EAF2FA", 0.75f)
        val matFol = texMat(Tex.foliage(context), "#2E6B3A", 0.9f)
        val matTrunk = pbr("#4A3226", 0.9f)
        val matRug = pbr("#8E3540", 1f)
        val matRug2 = pbr("#5C6E4A", 1f)
        val matFlame = pbr("#FFB84D", 0.3f, emissive = "#FF8C28")
        val matCurtain = pbr("#6E2A2C", 0.9f, blending = BlendingMode.TRANSPARENT)
        matCurtain.setOpacity(0.95f)
        val matBell = pbr("#F5C842", 0.25f, 0.9f, emissive = "#8A6A10")
        val matSnowflake = texMat(Tex.snowflake(context), "#FFFFFF", 0.4f, emissiveHex = "#DCE8F5", blending = BlendingMode.TRANSPARENT)
        val glowGold = texMat(Tex.glow(context), "#F5C842", 1f, emissiveHex = "#F5C842", blending = BlendingMode.TRANSPARENT)
        val glowWarm = texMat(Tex.glow(context), "#FFD9A0", 1f, emissiveHex = "#FFD9A0", blending = BlendingMode.TRANSPARENT)
        val pano = texMat(Tex.panorama(context), "#000000", 1f, emissiveHex = "#9AA8CC")

        // ---------------- 房间 ----------------
        box(content, 9f, 0.3f, 9f, matFloor, 0f, -0.7f, 0f, "floor")
        box(content, 3.35f, 4.2f, 0.25f, matWall, -2.825f, 1.4f, -4.2f, "wallBackL")
        box(content, 3.35f, 4.2f, 0.25f, matWall, 2.825f, 1.4f, -4.2f, "wallBackR")
        box(content, 2.3f, 1.4f, 0.25f, matWall, 0f, 2.8f, -4.2f, "wallBackT")
        box(content, 2.3f, 0.9f, 0.25f, matWall, 0f, -0.25f, -4.2f, "wallBackB")
        box(content, 0.25f, 4.2f, 9f, matWall, -4.5f, 1.4f, 0f, "wallL")
        box(content, 0.25f, 4.2f, 9f, matWall, 4.5f, 1.4f, 0f, "wallR")
        box(content, 9f, 0.25f, 9f, matCeil, 0f, 3.4f, 0f, "ceiling")

        // 地毯
        cyl(content, 0.05f, 2.0f, matRug, 0f, -0.5f, -2.3f, "rug")
        cyl(content, 0.04f, 1.4f, matRug2, 0f, -0.48f, -2.3f, "rugInner")

        // ---------------- 圣诞树（主视觉焦点） ----------------
        // 树底座
        cyl(content, 0.12f, 0.45f, matWoodDark, -2.2f, -0.42f, -2.8f, "treePot")
        // 树身（四层锥）
        cone(content, 1.1f, 0.85f, matFol, -2.2f, 0.35f, -2.8f, "treeCone1")
        cone(content, 0.95f, 0.68f, matFol, -2.2f, 0.95f, -2.8f, "treeCone2")
        cone(content, 0.75f, 0.5f, matFol, -2.2f, 1.45f, -2.8f, "treeCone3")
        cone(content, 0.5f, 0.32f, matFol, -2.2f, 1.9f, -2.8f, "treeCone4")
        // 顶星（初始暗）
        treeStar = cone(content, 0.22f, 0.22f, pbr("#F5C842", 0.3f, emissive = "#3A2E0A"), -2.2f, 2.25f, -2.8f, "treeStar")
        // 12 个挂点（球面分布）
        for (i in 0..11) {
            val ang = i * 60f
            val ring = i / 4 // 0..2
            val r = 0.75f - ring * 0.18f
            val y = 0.55f + ring * 0.55f
            val x = -2.2f + kotlin.math.cos(ang * kotlin.math.PI.toFloat() / 180f) * r
            val z = -2.8f + kotlin.math.sin(ang * kotlin.math.PI.toFloat() / 180f) * r
            treeHooks.add(Vector3(x, y, z))
        }
        // 彩灯串（树身小发光球，常亮闪烁）
        treeLights = List(24) { i ->
            val t = i / 23f
            val ang = t * 360f * 2.5f
            val r = (0.85f - t * 0.5f) * 0.9f
            val col = listOf("#FF6B81", "#FFD166", "#8FD694", "#7EC8E3", "#C792EA")[i % 5]
            sph(content, 0.028f, pbr(col, 0.3f, emissive = col),
                -2.2f + kotlin.math.cos(ang * kotlin.math.PI.toFloat() / 180f) * r,
                0.45f + t * 1.7f,
                -2.8f + kotlin.math.sin(ang * kotlin.math.PI.toFloat() / 180f) * r, "treeLight$i")
        }

        // ---------------- 彩球篮子（待挂） ----------------
        cyl(content, 0.18f, 0.3f, matWoodDark, -1.1f, 0.18f, -2.2f, "ornBasket")
        val ornColors = listOf("#E8B4C8", "#A8D8EA", "#FFD166", "#8FD694", "#C792EA", "#FF9F68")
        for (i in 0..11) {
            val col = ornColors[i % 6]
            val e = sph(content, 0.055f, pbr(col, 0.25f, emissive = col),
                -1.1f + ((i % 4).toFloat() - 1.5f) * 0.09f, 0.42f + (i / 4) * 0.1f, -2.2f + ((i / 4) % 2) * 0.09f, "orn$i")
            ornaments.add(Ornament(e, color = col))
        }

        // ---------------- 壁炉（右墙） ----------------
        box(content, 0.7f, 0.5f, 1.6f, pbr("#6B4A34", 0.9f), 3.9f, -0.2f, -2.4f, "fireplaceBody")
        box(content, 0.9f, 0.15f, 1.9f, pbr("#8A8378", 0.9f), 3.9f, 0.42f, -2.4f, "mantel")
        // 火焰
        sph(content, 0.16f, matFlame, 3.9f, 0.28f, -2.4f, "fireFlame")
        box(content, 0.5f, 0.06f, 0.9f, pbr("#3A2A1E", 0.95f), 3.9f, 0.16f, -2.4f, "logs")
        // 圣诞袜 ×3
        for (i in 0..2) {
            box(content, 0.14f, 0.3f, 0.06f,
                pbr(if (i == 0) "#C0392B" else if (i == 1) "#2E6B8A" else "#3A7A4A", 0.9f),
                3.55f + i * 0.32f, 0.5f, -2.4f, "stocking$i")
        }
        // 壁炉上方展示架（收集的铃铛飞到这里）
        box(content, 1.1f, 0.08f, 0.25f, matWoodDark, 3.4f, 2.42f, -2.6f, "bellShelf")

        // ---------------- 礼物桌（中央前景） ----------------
        cyl(content, 0.55f, 0.3f, matWood, 0.3f, 0.05f, -1.2f, "giftTable")
        cyl(content, 0.05f, 0.45f, matWoodDark, 0.3f, -0.3f, -1.2f, "tableLeg")
        val giftColors = listOf("#C0392B", "#2E6B8A", "#3A7A4A", "#8E5A9E", "#D4762A")
        for (i in 0..4) {
            val col = giftColors[i]
            val x = 0.3f + (i % 3 - 1) * 0.22f
            val z = -1.2f + (i / 3) * 0.25f
            val gb = box(content, 0.2f, 0.18f, 0.2f, pbr(col, 0.5f), x, 0.28f, z, "gift${i}b")
            val gl = box(content, 0.24f, 0.05f, 0.24f, pbr("#F5E6C8", 0.6f), x, 0.39f, z, "gift${i}l")
            gifts.add(Gift(gb, gl, color = col))
        }

        // ---------------- 铃铛 ×5（藏房间各处） ----------------
        val bellSpots = listOf(
            Triple(-2.2f, 2.35f, -2.8f),   // 树顶
            Triple(-1.1f, 0.75f, -2.2f),   // 篮子边
            Triple(3.4f, 2.55f, -2.6f),    // 壁炉上方
            Triple(0.3f, 0.02f, -0.95f),   // 桌下
            Triple(-2.4f, 1.9f, -4.05f),   // 窗框左柱
        )
        for ((i, spot) in bellSpots.withIndex()) {
            val e = sph(content, 0.06f, matBell, spot.first, spot.second, spot.third, "bell$i")
            // 铃铛小锤
            cyl(content, 0.03f, 0.04f, pbr("#8A6A10", 0.5f), spot.first, spot.second - 0.08f, spot.third, "bellHam${i}")
            bells.add(Bell(e))
        }

        // ---------------- 雪球筐（窗台左） ----------------
        cyl(content, 0.16f, 0.12f, matWoodDark, -1.5f, 0.22f, -3.82f, "snowBasket")
        for (i in 0..3) {
            val e = sph(content, 0.07f, pbr("#F0F6FA", 0.5f),
                -1.5f + ((i % 2) - 0.5f) * 0.1f, 0.3f + (i / 2) * 0.08f, -3.82f + ((i / 2) - 0.5f) * 0.08f, "snowball$i")
            snowballs.add(Snowball(e))
        }

        // ---------------- 窗外雪人（投掷目标） ----------------
        sph(content, 0.28f, matSnow, 1.5f, -0.35f, -6.5f, "snowmanBottom")
        sph(content, 0.2f, matSnow, 1.5f, 0.12f, -6.5f, "snowmanMid")
        sph(content, 0.14f, matSnow, 1.5f, 0.42f, -6.5f, "snowmanHead")
        sph(content, 0.025f, pbr("#1A1A1A", 0.9f), 1.43f, 0.46f, -6.44f, "eyeL")
        sph(content, 0.025f, pbr("#1A1A1A", 0.9f), 1.57f, 0.46f, -6.44f, "eyeR")
        cone(content, 0.1f, 0.03f, pbr("#E07B2A", 0.7f), 1.5f, 0.4f, -6.36f, "nose")
        cyl(content, 0.16f, 0.03f, pbr("#C0392B", 0.9f), 1.5f, 0.24f, -6.5f, "scarf")
        cyl(content, 0.015f, 0.3f, pbr("#5C4130", 0.9f), 1.22f, 0.1f, -6.5f, "armL")
        cyl(content, 0.015f, 0.3f, pbr("#5C4130", 0.9f), 1.78f, 0.1f, -6.5f, "armR")

        // ---------------- 窗外全景（发光面） ----------------
        box(content, 20f, 10f, 0.1f, pano, 0f, 1.5f, -10f, "farPlane")

        // ---------------- 窗框 + 玻璃 + 窗帘 ----------------
        box(content, 2.3f, 1.9f, 0.05f, matGlass, 0f, 1.15f, -3.99f, "glass")
        box(content, 2.5f, 0.14f, 0.16f, matWood, 0f, 2.16f, -3.92f, "frameT")
        box(content, 2.5f, 0.14f, 0.16f, matWood, 0f, 0.16f, -3.92f, "frameB")
        box(content, 0.14f, 1.9f, 0.16f, matWood, -1.18f, 1.15f, -3.92f, "frameL")
        box(content, 0.14f, 1.9f, 0.16f, matWood, 1.18f, 1.15f, -3.92f, "frameR")
        box(content, 0.06f, 1.9f, 0.12f, matWoodDark, 0f, 1.15f, -3.95f, "mullionV")
        box(content, 2.3f, 0.06f, 0.12f, matWoodDark, 0f, 1.15f, -3.95f, "mullionH")
        box(content, 2.7f, 0.1f, 0.3f, matWood, 0f, 0.1f, -3.88f, "sill")
        curtainL = box(content, 0.35f, 2.3f, 0.12f, matCurtain, -1.42f, 1.3f, -3.85f, "curtainL")
        curtainR = box(content, 0.35f, 2.3f, 0.12f, matCurtain, 1.42f, 1.3f, -3.85f, "curtainR")

        // ---------------- 烛台（可点） ----------------
        cyl(content, 0.55f, 0.3f, matWood, 1.7f, 0.05f, -2.6f, "candleTable")
        cyl(content, 0.05f, 0.14f, matWoodDark, 1.7f, 0.42f, -2.6f, "candleStick")
        cyl(content, 0.06f, 0.16f, pbr("#F5EFE0", 0.7f), 1.7f, 0.58f, -2.6f, "candle")
        flame = sph(content, 0.05f, matFlame, 1.7f, 0.78f, -2.6f, "flame")
        box(content, 0.5f, 0.5f, 0.02f, glowWarm, 1.7f, 0.8f, -2.58f, "flameGlow")

        // ---------------- 体积月光（从窗外斜射进来的光柱） ----------------
        box(content, 1.8f, 3.2f, 1.8f,
            texMat(Tex.glow(context), "#B8CCFF", 1f, emissiveHex = "#8FA8FF", blending = BlendingMode.TRANSPARENT).apply { setOpacity(0.08f) },
            0.2f, 0.8f, -2.6f, "moonShaft")

        // ---------------- 窗内飘雪（雪花贴图 sprite） ----------------
        val rnd = kotlin.random.Random(2024)
        for (i in 0 until 46) {
            val e = sph(content, 0.02f, matSnowflake,
                -1.9f + rnd.nextFloat() * 3.8f, -0.3f + rnd.nextFloat() * 2.8f, -3.7f + rnd.nextFloat() * 1.6f, "flake")
            flakes.add(Pair(e, floatArrayOf(
                -1.9f + rnd.nextFloat() * 3.8f,
                -0.3f + rnd.nextFloat() * 2.8f,
                -3.7f + rnd.nextFloat() * 1.6f,
                0.25f + rnd.nextFloat() * 0.45f,
                0.3f + rnd.nextFloat() * 0.5f,
                rnd.nextFloat() * 6.28f)))
        }

        // ---------------- 光照 ----------------
        val moonLight = Entity()
        content.addEntity(moonLight)
        moonLight.components.set(DirectionalLightComponent(Color4.fromSRGBHex("#8FA8FF"), 0.7f))
        moonLight.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-40f, 0f, 0f))
        val warmLight = Entity()
        content.addEntity(warmLight)
        warmLight.components.set(DirectionalLightComponent(Color4.fromSRGBHex("#FFD9A0"), 0.55f))
        warmLight.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(55f, 20f, 0f))
    }

    fun animate(content: SpatialViewContent) {
        val t = System.nanoTime() / 1e9f

        // 铃铛收集后轻微摆动 + 发光呼吸
        for (b in bells) {
            if (b.collected) {
                b.e.components[TransformComponent::class.java]?.let { tc ->
                    tc.setEulerAngles(EulerAngles(kotlin.math.sin(t * 2f + b.e.id % 7) * 15f, 0f, 0f))
                }
            } else {
                // 未收集的铃铛微微发光提示
                b.e.components[TransformComponent::class.java]?.let { tc ->
                    val s = 1f + kotlin.math.sin(t * 2f + b.e.id % 5) * 0.12f
                    tc.setScaleVector(Vector3(s, s, s))
                }
            }
        }

        // 礼物盒盖掀开动画（opened 的盒子盖保持掀开+轻微摆动）
        for (g in gifts) {
            if (g.opened) {
                g.lid.components[TransformComponent::class.java]?.let { tc ->
                    tc.setEulerAngles(EulerAngles(-70f + kotlin.math.sin(t * 3f) * 4f, 0f, 0f))
                }
            }
        }

        // 彩带粒子（弹出后下落淡出 → 回收）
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

        // 圣诞树彩灯闪烁（挂满 12 颗后全亮加速）
        val lightSpeed = if (treeLightsOn) 3f else 1f
        treeLights.forEachIndexed { i, e ->
            e.components?.get(TransformComponent::class.java)?.let { tc ->
                val on = kotlin.math.sin(t * lightSpeed * 2f + i * 0.9f) > 0.2f
                val s = if (on) 1.4f else 0.6f
                tc.setScaleVector(Vector3(s, s, s))
            }
        }

        // 顶星点亮
        treeStar?.components?.get(TransformComponent::class.java)?.let { tc ->
            val target = if (starOn) 2.2f else 0.8f
            starScale += (target - starScale) * 0.05f
            tc.setScaleVector(Vector3(starScale, starScale, starScale))
        }

        // 已挂彩球轻微摆动
        for (o in ornaments) {
            if (o.hung) {
                o.e.components[TransformComponent::class.java]?.let { tc ->
                    tc.setEulerAngles(EulerAngles(kotlin.math.sin(t * 1.5f + o.e.id % 6) * 8f, 0f, 0f))
                }
            }
        }

        // 雪球飞行（thrown 的沿抛物线飞向雪人）
        for (s in snowballs) {
            if (s.thrown) {
                val e = s.e
                e.components[TransformComponent::class.java]?.let { tc ->
                    val p = tc.position
                    // 简单插值飞向雪人
                    val target = Vector3(1.5f, 0.1f, -6.5f)
                    val np = Vector3(
                        p.x + (target.x - p.x) * 0.06f,
                        p.y + (target.y - p.y) * 0.06f + kotlin.math.sin((p.z - target.z) * 2f) * 0.008f,
                        p.z + (target.z - p.z) * 0.06f
                    )
                    tc.setPosition(np)
                    if (kotlin.math.abs(np.x - target.x) < 0.15f && kotlin.math.abs(np.z - target.z) < 0.5f) {
                        // 命中雪人 → 爆雪 + 计分
                        snowHits++
                        s.thrown = false
                        e.setName("hitSnow")
                        for (i in 0..10) {
                            val burst = sph(content, 0.03f, pbr("#FFFFFF", 0.7f, emissive = "#DCE8F5"),
                                1.5f + (i % 5 - 2) * 0.12f, 0.1f + (i % 3) * 0.1f, -6.5f + (i % 2) * 0.08f, "burst")
                            confetti.add(Triple(burst, floatArrayOf(1.5f + (i % 5 - 2) * 0.12f, 0.1f + (i % 3) * 0.1f, -6.5f + (i % 2) * 0.08f), 0f))
                        }
                    }
                }
            }
        }

        // 烛火摇曳
        flameFlare = kotlin.math.max(0f, flameFlare - 0.02f)
        flame?.components?.get(TransformComponent::class.java)?.let { tc ->
            val flick = 1f + kotlin.math.sin(t * 9f) * 0.1f + kotlin.math.sin(t * 23f) * 0.05f + flameFlare * 0.8f
            tc.setScaleVector(Vector3(flick, flick * 1.2f, flick))
        }

        // 窗帘拉开动画
        if (curtainOpen > 0f && curtainOpen < 1f) curtainOpen = kotlin.math.min(1f, curtainOpen + 0.02f)
        curtainL?.components?.get(TransformComponent::class.java)?.let { tc ->
            tc.setPosition(Vector3(-1.42f - curtainOpen * 0.45f, 1.3f, -3.85f))
        }
        curtainR?.components?.get(TransformComponent::class.java)?.let { tc ->
            tc.setPosition(Vector3(1.42f + curtainOpen * 0.45f, 1.3f, -3.85f))
        }

        // 烟花（铃铛集齐后 4 秒）
        if (fireworksT > 0f) {
            val age = t - fireworksT
            if (age < 4f) {
                for (f in fireworks) {
                    f.components[TransformComponent::class.java]?.let { tc ->
                        val burst = (age * 2f) % 1f
                        val idx = f.getName().substring(3).toInt()
                        val ang = idx * 30f * kotlin.math.PI.toFloat() / 180f
                        val r = burst * 1.2f
                        tc.setPosition(Vector3(
                            -3.5f + (idx / 5) * 1.4f + kotlin.math.cos(ang) * r,
                            3.2f - burst * 1.5f,
                            -7.5f + kotlin.math.sin(ang) * r))
                        tc.setScaleVector(Vector3(1f + burst * 2f, 1f + burst * 2f, 1f + burst * 2f))
                    }
                }
            }
        }

        // 飘雪（窗前加密，近大远小）
        for ((e, f) in flakes) {
            f[1] -= f[3] * 0.016f
            if (f[1] < -0.4f) f[1] = 2.5f
            e.components[TransformComponent::class.java]?.let { tc ->
                tc.setPosition(Vector3(
                    f[0] + kotlin.math.sin(t * f[4] + f[5]) * 0.15f,
                    f[1],
                    f[2] + kotlin.math.cos(t * f[4] + f[5]) * 0.05f))
                // 近处（z 大）雪花大
                val depth = (f[2] + 3.7f) / 1.6f
                val s = 0.5f + depth * 0.9f
                tc.setScaleVector(Vector3(s, s, s))
                tc.setEulerAngles(EulerAngles(t * 40f + f[5] * 20f, t * 30f, 0f))
            }
        }
    }
}
