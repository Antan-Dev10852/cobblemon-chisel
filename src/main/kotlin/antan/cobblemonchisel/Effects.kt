package antan.cobblemonchisel

import net.minecraft.block.Blocks
import net.minecraft.particle.BlockStateParticleEffect
import net.minecraft.particle.ParticleTypes
import net.minecraft.server.world.ServerWorld
import net.minecraft.sound.SoundCategory
import net.minecraft.sound.SoundEvents
import net.minecraft.util.math.BlockPos
import net.minecraft.world.World

object Effects {
    fun chisel(world: World, pos: BlockPos, data: StatueData) {
        if (!ChiselConfig.current.effects || world !is ServerWorld) return
        val box = Footprint.box(data)
        val x = pos.x + 0.5 + data.offsetX
        val y = pos.y + data.offsetY + box.lengthY / 2
        val z = pos.z + 0.5 + data.offsetZ
        val spread = (box.lengthX / 2).coerceAtMost(3.0)
        val rise = (box.lengthY / 3).coerceAtMost(3.0)
        val count = (20 + box.lengthY * 8).toInt().coerceAtMost(120)
        world.spawnParticles(BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.STONE.defaultState), x, y, z, count, spread, rise, spread, 0.05)
        world.spawnParticles(ParticleTypes.CRIT, x, y, z, count / 3, spread, rise, spread, 0.1)
        world.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundCategory.BLOCKS, 1f, 1f)
    }
}
