package com.alma.christmasroom.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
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
import com.pico.spatial.core.ecs.LoadType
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
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

/**
 * 圣诞空间奇境 · 雪夜之窗（对标 Apple Vision Pro 沉浸式体验）
 *
 * 真实暖色房间 + 落地木窗；窗外是一幅发光的写实雪夜全景
 * （满月、极光、雪山、亮灯小屋——AI 生成 1248×832 贴图集），
 * 由于场景是世界锚定的，头部移动时窗外的世界会产生真实视差，
 * 正是 Vision Pro「Immersive Window」的观感。
 * 窗内飘雪、烛火摇曳、窗框与烛台可点击互动。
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
            sceneState.build(content, context)
        },
        update = { content, _ ->
            sceneState.animate(content)
            tick // 读取 Compose 状态 → 重组时重跑本回调
        },
    )
}

// ---------------------------------------------------------------- 纹理
/** 全景图：优先读 assets/snowy_night.png（AI 生成写实雪夜），失败则回退程序化夜空。 */
private object Tex {
    fun panorama(context: android.content.Context): Bitmap {
        return try {
            context.assets.open("snowy_night.png").use { input ->
                android.graphics.BitmapFactory.decodeStream(input)
            } ?: proceduralSky()
        } catch (_: Exception) {
            proceduralSky()
        }
    }

    /** 程序化夜空兜底（深蓝渐变 + 星） */
    private fun proceduralSky(): Bitmap {
        val w = 1024; val h = 512
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xFF050B1E.toInt(), 0xFF0B1738.toInt(), 0xFF1D3457.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        val rnd = kotlin.random.Random(42)
        for (i in 0 until 200) {
            val a = 100 + rnd.nextInt(155)
            p.color = Color.argb(a, 255, 255, 255)
            c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, 1.2f, p)
        }
        return b
    }

    /** 柔和光晕（白→透明） */
    fun glow(): Bitmap {
        val s = 128
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s / 2f
        p.shader = RadialGradient(r, r, r,
            intArrayOf(0xFFFFFFFF.toInt(), 0x66FFF2D8.toInt(), 0x00FFFFFF),
            floatArrayOf(0f, 0.4f, 1f),
            Shader.TileMode.CLAMP)
        c.drawCircle(r, r, r, p)
        return b
    }
}

// ---------------------------------------------------------------- 材质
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

/** 发光贴图材质（像一块发光的照片，自发光、不依赖光照） */
private fun litTexture(bmp: Bitmap, hex: String, emissiveHex: String): PhysicallyBasedMaterial {
    val t = TextureResource.create(bmp)
    return PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4.fromSRGBHex(hex))
        setBaseColorTexture(t)
        setEmissiveColor(Color4.fromSRGBHex(emissiveHex))
        setEmissiveTexture(t)
        setRoughness(0.9f)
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

/** 松树：树干 + 三层锥形枝叶 + 顶雪 */
private fun pine(content: SpatialViewContent, x: Float, z: Float, h: Float,
                 trunkMat: PhysicallyBasedMaterial, folMat: PhysicallyBasedMaterial, snowMat: PhysicallyBasedMaterial): List<Entity> {
    val out = mutableListOf<Entity>()
    out += cyl(content, h * 0.22f, 0.07f, trunkMat, x, -0.02f, z, "trunk")
    out += cone(content, h * 0.5f, h * 0.19f, folMat, x, h * 0.28f, z, "fol1")
    out += cone(content, h * 0.38f, h * 0.145f, folMat, x, h * 0.48f, z, "fol2")
    out += cone(content, h * 0.26f, h * 0.1f, folMat, x, h * 0.66f, z, "fol3")
    out += cone(content, h * 0.14f, h * 0.06f, snowMat, x, h * 0.76f, z, "snowCap")
    return out
}

// ---------------------------------------------------------------- 场景
private class Snowflake(val e: Entity, var y: Float, var speed: Float, var sway: Float, var phase: Float, var x: Float, var z: Float)

private class SceneState {
    private lateinit var content: SpatialViewContent

    private val snow = mutableListOf<Snowflake>()
    private var farPlane: Entity? = null
    private var flame: Entity? = null
    private var flameGlow: Entity? = null
    private val cabinWins = mutableListOf<Entity>()

    private val interactables = mutableMapOf<String, Entity>()

    private var windowFlare = 0f   // 点窗户：雪加速
    private var flameFlare = 0f    // 点烛台：火苗变大

