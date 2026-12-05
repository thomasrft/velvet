package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import java.util.Locale

val KIDS_DISCOVER_GENRES = listOf(
    "Family",
    "Animation",
    "Adventure",
    "Fantasy",
    "Comedy"
)

object KidsContentFilter {

    private val blockedGenres = setOf(
        "horror", "crime", "thriller", "war", "adult", "erotica",
        "film-noir", "biography", "history"
    )

    private val matureTitleMarkers = listOf(
        "south park", "rick and morty", "family guy", "american dad",
        "bojack horseman", "hazbin hotel", "helluva boss", "invincible",
        "attack on titan", "chainsaw man", "cyberpunk", "edgerunners",
        "berserk", "jujutsu kaisen", "demon slayer", "tokyo ghoul",
        "death note", "archer", "big mouth", "sausage party",
        "castlevania", "arcane", "blue eye samurai", "fool night",
        "beavis", "robot chicken", "smiling friends", "devilman",
        "evangelion", "solo leveling", "vinland saga", "parasyte",
        "hellsing", "goblin slayer", "mushoku tensei", "the boys",
        "squid game", "deadpool", "joker", "game of thrones",
        "breaking bad", "euphoria", "the simpsons", "futurama"
    )

    private val matureKeywords = listOf(
        "serial killer", "drug cartel", "prostitut", "erotic",
        "slaughter", "gore", "nsfw", "murder", "homicide"
    )

    fun isKidSafe(preview: MetaPreview): Boolean = isKidSafe(
        name = preview.name,
        type = preview.type,
        genres = preview.genres,
        description = preview.description
    )

    fun isKidSafe(detail: MetaDetail): Boolean = isKidSafe(
        name = detail.name,
        type = detail.type,
        genres = detail.genres,
        description = detail.description
    )

    fun isKidSafe(
        name: String,
        type: String,
        genres: List<String>,
        description: String? = null
    ): Boolean {
        val lowerName = name.lowercase(Locale.ROOT)
        if (matureTitleMarkers.any { lowerName.contains(it) }) {
            return false
        }

        val lowerDesc = description.orEmpty().lowercase(Locale.ROOT)
        if (lowerDesc.isNotBlank() && matureKeywords.any { lowerDesc.contains(it) }) {
            return false
        }

        val normGenres = genres.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
        if (normGenres.isEmpty()) {
            return false
        }

        if (normGenres.any { it in blockedGenres }) {
            return false
        }

        if ("mystery" in normGenres && "family" !in normGenres) {
            return false
        }

        if ("family" !in normGenres && "animation" !in normGenres) {
            return false
        }

        if (type == "series" && "family" !in normGenres) {
            if (("sci-fi" in normGenres || "drama" in normGenres) &&
                "comedy" !in normGenres && "adventure" !in normGenres
            ) {
                return false
            }
        }

        return true
    }
}
