package antan.cobblemonchisel

import net.minecraft.block.Block
import net.minecraft.entity.player.PlayerEntity
import net.minecraft.item.BlockItem
import net.minecraft.item.Item
import net.minecraft.item.ItemPlacementContext
import net.minecraft.item.ItemStack
import net.minecraft.item.tooltip.TooltipType
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.ActionResult
import net.minecraft.util.Formatting
import net.minecraft.util.Hand
import net.minecraft.util.TypedActionResult
import net.minecraft.world.World

class ChiselItem(settings: Settings) : Item(settings) {
    override fun use(world: World, user: PlayerEntity, hand: Hand): TypedActionResult<ItemStack> {
        val stack = user.getStackInHand(hand)
        if (!world.isClient && user is ServerPlayerEntity) Networking.open(user, null)
        return TypedActionResult.success(stack, world.isClient)
    }
}

class StatueItem(block: Block, settings: Settings) : BlockItem(block, settings) {
    override fun place(context: ItemPlacementContext): ActionResult {
        val player = context.player ?: return ActionResult.FAIL
        val config = ChiselConfig.current
        val world = context.world
        if (!world.isClient && config.creativeOnlyPlace && !player.isCreative) {
            player.sendMessage(Text.translatable("message.cobblemonchisel.creative"), true)
            return ActionResult.FAIL
        }
        val stored = context.stack.get(Content.STATUE_DATA) ?: return ActionResult.FAIL
        var data = stored.sanitized(config)
        val facing = Facing.of(player)
        data = data.turned(facing)
        val pos = context.blockPos.toImmutable()
        if (!world.isClient && !Footprint.fits(world, pos, data)) {
            player.sendMessage(Text.translatable("message.cobblemonchisel.no_space"), true)
            return ActionResult.FAIL
        }
        if (!world.isClient && Footprint.obstructed(world, pos, data)) {
            player.sendMessage(Text.translatable("message.cobblemonchisel.obstructed"), true)
            return ActionResult.FAIL
        }
        val result = super.place(context)
        if (result.isAccepted && !world.isClient) {
            val statue = world.getBlockEntity(pos) as? StatueBlockEntity ?: return result
            statue.owner = player.uuid
            statue.facing = facing
            Footprint.moveAside(world, pos, data)
            statue.update(data)
            Footprint.fill(world, pos, data)
            Effects.chisel(world, pos, data)
        }
        return result
    }

    override fun use(world: World, user: PlayerEntity, hand: Hand): TypedActionResult<ItemStack> {
        val stack = user.getStackInHand(hand)
        if (!ChiselConfig.current.airPlacement) return TypedActionResult.pass(stack)
        val hit = AirPlacement.target(user)
        if (!world.isInBuildLimit(hit.blockPos) || !world.canPlayerModifyAt(user, hit.blockPos) || !user.canModifyBlocks()) {
            return TypedActionResult.fail(stack)
        }
        val result = place(ItemPlacementContext(user, hand, stack, hit))
        return if (result.isAccepted) TypedActionResult.success(stack, world.isClient) else TypedActionResult.fail(stack)
    }

    override fun getName(stack: ItemStack): Text {
        val species = stack.get(Content.STATUE_DATA)?.resolveSpecies() ?: return super.getName(stack)
        return Text.translatable("item.cobblemonchisel.statue.named", species.translatedName)
    }

    override fun appendTooltip(stack: ItemStack, context: Item.TooltipContext, tooltip: MutableList<Text>, type: TooltipType) {
        val data = stack.get(Content.STATUE_DATA) ?: return
        tooltip.add(Text.translatable("tooltip.cobblemonchisel.scale", String.format("%.2f", data.scale)).formatted(Formatting.GRAY))
        tooltip.add(Text.translatable("tooltip.cobblemonchisel.rotation", data.yaw.toInt()).formatted(Formatting.GRAY))
        if (data.aspects.isNotEmpty()) {
            tooltip.add(Text.literal(data.aspects.joinToString(", ")).formatted(Formatting.DARK_AQUA))
        }
    }
}
