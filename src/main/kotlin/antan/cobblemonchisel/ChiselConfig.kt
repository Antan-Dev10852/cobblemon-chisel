package antan.cobblemonchisel

import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class ChiselConfig(
    var creativeOnlyCreate: Boolean = true,
    var creativeOnlyPlace: Boolean = true,
    var creativeOnlyBreak: Boolean = true,
    var ownerOnly: Boolean = true,
    var operatorLevel: Int = 2,
    var dropOnBreak: Boolean = true,
    var rotateWithPlayer: Boolean = true,
    var rotationSnap: Float = 45f,
    var collision: Boolean = true,
    var moveEntitiesOutOfWay: Boolean = true,
    var airPlacement: Boolean = true,
    var minScale: Float = 0.1f,
    var maxScale: Float = 10f,
    var maxHorizontalOffset: Float = 0.5f,
    var minVerticalOffset: Float = -0.5f,
    var maxVerticalOffset: Float = 1f,
    var maxHitboxBlocks: Int = 4096,
    var maxFrameTicks: Int = 200,
    var speciesBlacklist: List<String> = emptyList(),
    var maxStatueDistance: Int = 0,
    var renderMode: String = "world",
    var debugRendering: Boolean = false,
    var animationsEnabled: Boolean = true,
    var animationSpeed: Float = 1f,
    var listIcons: Boolean = true,
    var itemModels: Boolean = true,
    var rotationStep: Float = 15f,
    var ghostPreview: Boolean = true,
    var ghostOpacity: Float = 0.5f,
    var effects: Boolean = true,
    var pedestalHeight: Float = 0.25f,
    var pedestalBlocks: List<String> = listOf(
        "minecraft:smooth_stone",
        "minecraft:polished_andesite",
        "minecraft:polished_deepslate",
        "minecraft:quartz_block",
        "minecraft:gold_block",
        "minecraft:oak_planks"
    )
) {
    companion object {
        var current = ChiselConfig()
            private set

        fun load() {
            val gson = GsonBuilder().setPrettyPrinting().create()
            val path = FabricLoader.getInstance().configDir.resolve("cobblemonchisel.json")
            try {
                if (Files.exists(path)) {
                    current = gson.fromJson(Files.readString(path), ChiselConfig::class.java) ?: ChiselConfig()
                }
                current.minScale = current.minScale.coerceAtLeast(0.05f)
                current.maxScale = current.maxScale.coerceAtLeast(current.minScale)
                Files.writeString(path, gson.toJson(current))
            } catch (e: Exception) {
                CobblemonChisel.LOGGER.error("Could not load config", e)
            }
        }
    }
}
