package antan.cobblemonchisel

import net.minecraft.block.BlockState
import net.minecraft.block.entity.BlockEntity
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtOps
import net.minecraft.network.listener.ClientPlayPacketListener
import net.minecraft.network.packet.Packet
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket
import net.minecraft.registry.RegistryWrapper
import net.minecraft.util.math.BlockPos
import java.util.UUID

class StatueBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(Content.STATUE_ENTITY, pos, state) {
    var data: StatueData = StatueData.DEFAULT
        private set
    var owner: UUID? = null
    var facing: Float = 0f
    var parts: List<BlockPos> = emptyList()
        private set
    var clientCache: Any? = null

    fun itemData() = data.turned(-facing)

    fun update(value: StatueData) {
        data = value
        parts = if (ChiselConfig.current.collision) Footprint.occupied(value) else emptyList()
        clientCache = null
        markDirty()
        world?.updateListeners(pos, cachedState, cachedState, 3)
    }

    override fun writeNbt(nbt: NbtCompound, registries: RegistryWrapper.WrapperLookup) {
        super.writeNbt(nbt, registries)
        StatueData.CODEC.encodeStart(NbtOps.INSTANCE, data).result().ifPresent { nbt.put("statue", it) }
        owner?.let { nbt.putUuid("owner", it) }
        nbt.putFloat("facing", facing)
        nbt.putLongArray("parts", parts.map { it.asLong() }.toLongArray())
    }

    override fun readNbt(nbt: NbtCompound, registries: RegistryWrapper.WrapperLookup) {
        super.readNbt(nbt, registries)
        nbt.get("statue")?.let { element ->
            StatueData.CODEC.parse(NbtOps.INSTANCE, element).result().ifPresent { data = it }
        }
        facing = nbt.getFloat("facing")
        owner = if (nbt.containsUuid("owner")) nbt.getUuid("owner") else null
        parts = nbt.getLongArray("parts").map { BlockPos.fromLong(it) }
        clientCache = null
    }

    override fun toUpdatePacket(): Packet<ClientPlayPacketListener> = BlockEntityUpdateS2CPacket.create(this)

    override fun toInitialChunkDataNbt(registries: RegistryWrapper.WrapperLookup): NbtCompound = createNbt(registries)
}

class StatuePartBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(Content.PART_ENTITY, pos, state) {
    var core: BlockPos = pos
        private set

    fun link(value: BlockPos) {
        core = value.toImmutable()
        markDirty()
        world?.updateListeners(pos, cachedState, cachedState, 3)
    }

    override fun writeNbt(nbt: NbtCompound, registries: RegistryWrapper.WrapperLookup) {
        super.writeNbt(nbt, registries)
        nbt.putLong("core", core.asLong())
    }

    override fun readNbt(nbt: NbtCompound, registries: RegistryWrapper.WrapperLookup) {
        super.readNbt(nbt, registries)
        if (nbt.contains("core")) core = BlockPos.fromLong(nbt.getLong("core"))
    }

    override fun toUpdatePacket(): Packet<ClientPlayPacketListener> = BlockEntityUpdateS2CPacket.create(this)

    override fun toInitialChunkDataNbt(registries: RegistryWrapper.WrapperLookup): NbtCompound = createNbt(registries)
}
