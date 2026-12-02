package antan.cobblemonchisel

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.util.Identifier

data class StatueData(
    val species: String,
    val aspects: List<String>,
    val scale: Float,
    val yaw: Float,
    val offsetX: Float,
    val offsetY: Float,
    val offsetZ: Float,
    val pose: String,
    val frozen: Boolean,
    val frame: Float,
    val pedestal: String = ""
) {
    fun speciesId(): Identifier? = Identifier.tryParse(species)

    fun turned(degrees: Float) = copy(yaw = (((yaw + degrees) % 360f) + 360f) % 360f)

    fun resolveSpecies() = speciesId()?.let { PokemonSpecies.getByIdentifier(it) }

    fun sanitized(config: ChiselConfig) = copy(
        aspects = aspects.filter { it.isNotBlank() && it.length <= 64 }.distinct().take(32),
        scale = finite(scale, 1f).coerceIn(config.minScale, config.maxScale),
        yaw = ((finite(yaw, 0f) % 360f) + 360f) % 360f,
        offsetX = finite(offsetX, 0f).coerceIn(-config.maxHorizontalOffset, config.maxHorizontalOffset),
        offsetY = finite(offsetY, 0f).coerceIn(config.minVerticalOffset, config.maxVerticalOffset),
        offsetZ = finite(offsetZ, 0f).coerceIn(-config.maxHorizontalOffset, config.maxHorizontalOffset),
        pose = pose.take(64),
        pedestal = if (pedestal in config.pedestalBlocks) pedestal else "",
        frame = finite(frame, 0f).coerceIn(0f, config.maxFrameTicks.toFloat())
    )

    private fun finite(value: Float, fallback: Float) = if (value.isFinite()) value else fallback

    companion object {
        val DEFAULT = StatueData("cobblemon:bulbasaur", emptyList(), 1f, 0f, 0f, 0f, 0f, "", false, 0f, "")

        val CODEC: Codec<StatueData> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("species").forGetter(StatueData::species),
                Codec.STRING.listOf().fieldOf("aspects").forGetter(StatueData::aspects),
                Codec.FLOAT.fieldOf("scale").forGetter(StatueData::scale),
                Codec.FLOAT.fieldOf("yaw").forGetter(StatueData::yaw),
                Codec.FLOAT.fieldOf("offset_x").forGetter(StatueData::offsetX),
                Codec.FLOAT.fieldOf("offset_y").forGetter(StatueData::offsetY),
                Codec.FLOAT.fieldOf("offset_z").forGetter(StatueData::offsetZ),
                Codec.STRING.fieldOf("pose").forGetter(StatueData::pose),
                Codec.BOOL.fieldOf("frozen").forGetter(StatueData::frozen),
                Codec.FLOAT.fieldOf("frame").forGetter(StatueData::frame),
                Codec.STRING.optionalFieldOf("pedestal", "").forGetter(StatueData::pedestal)
            ).apply(instance, ::StatueData)
        }
    }
}
