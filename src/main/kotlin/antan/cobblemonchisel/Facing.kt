package antan.cobblemonchisel

import net.minecraft.entity.player.PlayerEntity

object Facing {
    fun of(player: PlayerEntity): Float {
        val config = ChiselConfig.current
        if (!config.rotateWithPlayer) return 0f
        var yaw = player.yaw + 180f
        if (config.rotationSnap > 0f) yaw = Math.round(yaw / config.rotationSnap) * config.rotationSnap
        return ((yaw % 360f) + 360f) % 360f
    }
}
