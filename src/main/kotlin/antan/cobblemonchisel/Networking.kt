package antan.cobblemonchisel

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.RegistryByteBuf
import net.minecraft.network.codec.PacketCodec
import net.minecraft.network.packet.CustomPayload
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.sound.SoundCategory
import net.minecraft.sound.SoundEvents
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.Vec3d
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.NbtCompound

private fun RegistryByteBuf.writeData(data: StatueData) {
    writeNbt(StatueData.CODEC.encodeStart(NbtOps.INSTANCE, data).result().orElseThrow())
}

private fun RegistryByteBuf.readData(): StatueData {
    val nbt: NbtCompound = readNbt() ?: return StatueData.DEFAULT
    return StatueData.CODEC.parse(NbtOps.INSTANCE, nbt).result().orElse(StatueData.DEFAULT)
}

data class Limits(
    val minScale: Float,
    val maxScale: Float,
    val horizontal: Float,
    val minVertical: Float,
    val maxVertical: Float,
    val maxFrame: Int,
    val blacklist: List<String>,
    val pedestals: List<String>
)

data class OpenPayload(val pos: BlockPos?, val data: StatueData, val limits: Limits) : CustomPayload {
    override fun getId() = ID

    companion object {
        val ID = CustomPayload.Id<OpenPayload>(CobblemonChisel.id("open"))
        val CODEC: PacketCodec<RegistryByteBuf, OpenPayload> = PacketCodec.of(
            { value, buf ->
                buf.writeBoolean(value.pos != null)
                value.pos?.let { buf.writeBlockPos(it) }
                buf.writeData(value.data)
                buf.writeFloat(value.limits.minScale)
                buf.writeFloat(value.limits.maxScale)
                buf.writeFloat(value.limits.horizontal)
                buf.writeFloat(value.limits.minVertical)
                buf.writeFloat(value.limits.maxVertical)
                buf.writeVarInt(value.limits.maxFrame)
                buf.writeVarInt(value.limits.blacklist.size)
                value.limits.blacklist.forEach { buf.writeString(it) }
                buf.writeVarInt(value.limits.pedestals.size)
                value.limits.pedestals.forEach { buf.writeString(it) }
            },
            { buf ->
                val pos = if (buf.readBoolean()) buf.readBlockPos() else null
                val data = buf.readData()
                val limits = Limits(
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readVarInt(),
                    List(buf.readVarInt()) { buf.readString() },
                    List(buf.readVarInt()) { buf.readString() }
                )
                OpenPayload(pos, data, limits)
            }
        )
    }
}

data class ConfirmPayload(val pos: BlockPos?, val data: StatueData) : CustomPayload {
    override fun getId() = ID

    companion object {
        val ID = CustomPayload.Id<ConfirmPayload>(CobblemonChisel.id("confirm"))
        val CODEC: PacketCodec<RegistryByteBuf, ConfirmPayload> = PacketCodec.of(
            { value, buf ->
                buf.writeBoolean(value.pos != null)
                value.pos?.let { buf.writeBlockPos(it) }
                buf.writeData(value.data)
            },
            { buf ->
                val pos = if (buf.readBoolean()) buf.readBlockPos() else null
                ConfirmPayload(pos, buf.readData())
            }
        )
    }
}

data class RotatePayload(val reverse: Boolean) : CustomPayload {
    override fun getId() = ID

    companion object {
        val ID = CustomPayload.Id<RotatePayload>(CobblemonChisel.id("rotate"))
        val CODEC: PacketCodec<RegistryByteBuf, RotatePayload> = PacketCodec.of(
            { value, buf -> buf.writeBoolean(value.reverse) },
            { buf -> RotatePayload(buf.readBoolean()) }
        )
    }
}

object Networking {
    fun register() {
        PayloadTypeRegistry.playS2C().register(OpenPayload.ID, OpenPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(ConfirmPayload.ID, ConfirmPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(RotatePayload.ID, RotatePayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(RotatePayload.ID) { payload, context ->
            rotate(context.player(), payload.reverse)
        }
        ServerPlayNetworking.registerGlobalReceiver(ConfirmPayload.ID) { payload, context ->
            confirm(context.player(), payload)
        }
    }

    private fun message(player: ServerPlayerEntity, key: String) {
        player.sendMessage(Text.translatable("message.cobblemonchisel.$key"), true)
    }

    private fun rotate(player: ServerPlayerEntity, reverse: Boolean) {
        val stack = player.mainHandStack
        if (!stack.isOf(Content.STATUE_ITEM)) return
        val data = stack.get(Content.STATUE_DATA) ?: return
        val config = ChiselConfig.current
        val step = if (reverse) -config.rotationStep else config.rotationStep
        val rotated = data.copy(yaw = data.yaw + step).sanitized(config)
        stack.set(Content.STATUE_DATA, rotated)
        player.sendMessage(Text.translatable("message.cobblemonchisel.rotated", rotated.yaw.toInt()), true)
    }

    fun open(player: ServerPlayerEntity, statue: StatueBlockEntity?) {
        val config = ChiselConfig.current
        if (config.creativeOnlyCreate && !player.isCreative) return message(player, "creative")
        if (statue != null && !Permissions.canModify(player, statue)) return message(player, "not_owner")
        val limits = Limits(
            config.minScale,
            config.maxScale,
            config.maxHorizontalOffset,
            config.minVerticalOffset,
            config.maxVerticalOffset,
            config.maxFrameTicks,
            config.speciesBlacklist,
            config.pedestalBlocks
        )
        ServerPlayNetworking.send(player, OpenPayload(statue?.pos, statue?.data ?: StatueData.DEFAULT, limits))
    }

    private fun confirm(player: ServerPlayerEntity, payload: ConfirmPayload) {
        val config = ChiselConfig.current
        if (!player.isAlive || player.isSpectator) return
        if (config.creativeOnlyCreate && !player.isCreative) return message(player, "creative")
        if (!player.mainHandStack.isOf(Content.CHISEL) && !player.offHandStack.isOf(Content.CHISEL)) return
        val data = payload.data.sanitized(config)
        val species = data.resolveSpecies() ?: return message(player, "unknown_species")
        if (!species.implemented || data.species in config.speciesBlacklist) return message(player, "unknown_species")
        val pos = payload.pos
        if (pos == null) {
            player.inventory.offerOrDrop(Content.stackOf(data))
            if (config.effects) {
                player.playSoundToPlayer(SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundCategory.PLAYERS, 1f, 1f)
            }
            return message(player, "created")
        }
        val world = player.serverWorld
        if (!world.isChunkLoaded(pos)) return
        val statue = world.getBlockEntity(pos) as? StatueBlockEntity ?: return
        val reach = 16.0 + Footprint.box(statue.data).lengthY * 2
        if (player.squaredDistanceTo(Vec3d.ofCenter(pos)) > reach * reach) return
        if (!world.canPlayerModifyAt(player, pos) || !Permissions.canModify(player, statue)) return message(player, "not_owner")
        if (!Footprint.fits(world, pos, data)) return message(player, "no_space")
        if (Footprint.obstructed(world, pos, data)) return message(player, "obstructed")
        Footprint.moveAside(world, pos, data)
        Footprint.clear(world, pos, statue.parts)
        statue.update(data)
        Footprint.fill(world, pos, data)
        Effects.chisel(world, pos, data)
    }
}
