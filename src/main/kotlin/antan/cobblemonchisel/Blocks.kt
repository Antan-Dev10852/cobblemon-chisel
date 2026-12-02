package antan.cobblemonchisel

import com.mojang.serialization.MapCodec
import net.minecraft.block.Block
import net.minecraft.block.BlockRenderType
import net.minecraft.block.BlockState
import net.minecraft.block.BlockWithEntity
import net.minecraft.block.ShapeContext
import net.minecraft.block.entity.BlockEntity
import net.minecraft.entity.player.PlayerEntity
import net.minecraft.item.ItemStack
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.util.ActionResult
import net.minecraft.util.hit.BlockHitResult
import net.minecraft.util.math.BlockPos
import net.minecraft.util.shape.VoxelShape
import net.minecraft.util.shape.VoxelShapes
import net.minecraft.world.BlockView
import net.minecraft.world.World
import net.minecraft.world.WorldView

private val FALLBACK_SHAPE: VoxelShape = VoxelShapes.cuboid(0.25, 0.0, 0.25, 0.75, 0.5, 0.75)

private fun statueOf(world: BlockView, pos: BlockPos): StatueBlockEntity? {
    return when (val entity = world.getBlockEntity(pos)) {
        is StatueBlockEntity -> entity
        is StatuePartBlockEntity -> world.getBlockEntity(entity.core) as? StatueBlockEntity
        else -> null
    }
}

private fun outline(world: BlockView, pos: BlockPos): VoxelShape {
    val statue = statueOf(world, pos) ?: return FALLBACK_SHAPE
    val shape = Footprint.shape(statue.data, pos.subtract(statue.pos))
    return if (shape.isEmpty && pos == statue.pos) FALLBACK_SHAPE else shape
}

private fun collision(world: BlockView, pos: BlockPos): VoxelShape {
    if (!ChiselConfig.current.collision) return VoxelShapes.empty()
    val statue = statueOf(world, pos) ?: return VoxelShapes.empty()
    return Footprint.shape(statue.data, pos.subtract(statue.pos))
}

private fun edit(world: World, pos: BlockPos, player: PlayerEntity): ActionResult {
    if (!player.mainHandStack.isOf(Content.CHISEL)) return ActionResult.PASS
    if (world.isClient) return ActionResult.SUCCESS
    val statue = statueOf(world, pos) ?: return ActionResult.PASS
    if (player is ServerPlayerEntity) Networking.open(player, statue)
    return ActionResult.CONSUME
}

private fun pick(world: WorldView, pos: BlockPos): ItemStack {
    val statue = statueOf(world, pos) ?: return ItemStack.EMPTY
    return Content.stackOf(statue.itemData())
}

private fun drop(world: World, statue: StatueBlockEntity) {
    if (ChiselConfig.current.dropOnBreak) {
        Block.dropStack(world, statue.pos, Content.stackOf(statue.itemData()))
    }
}

class StatueBlock(settings: Settings) : BlockWithEntity(settings) {
    override fun getCodec(): MapCodec<out BlockWithEntity> = CODEC

    override fun createBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = StatueBlockEntity(pos, state)

    override fun getRenderType(state: BlockState) = BlockRenderType.INVISIBLE

    override fun getAmbientOcclusionLightLevel(state: BlockState, world: BlockView, pos: BlockPos) = 1f

    override fun isTransparent(state: BlockState, world: BlockView, pos: BlockPos) = true

    override fun getOpacity(state: BlockState, world: BlockView, pos: BlockPos) = 0

    override fun getCullingShape(state: BlockState, world: BlockView, pos: BlockPos): VoxelShape = VoxelShapes.empty()

    override fun getOutlineShape(state: BlockState, world: BlockView, pos: BlockPos, context: ShapeContext) = outline(world, pos)

    override fun getCollisionShape(state: BlockState, world: BlockView, pos: BlockPos, context: ShapeContext) = collision(world, pos)

    override fun onUse(state: BlockState, world: World, pos: BlockPos, player: PlayerEntity, hit: BlockHitResult) = edit(world, pos, player)

    override fun calcBlockBreakingDelta(state: BlockState, player: PlayerEntity, world: BlockView, pos: BlockPos) =
        if (ChiselConfig.current.creativeOnlyBreak) super.calcBlockBreakingDelta(state, player, world, pos) else 0.05f

    override fun getPickStack(world: WorldView, pos: BlockPos, state: BlockState) = pick(world, pos)

    override fun onBreak(world: World, pos: BlockPos, state: BlockState, player: PlayerEntity): BlockState {
        if (!world.isClient) statueOf(world, pos)?.let {
            Effects.chisel(world, pos, it.data)
            drop(world, it)
        }
        return super.onBreak(world, pos, state, player)
    }

    override fun onStateReplaced(state: BlockState, world: World, pos: BlockPos, newState: BlockState, moved: Boolean) {
        val parts = if (!state.isOf(newState.block)) (world.getBlockEntity(pos) as? StatueBlockEntity)?.parts else null
        super.onStateReplaced(state, world, pos, newState, moved)
        if (!world.isClient && parts != null) Footprint.clear(world, pos, parts)
    }

    companion object {
        val CODEC: MapCodec<StatueBlock> = createCodec(::StatueBlock)
    }
}

class StatuePartBlock(settings: Settings) : BlockWithEntity(settings) {
    override fun getCodec(): MapCodec<out BlockWithEntity> = CODEC

    override fun createBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = StatuePartBlockEntity(pos, state)

    override fun getRenderType(state: BlockState) = BlockRenderType.INVISIBLE

    override fun getAmbientOcclusionLightLevel(state: BlockState, world: BlockView, pos: BlockPos) = 1f

    override fun isTransparent(state: BlockState, world: BlockView, pos: BlockPos) = true

    override fun getOpacity(state: BlockState, world: BlockView, pos: BlockPos) = 0

    override fun getCullingShape(state: BlockState, world: BlockView, pos: BlockPos): VoxelShape = VoxelShapes.empty()

    override fun getOutlineShape(state: BlockState, world: BlockView, pos: BlockPos, context: ShapeContext) = outline(world, pos)

    override fun getCollisionShape(state: BlockState, world: BlockView, pos: BlockPos, context: ShapeContext) = collision(world, pos)

    override fun onUse(state: BlockState, world: World, pos: BlockPos, player: PlayerEntity, hit: BlockHitResult) = edit(world, pos, player)

    override fun calcBlockBreakingDelta(state: BlockState, player: PlayerEntity, world: BlockView, pos: BlockPos) =
        if (ChiselConfig.current.creativeOnlyBreak) super.calcBlockBreakingDelta(state, player, world, pos) else 0.05f

    override fun getPickStack(world: WorldView, pos: BlockPos, state: BlockState) = pick(world, pos)

    override fun onBreak(world: World, pos: BlockPos, state: BlockState, player: PlayerEntity): BlockState {
        val result = super.onBreak(world, pos, state, player)
        if (!world.isClient) {
            statueOf(world, pos)?.let {
                Effects.chisel(world, it.pos, it.data)
                drop(world, it)
                world.removeBlock(it.pos, false)
            }
        }
        return result
    }

    companion object {
        val CODEC: MapCodec<StatuePartBlock> = createCodec(::StatuePartBlock)
    }
}
