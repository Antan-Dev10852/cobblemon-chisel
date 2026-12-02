package antan.cobblemonchisel

import net.fabricmc.api.ModInitializer
import net.minecraft.util.Identifier
import org.slf4j.LoggerFactory

object CobblemonChisel : ModInitializer {
    const val MOD_ID = "cobblemonchisel"
    val LOGGER = LoggerFactory.getLogger(MOD_ID)

    fun id(path: String): Identifier = Identifier.of(MOD_ID, path)

    override fun onInitialize() {
        ChiselConfig.load()
        Content.register()
        Networking.register()
        Permissions.register()
    }
}
