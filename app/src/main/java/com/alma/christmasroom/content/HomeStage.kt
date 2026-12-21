package com.alma.christmasroom.content

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

/**
 * 圣诞空间奇境 —— 一个可以走进去的冬日客厅：
 * 雪夜窗景 + 会眨眼的圣诞树彩球 + 可点击拆开的礼物盒 + 飘雪 + 暖光。
 * 全部用程序化几何体搭建，无外部模型依赖。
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
                    targetedToEntity = TargetEntity.any { hit -> sceneState.isGift(hit) },
                ) { event ->
                    sceneState.openGift(event.targetEntity)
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

private class SceneState {
    private val gifts = mutableListOf<Gift>()
    private val ornaments = mutableListOf<Ornament>()
    private val snowflakes = mutableListOf<Snowflake>()
    private var star: Entity? = null
    private var starYaw = 0f
    private var built = false

    /** 礼物盒拆开进度：gift.box.id -> 0..1 */
    private val opening = mutableMapOf<Long, Float>()

    fun isGift(hit: Entity?): Boolean {
        var candidate = hit
        while (candidate != null) {
            if (gifts.any { it.box.id == candidate.id }) return true
            candidate = candidate.getParent()
        }
        return false
    }

    fun openGift(hit: Entity?) {
        var candidate = hit
        while (candidate != null) {
            val gift = gifts.find { it.box.id == candidate.id }
            if (gift != null && opening[gift.box.id] == null) {
                opening[gift.box.id] = 0f
            }
            return
        }
    }

    // 模拟器/触屏调试通道：单击开下一个未拆礼物，双击拆最后一个
    private var tapCursor = 0
    fun tapPrimary() {
        val pending = gifts.filter { opening[it.box.id] == null }
        if (pending.isEmpty()) return
        val gift = pending[tapCursor % pending.size]
        tapCursor++
        opening[gift.box.id] = 0f
    }

    fun tapSecondary() {
        val pending = gifts.filter { opening[it.box.id] == null }
        if (pending.isEmpty()) return
        val gift = pending.last()
        opening[gift.box.id] = 0f
    }

    fun build(content: SpatialViewContent) {
        if (built) return
        built = true

        // ---------- 材质注册表（复用，避免重复分配） ----------
        val matFloor = pbr("#DCE8F5", roughness = 0.9f)
        val matWall = pbr("#0B1D3A", roughness = 1f)
        val matWindow = pbr("#0A1440", roughness = 0.6f, emissive = "#1A2C66")
        val matMoon = pbr("#F4F1DE", roughness = 0.5f, emissive = "#E8E4C8")
        val matTrunk = pbr("#6B4226", roughness = 0.85f)
        val matFoliage = pbr("#1F6B33", roughness = 0.8f)
        val matStar = pbr("#FFD75E", roughness = 0.3f, metallic = 0.6f, emissive = "#FFC93C")
        val matGlow = pbr("#FFF3C4", roughness = 0.4f, emissive = "#FFE08A")
        val matSnow = pbr("#FFFFFF", roughness = 0.7f)
        val matRibbon = pbr("#E8B93C", roughness = 0.35f, metallic = 0.5f)

        // ---------- 房间 ----------
        content.addEntity(plane(matFloor, 8f, 8f, Vector3(0f, 0f, 0f))) // 雪地地板
        content.addEntity(box(matWall, 9f, 4.2f, 0.2f, Vector3(0f, 2.1f, -3.6f))) // 夜空墙
        content.addEntity(box(matWindow, 2.4f, 1.8f, 0.08f, Vector3(-1.7f, 1.9f, -3.45f))) // 窗
        content.addEntity(box(matWindow, 2.4f, 1.8f, 0.08f, Vector3(1.7f, 1.9f, -3.45f))) // 窗
        content.addEntity(sphere(matMoon, 0.28f, Vector3(2.4f, 2.9f, -3.2f))) // 月亮

        // 星星点缀
        listOf(
            Vector3(-2.6f, 2.6f, -3.3f), Vector3(-1.2f, 3.1f, -3.3f),
            Vector3(0.4f, 2.7f, -3.3f), Vector3(1.1f, 3.2f, -3.3f),
            Vector3(-0.6f, 2.2f, -3.3f), Vector3(2.9f, 2.2f, -3.3f),
            Vector3(-2.0f, 3.3f, -3.3f),
        ).forEach { pos ->
            content.addEntity(sphere(matWindow, 0.03f, pos))
        }

        // ---------- 圣诞树 ----------
        content.addEntity(cylinder(matTrunk, 0.13f, 0.55f, Vector3(0f, 0.28f, 0f)))
        listOf(
            0.9f to Vector3(0f, 1.15f, 0f),
            0.68f to Vector3(0f, 1.95f, 0f),
            0.44f to Vector3(0f, 2.7f, 0f),
        ).forEach { (radius, pos) ->
            content.addEntity(cone(matFoliage, radius, 1.0f + radius, pos))
        }

        // 树顶星星（持续旋转）
        star = sphere(matStar, 0.14f, Vector3(0f, 3.42f, 0f))
        content.addEntity(star!!)

        // ---------- 彩球（会眨眼） ----------
        val ornamentSpecs = listOf(
            "#D94F4F" to Vector3(-0.45f, 1.45f, 0.35f),
            "#F2C14E" to Vector3(0.5f, 1.5f, -0.3f),
            "#5B8DD9" to Vector3(-0.2f, 1.7f, 0.55f),
            "#FFFFFF" to Vector3(0.35f, 1.8f, 0.4f),
            "#C05AD9" to Vector3(-0.55f, 2.15f, -0.25f),
            "#F2C14E" to Vector3(0.4f, 2.2f, 0.45f),
            "#D94F4F" to Vector3(0.0f, 2.35f, -0.35f),
            "#5B8DD9" to Vector3(-0.3f, 2.45f, 0.3f),
            "#7BC96F" to Vector3(0.55f, 2.6f, 0.1f),
            "#FFFFFF" to Vector3(-0.15f, 2.75f, -0.2f),
            "#F2A65A" to Vector3(0.25f, 2.85f, 0.35f),
            "#C05AD9" to Vector3(-0.4f, 2.95f, 0.05f),
        )
        ornamentSpecs.forEachIndexed { i, (color, pos) ->
            val bright = pbr(color, roughness = 0.25f, metallic = 0.3f, emissive = "#FFF3C4")
            val entity = sphere(bright, 0.055f, pos)
            ornaments.add(Ornament(entity, bright, i))
            content.addEntity(entity)
        }

        // ---------- 礼物盒（可点击拆开） ----------
        val giftSpecs = listOf(
            "#D94F4F" to Vector3(-0.55f, 0.17f, 0.45f),
            "#2E8B57" to Vector3(0.55f, 0.17f, 0.4f),
            "#5B8DD9" to Vector3(-0.15f, 0.17f, -0.55f),
            "#C05AD9" to Vector3(0.35f, 0.17f, 0.0f),
            "#F2A65A" to Vector3(-0.45f, 0.17f, -0.15f),
        )
        giftSpecs.forEach { (color, pos) ->
            val mat = pbr(color, roughness = 0.55f, metallic = 0.05f)
            val giftBox = box(mat, 0.36f, 0.34f, 0.36f, pos)
            val lid = box(mat, 0.4f, 0.08f, 0.4f, Vector3(pos.x, pos.y + 0.21f, pos.z))
            val ribbonH = box(matRibbon, 0.42f, 0.36f, 0.06f, Vector3(pos.x, pos.y + 0.17f, pos.z))
            val ribbonV = box(matRibbon, 0.06f, 0.36f, 0.42f, Vector3(pos.x, pos.y + 0.17f, pos.z))
            val glow = sphere(matGlow, 0.11f, Vector3(pos.x, pos.y + 0.05f, pos.z))
            glow.enabled = false

            val gift = Gift(giftBox, lid, ribbonH, ribbonV, glow, pos)
            gifts.add(gift)

            // 交互：碰撞体 + 可交互标记
            giftBox.components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createBox(Vector3(0.36f, 0.34f, 0.36f))),
                    physicsMaterial = PhysicsMaterialResource(),
                ),
            )
            giftBox.components.set(InteractableComponent())

            content.addEntity(giftBox)
            content.addEntity(lid)
            content.addEntity(ribbonH)
            content.addEntity(ribbonV)
            content.addEntity(glow)
        }

        // ---------- 飘雪 ----------
        for (i in 1..42) {
            val pos = Vector3(
                (kotlin.random.Random.nextFloat() - 0.5f) * 7f,
                kotlin.random.Random.nextFloat() * 3.5f + 0.2f,
                (kotlin.random.Random.nextFloat() - 0.5f) * 6f,
            )
            val flake = sphere(matSnow, 0.018f, pos)
            snowflakes.add(Snowflake(flake, 0.35f + kotlin.random.Random.nextFloat() * 0.5f, pos))
            content.addEntity(flake)
        }
    }

    fun animate(content: SpatialViewContent) {
        // 星星旋转
        star?.components?.get(TransformComponent::class.java)?.let { t ->
            starYaw = (starYaw + 1.2f) % 360f
            t.setEulerAngles(EulerAngles(0f, starYaw, 0f))
        }

        // 彩球眨眼（自发光双色交替）
        val time = System.currentTimeMillis() / 1000f
        ornaments.forEach { ornament ->
            val phase = time * 2.2f + ornament.index * 0.7f
            val bright = kotlin.math.sin(phase) > 0f
            ornament.material.setEmissiveColor(
                Color4.fromSRGBHex(if (bright) "#FFF3C4" else "#3A2E18"),
            )
        }

        // 礼物拆开动画
        opening.entries.toList().forEach { (id, progress) ->
            val gift = gifts.find { it.box.id == id } ?: return@forEach
            val p = (progress + 0.02f).coerceAtMost(1f)
            opening[id] = p
            gift.lid.components?.get(TransformComponent::class.java)?.setPosition(
                Vector3(gift.home.x, gift.home.y + 0.21f + p * 0.55f, gift.home.z),
            )
            gift.glow.enabled = true
            gift.glow.components?.get(TransformComponent::class.java)?.setPosition(
                Vector3(gift.home.x, gift.home.y + 0.05f + p * 0.08f, gift.home.z),
            )
            if (p >= 1f) opening.remove(id)
        }

        // 飘雪下落（位置由数据驱动，不回读 transform）
        snowflakes.forEach { flake ->
            val nextY = flake.pos.y - flake.speed * 0.016f
            if (nextY < 0.05f) {
                flake.pos = Vector3(
                    (kotlin.random.Random.nextFloat() - 0.5f) * 7f,
                    3.6f,
                    (kotlin.random.Random.nextFloat() - 0.5f) * 6f,
                )
            } else {
                flake.pos = Vector3(flake.pos.x + flake.sway, nextY, flake.pos.z)
            }
            flake.entity.components?.get(TransformComponent::class.java)?.setPosition(flake.pos)
        }
    }

    fun dispose() {
        gifts.forEach { it.box.destroy(true) }
        opening.clear()
    }

    // ---------- 工具 ----------
    private fun pbr(
        base: String,
        roughness: Float = 0.5f,
        metallic: Float = 0f,
        emissive: String? = null,
    ): PhysicallyBasedMaterial =
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4.fromSRGBHex(base))
            setRoughness(roughness)
            setMetallic(metallic)
            if (emissive != null) setEmissiveColor(Color4.fromSRGBHex(emissive))
        }

    private fun box(
        material: com.pico.spatial.core.ecs.resource.Material,
        w: Float, h: Float, d: Float,
        pos: Vector3,
    ): Entity = entity(MeshResource.createBox(Vector3(w, h, d)), material, pos)

    private fun sphere(
        material: com.pico.spatial.core.ecs.resource.Material,
        radius: Float,
        pos: Vector3,
    ): Entity = entity(MeshResource.createSphere(radius), material, pos)

    private fun cone(
        material: com.pico.spatial.core.ecs.resource.Material,
        radius: Float,
        height: Float,
        pos: Vector3,
    ): Entity = entity(MeshResource.createCone(height, radius), material, pos)

    private fun cylinder(
        material: com.pico.spatial.core.ecs.resource.Material,
        radius: Float,
        height: Float,
        pos: Vector3,
    ): Entity = entity(MeshResource.createCylinder(height, radius), material, pos)

    private fun plane(
        material: com.pico.spatial.core.ecs.resource.Material,
        w: Float, h: Float,
        pos: Vector3,
    ): Entity =
        entity(MeshResource.createPlane(w, h), material, pos).apply {
            components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-90f, 0f, 0f))
        }

    private fun entity(
        mesh: com.pico.spatial.core.ecs.resource.MeshResource,
        material: com.pico.spatial.core.ecs.resource.Material,
        pos: Vector3,
    ): Entity {
        val e = ModelEntity(mesh = mesh, material = material)
        e.components[TransformComponent::class.java]?.setPosition(pos)
        return e
    }
}

private data class Gift(
    val box: Entity,
    val lid: Entity,
    val ribbonH: Entity,
    val ribbonV: Entity,
    val glow: Entity,
    val home: Vector3,
)

private data class Ornament(
    val entity: Entity,
    val material: PhysicallyBasedMaterial,
    val index: Int,
)

private data class Snowflake(
    val entity: Entity,
    val speed: Float,
    val sway: Float,
    var pos: Vector3,
) {
    constructor(entity: Entity, speed: Float, pos: Vector3) : this(entity, speed, 0.002f, pos)
}