    private var built = false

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
                interactables["window"]?.id == c.id -> windowFlare = 1f
                interactables["candle"]?.id == c.id -> flameFlare = 1f
            }
            return
        }
    }

    fun tapPrimary() { windowFlare = 1f }
    fun tapSecondary() { flameFlare = 1f }

    fun build(c: SpatialViewContent, context: android.content.Context) {
        if (built) return
        content = c
        built = true

        // ---------------- 材质 ----------------
        val matFloor = pbr("#8A6A4A", 0.85f)
        val matWall = pbr("#3D3126", 0.95f)
        val matCeil = pbr("#332A20", 0.95f)
        val matWood = pbr("#7A5636", 0.6f)
        val matWoodDark = pbr("#54381F", 0.7f)
        val matGlass = pbr("#0E1B3A", 0.1f, 0f, blending = BlendingMode.TRANSPARENT)
        matGlass.setOpacity(0.15f)
        val matSnow = pbr("#EAF2FA", 0.8f)
        val matTrunk = pbr("#4A3226", 0.9f)
        val matFoliage = pbr("#1B4D2E", 0.85f)
        val matRug = pbr("#8E3540", 1f)
        val matRug2 = pbr("#5C6E4A", 1f)
        val matFlame = pbr("#FFB84D", 0.3f, emissive = "#FF8C28")
        val matFlameCore = pbr("#FFF3C4", 0.3f, emissive = "#FFE08A")
        val matBerry = pbr("#C0392B", 0.5f, emissive = "#7A1E1E")
        val matCurtain = pbr("#6E2A2C", 0.9f, blending = BlendingMode.TRANSPARENT)
        matCurtain.setOpacity(0.95f)
        val glowMat = litTexture(Tex.glow(), "#FFF2D8A0", "#FFE9C0")
        glowMat.setBlendingMode(BlendingMode.TRANSPARENT)

        // ---------------- 房间（暖色小客厅，后墙开窗洞） ----------------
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

        // ---------------- 窗外：AI 写实雪夜全景（发光面，真实空间视差） ----------------
        val pano = litTexture(Tex.panorama(context), "#000000", "#9AA8CC")
        farPlane = box(content, 20f, 10f, 0.1f, pano, 0f, 1.5f, -10f, "farPlane")

        // 中景：松林剪影（照片前的近景层，强化纵深）
        val matSilhouette = pbr("#0B1420", 1f, emissive = "#0E1C30")
        for (i in 0..9) {
            val x = -4.2f + i * 0.95f
            val h = 1.6f + ((i * 37) % 10) / 10f * 0.9f
            pine(content, x, -5.2f, h, matTrunk, matFoliage, matSilhouette)
        }
        for (i in 0..5) {
            val x = -3.4f + i * 1.3f
            val h = 1.1f + ((i * 53) % 10) / 10f * 0.6f
            pine(content, x, -4.7f, h, matTrunk, matFoliage, matSilhouette)
        }

        // 近景雪原
        box(content, 14f, 0.5f, 2.4f, matSnow, 0f, -0.62f, -4.2f, "snowGround")
        for (i in 0..5) {
            sph(content, 0.3f + (i % 3) * 0.08f, matSnow, -3.5f + i * 1.4f, -0.45f, -3.9f, "drift$i")
        }
        box(content, 14f, 0.12f, 0.5f, pbr("#C7D8EA", 0.9f), 0f, -0.34f, -3.85f, "snowRidge")

        // ---------------- 窗框 + 玻璃 + 窗帘 ----------------
        val glass = box(content, 2.3f, 1.9f, 0.05f, matGlass, 0f, 1.15f, -3.99f, "glass")
        val frameT = box(content, 2.5f, 0.14f, 0.16f, matWood, 0f, 2.16f, -3.92f, "window")
        frameT.components.set(InteractableComponent())
        interactables["window"] = frameT
        box(content, 2.5f, 0.14f, 0.16f, matWood, 0f, 0.16f, -3.92f, "frameB")
        box(content, 0.14f, 1.9f, 0.16f, matWood, -1.18f, 1.15f, -3.92f, "frameL")
        box(content, 0.14f, 1.9f, 0.16f, matWood, 1.18f, 1.15f, -3.92f, "frameR")
        box(content, 0.06f, 1.9f, 0.12f, matWoodDark, 0f, 1.15f, -3.95f, "mullionV")
        box(content, 2.3f, 0.06f, 0.12f, matWoodDark, 0f, 1.15f, -3.95f, "mullionH")
        box(content, 2.7f, 0.1f, 0.3f, matWood, 0f, 0.1f, -3.88f, "sill")
        // 窗台小圣诞树
        cyl(content, 0.1f, 0.12f, matWoodDark, 0.9f, 0.22f, -3.82f, "pot")
        pine(content, 0.9f, -3.82f, 0.5f, matTrunk, matFoliage, matSnow)
        sph(content, 0.05f, matBerry, 0.9f, 0.42f, -3.82f, "berry")
        // 窗帘
        box(content, 0.35f, 2.3f, 0.12f, matCurtain, -1.42f, 1.3f, -3.85f, "curtL")
        box(content, 0.35f, 2.3f, 0.12f, matCurtain, 1.42f, 1.3f, -3.85f, "curtR")
        // 墙上画框
        box(content, 0.7f, 0.55f, 0.06f, matWoodDark, -2.4f, 2.0f, -4.1f, "artFrame")
        box(content, 0.56f, 0.41f, 0.02f, pbr("#1A2438", 0.9f, emissive = "#22344F"), -2.4f, 2.0f, -4.06f, "art")

        // ---------------- 窗内飘雪 + 烛台 ----------------
        val rnd = kotlin.random.Random(2024)
        for (i in 0 until 40) {
            val r = 0.015f + rnd.nextFloat() * 0.02f
            val e = sph(content, r, pbr("#FFFFFF", 0.6f, emissive = "#DCE8F5"),
                -1.9f + rnd.nextFloat() * 3.8f, -0.3f + rnd.nextFloat() * 2.8f, -3.7f + rnd.nextFloat() * 1.6f, "snowFlake")
            snow += Snowflake(e, -0.3f + rnd.nextFloat() * 2.8f, 0.25f + rnd.nextFloat() * 0.45f,
                0.3f + rnd.nextFloat() * 0.5f, rnd.nextFloat() * 6.28f, -1.9f + rnd.nextFloat() * 3.8f, -3.7f + rnd.nextFloat() * 1.6f)
        }

        // 小桌 + 烛台（可点）
        cyl(content, 0.55f, 0.3f, matWood, 1.7f, 0.05f, -2.6f, "table")
        cyl(content, 0.05f, 0.14f, matWoodDark, 1.7f, 0.42f, -2.6f, "stick")
        val candle = cyl(content, 0.06f, 0.16f, pbr("#F5EFE0", 0.7f), 1.7f, 0.58f, -2.6f, "candle")
        candle.components.set(InteractableComponent())
        interactables["candle"] = candle
        flame = sph(content, 0.05f, matFlame, 1.7f, 0.78f, -2.6f, "flame")
        flameGlow = box(content, 0.5f, 0.5f, 0.02f, glowMat, 1.7f, 0.8f, -2.58f, "flameGlow")

        // ---------------- 光照 ----------------
        // 月光（冷，从窗外方向照进室内）
        val moonLight = Entity()
        content.addEntity(moonLight)
        moonLight.components.set(DirectionalLightComponent(Color4.fromSRGBHex("#8FA8FF"), 0.7f))
        moonLight.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-40f, 0f, 0f))
        // 暖光（室内吊灯方向）
        val warmLight = Entity()
        content.addEntity(warmLight)
        warmLight.components.set(DirectionalLightComponent(Color4.fromSRGBHex("#FFD9A0"), 0.55f))
        warmLight.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(55f, 20f, 0f))
    }

    fun animate(content: SpatialViewContent) {
        val t = System.nanoTime() / 1e9f

        // 窗外全景：极缓慢的呼吸微动（真实视差来自头部追踪，这里只加一点"活"）
        windowFlare = kotlin.math.max(0f, windowFlare - 0.02f)
        farPlane?.let {
            it.components[TransformComponent::class.java]?.let { tc ->
                tc.setPosition(Vector3(tc.position.x, tc.position.y + kotlin.math.sin(t * 0.25f) * 0.03f, tc.position.z))
            }
        }

        // 烛火摇曳 + 点烛台增强
        flameFlare = kotlin.math.max(0f, flameFlare - 0.02f)
        flame?.components?.get(TransformComponent::class.java)?.let { tc ->
            val flick = 1f + kotlin.math.sin(t * 9f) * 0.1f + kotlin.math.sin(t * 23f) * 0.05f + flameFlare * 0.8f
            tc.setScaleVector(Vector3(flick, flick * 1.2f, flick))
            val p = tc.position
            tc.setPosition(Vector3(p.x + kotlin.math.sin(t * 11f) * 0.006f, p.y + 0.01f, p.z))
        }
        flameGlow?.components?.get(TransformComponent::class.java)?.let { tc ->
            val s = 0.9f + kotlin.math.sin(t * 9f) * 0.1f + flameFlare * 0.6f
            tc.setScaleVector(Vector3(s, s, 1f))
        }

        // 飘雪（点窗户时加速）
        val boost = 1f + windowFlare * 3f
        for (f in snow) {
            f.y -= f.speed * 0.016f * boost
            if (f.y < -0.4f) f.y = 2.5f
            f.e.components[TransformComponent::class.java]?.let { tc ->
                tc.setPosition(Vector3(
                    f.x + kotlin.math.sin(t * f.sway + f.phase) * 0.15f,
                    f.y,
                    f.z + kotlin.math.cos(t * f.sway + f.phase) * 0.05f
                ))
            }
        }
    }
}
