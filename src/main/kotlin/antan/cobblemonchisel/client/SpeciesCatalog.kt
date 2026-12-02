package antan.cobblemonchisel.client

import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.api.pokemon.feature.ChoiceSpeciesFeatureProvider
import com.cobblemon.mod.common.api.pokemon.feature.FlagSpeciesFeatureProvider
import com.cobblemon.mod.common.api.pokemon.feature.SpeciesFeatures
import com.cobblemon.mod.common.pokemon.Species

data class CatalogEntry(
    val id: String,
    val species: Species,
    val name: String,
    val dex: Int,
    val types: List<String>,
    val generation: String
)

data class FormChoice(val name: String, val aspects: List<String>)

object SpeciesCatalog {
    private val generationPattern = Regex("gen\\d+[a-z]*")

    fun entries(blacklist: List<String>): List<CatalogEntry> = PokemonSpecies.species
        .filter { it.implemented && it.resourceIdentifier.toString() !in blacklist }
        .map { species ->
            CatalogEntry(
                species.resourceIdentifier.toString(),
                species,
                species.translatedName.string,
                species.nationalPokedexNumber,
                listOfNotNull(species.primaryType.name, species.secondaryType?.name).map { it.lowercase() },
                species.labels.firstOrNull { generationPattern.matches(it) } ?: ""
            )
        }

    fun forms(species: Species): List<FormChoice> {
        val result = mutableListOf(FormChoice("Normal", emptyList()))
        species.forms.forEach {
            if (it.aspects.isNotEmpty()) result.add(FormChoice(it.name, it.aspects.toList()))
        }
        return result
    }

    fun variants(species: Species): List<String> {
        val result = mutableListOf("")
        runCatching {
            SpeciesFeatures.getFeaturesFor(species).forEach { provider ->
                when (provider) {
                    is ChoiceSpeciesFeatureProvider -> result.addAll(provider.getAllAspects())
                    is FlagSpeciesFeatureProvider -> result.addAll(provider.keys)
                }
            }
        }
        return result.filter { it != "shiny" }.distinct()
    }
}
