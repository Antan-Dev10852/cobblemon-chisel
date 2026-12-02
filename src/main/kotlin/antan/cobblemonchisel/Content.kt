package antan.cobblemonchisel

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup
import net.minecraft.block.AbstractBlock
import net.minecraft.block.entity.BlockEntityType
import net.minecraft.block.piston.PistonBehavior
import net.minecraft.component.ComponentType
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.network.codec.PacketCodecs
import net.minecraft.registry.Registries
import net.minecraft.registry.Registry
import net.minecraft.text.Text

object Content {
    val STATUE_DATA: ComponentType<StatueData> = Registry.register(
        Registries.DATA_COMPONENT_TYPE,
        CobblemonChisel.id("statue"),
        ComponentType.builder<StatueData>()
            .codec(StatueData.CODEC)
            .packetCodec(PacketCodecs.codec(StatueData.CODEC))
            .build()
    )

    private fun settings() = AbstractBlock.Settings.create()
        .strength(-1f, 3600000f)
        .nonOpaque()
        .dropsNothing()
        .dynamicBounds()
        .pistonBehavior(PistonBehavior.BLOCK)
        .solidBlock { _, _, _ -> false }
        .suffocates { _, _, _ -> false }
        .blockVision { _, _, _ -> false }

    val STATUE_BLOCK: StatueBlock = Registry.register(Registries.BLOCK, CobblemonChisel.id("statue"), StatueBlock(settings()))
    val PART_BLOCK: StatuePartBlock = Registry.register(Registries.BLOCK, CobblemonChisel.id("statue_part"), StatuePartBlock(settings()))

    val STATUE_ENTITY: BlockEntityType<StatueBlockEntity> = Registry.register(
        Registries.BLOCK_ENTITY_TYPE,
        CobblemonChisel.id("statue"),
        BlockEntityType.Builder.create(::StatueBlockEntity, STATUE_BLOCK).build(null)
    )
    val PART_ENTITY: BlockEntityType<StatuePartBlockEntity> = Registry.register(
        Registries.BLOCK_ENTITY_TYPE,
        CobblemonChisel.id("statue_part"),
        BlockEntityType.Builder.create(::StatuePartBlockEntity, PART_BLOCK).build(null)
    )

    val CHISEL: Item = Registry.register(Registries.ITEM, CobblemonChisel.id("pokemon_chisel"), ChiselItem(Item.Settings().maxCount(1)))
    val STATUE_ITEM: StatueItem = Registry.register(Registries.ITEM, CobblemonChisel.id("statue"), StatueItem(STATUE_BLOCK, Item.Settings()))

    fun stackOf(data: StatueData) = ItemStack(STATUE_ITEM).also { it.set(STATUE_DATA, data) }

    fun register() {
        Registry.register(
            Registries.ITEM_GROUP,
            CobblemonChisel.id("main"),
            FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.cobblemonchisel"))
                .icon { ItemStack(CHISEL) }
                .entries { _, entries -> entries.add(CHISEL) }
                .build()
        )
    }
}
