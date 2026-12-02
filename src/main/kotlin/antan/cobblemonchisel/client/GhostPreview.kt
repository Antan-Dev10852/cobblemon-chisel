package antan.cobblemonchisel.client

import antan.cobblemonchisel.AirPlacement
import antan.cobblemonchisel.ChiselConfig
import antan.cobblemonchisel.Content
import antan.cobblemonchisel.Facing
import antan.cobblemonchisel.Footprint
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
import net.minecraft.client.MinecraftClient
import net.minecraft.client.render.WorldRenderer
import net.minecraft.item.ItemPlacementContext
import net.minecraft.util.Hand
import net.minecraft.util.hit.BlockHitResult
import net.minecraft.util.hit.HitResult

object GhostPreview {
    private var state = FloatingState()
    private var last: Any? = null

    fun register() {
        WorldRenderEvents.AFTER_ENTITIES.register { render(it) }
    }

    private fun render(context: WorldRenderContext) {
        val config = ChiselConfig.current
        if (!config.ghostPreview) return
        val client = MinecraftClient.getInstance()
        val player = client.player ?: return
        val stack = player.mainHandStack
        if (!stack.isOf(Content.STATUE_ITEM)) return
        var data = stack.get(Content.STATUE_DATA) ?: return
        val target = client.crosshairTarget ?: return
        val hit = when {
            target.type == HitResult.Type.BLOCK -> target as BlockHitResult
            target.type == HitResult.Type.MISS && config.airPlacement -> AirPlacement.target(player)
            else -> return
        }
        val matrices = context.matrixStack() ?: return
        val consumers = context.consumers() ?: return
        data = data.turned(Facing.of(player))
        val placement = ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit)
        val pos = placement.blockPos
        val world = context.world()
        val valid = placement.canPlace() && Footprint.fits(world, pos, data) && !Footprint.obstructed(world, pos, data)
        if (last != data) {
            last = data
            state = FloatingState()
        }
        val alpha = (config.ghostOpacity.coerceIn(0.1f, 1f) * 254).toInt()
        val tint = (alpha shl 24) or (if (valid) 0xFFFFFF else 0xFF5050)
        val camera = context.camera().pos
        matrices.push()
        matrices.translate(pos.x + 0.5 + data.offsetX - camera.x, pos.y + data.offsetY - camera.y, pos.z + 0.5 + data.offsetZ - camera.z)
        val light = WorldRenderer.getLightmapCoordinates(world, pos)
        StatueModelRenderer.renderStatue(data, state, data.frame, matrices, consumers, light, tint)
        matrices.pop()
    }
}
