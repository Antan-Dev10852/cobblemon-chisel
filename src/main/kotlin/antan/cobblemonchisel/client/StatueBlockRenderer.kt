package antan.cobblemonchisel.client

import antan.cobblemonchisel.ChiselConfig
import antan.cobblemonchisel.Footprint
import net.minecraft.util.math.Vec3d
import antan.cobblemonchisel.StatueBlockEntity
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState
import net.minecraft.client.render.VertexConsumerProvider
import net.minecraft.client.render.block.entity.BlockEntityRenderer
import net.minecraft.client.util.math.MatrixStack

class StatueBlockRenderer : BlockEntityRenderer<StatueBlockEntity> {
    override fun render(entity: StatueBlockEntity, tickDelta: Float, matrices: MatrixStack, vertexConsumers: VertexConsumerProvider, light: Int, overlay: Int) {
        val world = entity.world ?: return
        val config = ChiselConfig.current
        val data = entity.data
        val state = entity.clientCache as? FloatingState ?: FloatingState().also { entity.clientCache = it }
        val ticks = if (data.frozen || !config.animationsEnabled) {
            data.frame
        } else {
            val phase = Math.floorMod(entity.pos.asLong(), 200L)
            (Math.floorMod(world.time + phase, 24000L) + tickDelta) * config.animationSpeed
        }
        matrices.push()
        matrices.translate(0.5 + data.offsetX, data.offsetY.toDouble(), 0.5 + data.offsetZ)
        StatueModelRenderer.renderStatue(data, state, ticks, matrices, vertexConsumers, light)
        matrices.pop()
    }

    override fun rendersOutsideBoundingBox(blockEntity: StatueBlockEntity) = true

    override fun getRenderDistance() = ChiselConfig.current.renderDistance

    override fun isInRenderDistance(blockEntity: StatueBlockEntity, pos: Vec3d): Boolean {
        val box = Footprint.box(blockEntity.data).offset(Vec3d.of(blockEntity.pos))
        val reach = getRenderDistance() + maxOf(box.lengthX, box.lengthY)
        return box.center.squaredDistanceTo(pos) <= reach * reach
    }
}
