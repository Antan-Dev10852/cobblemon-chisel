package antan.cobblemonchisel

import net.minecraft.entity.LivingEntity
import net.minecraft.util.math.Vec3d
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.Box
import net.minecraft.util.math.MathHelper
import net.minecraft.util.shape.VoxelShape
import net.minecraft.util.shape.VoxelShapes
import net.minecraft.world.World

object Footprint {
    private const val EPSILON = 1.0E-4

    fun width(data: StatueData): Float {
        val species = data.resolveSpecies() ?: return 1f
        val form = species.getForm(data.aspects.toSet())
        return (form.hitbox.width() * form.baseScale * data.scale).coerceAtLeast(0.125f)
    }

    fun pedestalHeight(data: StatueData): Float =
        if (data.pedestal.isEmpty()) 0f else ChiselConfig.current.pedestalHeight.coerceIn(0.0625f, 2f)

    fun box(data: StatueData): Box {
        var width = 1.0
        var height = 1.0
        val species = data.resolveSpecies()
        if (species != null) {
            val form = species.getForm(data.aspects.toSet())
            width = (form.hitbox.width() * form.baseScale * data.scale).toDouble()
            height = (form.hitbox.height() * form.baseScale * data.scale).toDouble()
        }
        width = width.coerceAtLeast(0.125)
        height = height.coerceAtLeast(0.125) + pedestalHeight(data)
        val x = 0.5 + data.offsetX
        val y = data.offsetY.toDouble()
        val z = 0.5 + data.offsetZ
        return Box(x - width / 2, y, z - width / 2, x + width / 2, y + height, z + width / 2)
    }

    fun shape(data: StatueData, relative: BlockPos): VoxelShape {
        val box = box(data).offset(-relative.x.toDouble(), -relative.y.toDouble(), -relative.z.toDouble())
        val minX = box.minX.coerceAtLeast(0.0)
        val minY = box.minY.coerceAtLeast(0.0)
        val minZ = box.minZ.coerceAtLeast(0.0)
        val maxX = box.maxX.coerceAtMost(1.0)
        val maxY = box.maxY.coerceAtMost(1.0)
        val maxZ = box.maxZ.coerceAtMost(1.0)
        if (maxX - minX <= EPSILON || maxY - minY <= EPSILON || maxZ - minZ <= EPSILON) return VoxelShapes.empty()
        return VoxelShapes.cuboid(minX, minY, minZ, maxX, maxY, maxZ)
    }

    fun occupied(data: StatueData): List<BlockPos> {
        val box = box(data)
        val result = ArrayList<BlockPos>()
        val xs = MathHelper.floor(box.minX + EPSILON)..MathHelper.floor(box.maxX - EPSILON)
        val ys = MathHelper.floor(box.minY.coerceAtLeast(0.0) + EPSILON)..MathHelper.floor(box.maxY - EPSILON)
        val zs = MathHelper.floor(box.minZ + EPSILON)..MathHelper.floor(box.maxZ - EPSILON)
        for (x in xs) for (y in ys) for (z in zs) {
            if (x != 0 || y != 0 || z != 0) result.add(BlockPos(x, y, z))
        }
        return result
    }

    private fun cells(data: StatueData): List<BlockPos>? {
        val box = box(data)
        val volume = (box.lengthX + 2) * (box.lengthY + 2) * (box.lengthZ + 2)
        if (volume > ChiselConfig.current.maxHitboxBlocks * 8.0) return null
        return occupied(data).takeIf { it.size <= ChiselConfig.current.maxHitboxBlocks }
    }

    private fun overlapping(world: World, core: BlockPos, data: StatueData): List<LivingEntity> {
        if (!ChiselConfig.current.collision) return emptyList()
        val area = box(data).offset(core.x.toDouble(), core.y.toDouble(), core.z.toDouble())
        return world.getOtherEntities(null, area) { it is LivingEntity && !it.isSpectator }.filterIsInstance<LivingEntity>()
    }

    fun obstructed(world: World, core: BlockPos, data: StatueData): Boolean {
        val entities = overlapping(world, core, data)
        if (!ChiselConfig.current.moveEntitiesOutOfWay) return entities.isNotEmpty()
        return entities.any { escape(world, core, data, it) == null }
    }

    private fun escape(world: World, core: BlockPos, data: StatueData, entity: LivingEntity): Vec3d? {
        val area = box(data).offset(core.x.toDouble(), core.y.toDouble(), core.z.toDouble())
        val body = entity.boundingBox
        val half = body.lengthX / 2 + 0.05
        val options = listOf(
            Vec3d(area.minX - half, entity.y, entity.z),
            Vec3d(area.maxX + half, entity.y, entity.z),
            Vec3d(entity.x, entity.y, area.minZ - half),
            Vec3d(entity.x, entity.y, area.maxZ + half),
            Vec3d(entity.x, area.maxY + 0.05, entity.z)
        )
        return options.sortedBy { it.squaredDistanceTo(entity.pos) }.firstOrNull {
            world.worldBorder.contains(BlockPos.ofFloored(it)) && world.isSpaceEmpty(entity, body.offset(it.subtract(entity.pos)))
        }
    }

    fun moveAside(world: World, core: BlockPos, data: StatueData) {
        if (!ChiselConfig.current.moveEntitiesOutOfWay) return
        overlapping(world, core, data).forEach { entity ->
            escape(world, core, data, entity)?.let {
                entity.stopRiding()
                entity.requestTeleport(it.x, it.y, it.z)
            }
        }
    }

    fun fits(world: World, core: BlockPos, data: StatueData): Boolean {
        if (!ChiselConfig.current.collision) return true
        val cells = cells(data) ?: return false
        return cells.all {
            val pos = core.add(it)
            if (!world.isInBuildLimit(pos) || !world.worldBorder.contains(pos)) return@all false
            val part = world.getBlockEntity(pos) as? StatuePartBlockEntity
            part?.core == core || world.getBlockState(pos).isReplaceable
        }
    }

    fun fill(world: World, core: BlockPos, data: StatueData) {
        if (!ChiselConfig.current.collision) return
        cells(data)?.forEach {
            val pos = core.add(it)
            world.setBlockState(pos, Content.PART_BLOCK.defaultState, 2)
            (world.getBlockEntity(pos) as? StatuePartBlockEntity)?.link(core)
        }
    }

    fun clear(world: World, core: BlockPos, parts: List<BlockPos>) {
        parts.forEach {
            val pos = core.add(it)
            if ((world.getBlockEntity(pos) as? StatuePartBlockEntity)?.core == core) {
                world.removeBlock(pos, false)
            }
        }
    }
}
