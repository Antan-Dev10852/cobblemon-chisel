package antan.cobblemonchisel.client

import antan.cobblemonchisel.CobblemonChisel
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class PrefsData(
    var favorites: MutableList<String> = mutableListOf(),
    var recent: MutableList<String> = mutableListOf(),
    var recentLimit: Int = 20
)

object ClientPrefs {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path get() = FabricLoader.getInstance().configDir.resolve("cobblemonchisel_client.json")
    var data = PrefsData()
        private set

    fun load() {
        try {
            if (Files.exists(path)) data = gson.fromJson(Files.readString(path), PrefsData::class.java) ?: PrefsData()
        } catch (e: Exception) {
            CobblemonChisel.LOGGER.error("Could not load client preferences", e)
        }
    }

    private fun save() {
        try {
            Files.writeString(path, gson.toJson(data))
        } catch (e: Exception) {
            CobblemonChisel.LOGGER.error("Could not save client preferences", e)
        }
    }

    fun toggleFavorite(id: String) {
        if (!data.favorites.remove(id)) data.favorites.add(id)
        save()
    }

    fun remember(id: String) {
        data.recent.remove(id)
        data.recent.add(0, id)
        while (data.recent.size > data.recentLimit.coerceAtLeast(0)) data.recent.removeAt(data.recent.lastIndex)
        save()
    }
}
