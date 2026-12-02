package antan.cobblemonchisel

import net.minecraft.entity.player.PlayerEntity
import net.minecraft.util.hit.BlockHitResult
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.Direction
import net.minecraft.util.math.Vec3d

object AirPlacement {
    fun target(player: PlayerEntity): BlockHitResult {
        val point = player.eyePos.add(player.rotationVector.multiply(player.blockInteractionRange))
        val pos = BlockPos.ofFloored(point)
        return BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false)
    }
}
