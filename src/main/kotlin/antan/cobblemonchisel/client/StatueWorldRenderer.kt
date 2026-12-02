package antan.cobblemonchisel.client

import antan.cobblemonchisel.ChiselConfig
import antan.cobblemonchisel.CobblemonChisel
import antan.cobblemonchisel.Content
import antan.cobblemonchisel.Footprint
import antan.cobblemonchisel.StatueBlockEntity
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
import net.minecraft.client.MinecraftClient
import net.minecraft.client.render.LightmapTextureManager
import net.minecraft.client.render.VertexConsumerProvider
import net.minecraft.client.render.WorldRenderer
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories
import net.minecraft.client.util.math.MatrixStack
import net.minecraft.util.Util
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.Vec3d

object StatueWorldRenderer {
    private val statues = LinkedHashSet<StatueBlockEntity>()
    private var lastReport = 0L

    fun register() {
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register { entity, _ ->
            if (entity is StatueBlockEntity) statues.add(entity)
        }
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { entity, _ ->
            if (entity is StatueBlockEntity) statues.remove(entity)
        }
        when (ChiselConfig.current.renderMode) {
            "block_entity" -> BlockEntityRendererFactories.register(Content.STATUE_ENTITY) { StatueBlockRenderer() }
            "late" -> WorldRenderEvents.AFTER_TRANSLUCENT.register { renderAll(it, true) }
            else -> WorldRenderEvents.AFTER_ENTITIES.register { renderAll(it, false) }
        }
        WorldRenderEvents.END.register { report(it) }
    }

    private fun limit(): Int {
        val view = MinecraftClient.getInstance().options.clampedViewDistance * 16
        val maximum = ChiselConfig.current.maxStatueDistance
        return if (maximum > 0) minOf(maximum, view) else view
    }

    private fun inRange(entity: StatueBlockEntity, camera: Vec3d): Boolean {
        val box = Footprint.box(entity.data).offset(Vec3d.of(entity.pos))
        val reach = limit() + maxOf(box.lengthX, box.lengthY) + 16
        return maxOf(Math.abs(box.center.x - camera.x), Math.abs(box.center.z - camera.z)) <= reach
    }

    fun draw(entity: StatueBlockEntity, tickDelta: Float, matrices: MatrixStack, consumers: VertexConsumerProvider, light: Int) {
        val world = entity.world ?: return
        val config = ChiselConfig.current
        val data = entity.data
        val state = entity.clientCache as? FloatingState ?: FloatingState().also { entity.clientCache = it }
        val lit = brightest(entity, light)
        val ticks = if (data.frozen || !config.animationsEnabled) {
            data.frame
        } else {
            val phase = Math.floorMod(entity.pos.asLong(), 200L)
            (Math.floorMod(world.time + phase, 24000L) + tickDelta) * config.animationSpeed
        }
        matrices.push()
        matrices.translate(0.5 + data.offsetX, data.offsetY.toDouble(), 0.5 + data.offsetZ)
        StatueModelRenderer.renderStatue(data, state, ticks, matrices, consumers, lit)
        matrices.pop()
    }

    private fun brightest(entity: StatueBlockEntity, base: Int): Int {
        val world = entity.world ?: return base
        val box = Footprint.box(entity.data).offset(Vec3d.of(entity.pos))
        var block = LightmapTextureManager.getBlockLightCoordinates(base)
        var sky = LightmapTextureManager.getSkyLightCoordinates(base)
        listOf(BlockPos.ofFloored(box.center), BlockPos.ofFloored(box.center.x, box.maxY + 0.5, box.center.z)).forEach {
            val sample = WorldRenderer.getLightmapCoordinates(world, it)
            block = maxOf(block, LightmapTextureManager.getBlockLightCoordinates(sample))
            sky = maxOf(sky, LightmapTextureManager.getSkyLightCoordinates(sample))
        }
        return LightmapTextureManager.pack(block, sky)
    }

    private fun renderAll(context: WorldRenderContext, flush: Boolean) {
        val world = context.world()
        val matrices = context.matrixStack() ?: return
        val immediate = MinecraftClient.getInstance().bufferBuilders.entityVertexConsumers
        val consumers = if (flush) immediate else context.consumers() ?: return
        val camera = context.camera().pos
        val tickDelta = context.tickCounter().getTickDelta(false)
        statues.forEach { entity ->
            if (entity.isRemoved || entity.world !== world || !inRange(entity, camera)) return@forEach
            matrices.push()
            matrices.translate(entity.pos.x - camera.x, entity.pos.y - camera.y, entity.pos.z - camera.z)
            draw(entity, tickDelta, matrices, consumers, WorldRenderer.getLightmapCoordinates(world, entity.pos))
            matrices.pop()
        }
        if (flush) immediate.draw()
    }

    private fun report(context: WorldRenderContext) {
        val config = ChiselConfig.current
        if (!config.debugRendering) return
        val now = Util.getMeasuringTimeMs()
        if (now - lastReport < 5000L) return
        lastReport = now
        val camera = context.camera().pos
        CobblemonChisel.LOGGER.info("Statue debug: mode={} tracked={} limit={}", config.renderMode, statues.size, limit())
        statues.forEach {
            CobblemonChisel.LOGGER.info(
                "Statue debug: {} at {} distance={} inRange={} removed={}",
                it.data.species,
                it.pos.toShortString(),
                Math.sqrt(it.pos.getSquaredDistance(camera)).toInt(),
                inRange(it, camera),
                it.isRemoved
            )
        }
    }
}
