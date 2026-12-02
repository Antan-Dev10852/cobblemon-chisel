package antan.cobblemonchisel.client

import antan.cobblemonchisel.StatueBlockEntity
import net.minecraft.client.render.VertexConsumerProvider
import net.minecraft.client.render.block.entity.BlockEntityRenderer
import net.minecraft.client.util.math.MatrixStack

class StatueBlockRenderer : BlockEntityRenderer<StatueBlockEntity> {
    override fun render(entity: StatueBlockEntity, tickDelta: Float, matrices: MatrixStack, vertexConsumers: VertexConsumerProvider, light: Int, overlay: Int) {
        StatueWorldRenderer.draw(entity, tickDelta, matrices, vertexConsumers, light)
    }

    override fun rendersOutsideBoundingBox(blockEntity: StatueBlockEntity) = true

    override fun getRenderDistance() = 1024
}
