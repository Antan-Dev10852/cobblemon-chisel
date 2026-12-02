package antan.cobblemonchisel

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.minecraft.entity.player.PlayerEntity
import net.minecraft.util.math.BlockPos
import net.minecraft.world.World

object Permissions {
    fun canModify(player: PlayerEntity, statue: StatueBlockEntity): Boolean {
        val config = ChiselConfig.current
        if (!player.canModifyBlocks()) return false
        if (!config.ownerOnly || player.hasPermissionLevel(config.operatorLevel)) return true
        return statue.owner == player.uuid
    }

    fun coreAt(world: World, pos: BlockPos): StatueBlockEntity? {
        return when (val entity = world.getBlockEntity(pos)) {
            is StatueBlockEntity -> entity
            is StatuePartBlockEntity -> world.getBlockEntity(entity.core) as? StatueBlockEntity
            else -> null
        }
    }

    fun register() {
        PlayerBlockBreakEvents.BEFORE.register { world, player, pos, _, _ ->
            val statue = coreAt(world, pos) ?: return@register true
            if (world.isClient) return@register true
            (!ChiselConfig.current.creativeOnlyBreak || player.isCreative) && canModify(player, statue)
        }
    }
}
