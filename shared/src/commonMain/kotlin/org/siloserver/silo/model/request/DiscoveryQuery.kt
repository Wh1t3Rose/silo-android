package org.siloserver.silo.model.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DiscoveryChoice(
    val id: Int = 0,
    val name: String = "",
    @SerialName("logo_path") val logo: String? = null,
    @SerialName("tmdb_id") val networkId: Int = 0,
    @SerialName("display_name") val networkName: String = "",
)

@Serializable
data class DiscoveryChoices(val items: List<DiscoveryChoice> = emptyList())

data class DiscoveryQuery(
    val kind: String = "movie",
    val sort: String = "popularity",
    val ascending: Boolean = false,
    val region: String = "US",
    val from: String = "",
    val to: String = "",
    val language: String = "",
    val providers: Map<Int, String> = emptyMap(),
    val studios: Map<Int, String> = emptyMap(),
    val networks: Map<Int, String> = emptyMap(),
    val genres: Map<Int, String> = emptyMap(),
    val ratings: Set<String> = emptySet(),
    val minScore: Float = 0f,
    val maxScore: Float = 10f,
    val votes: String = "",
    val minMinutes: String = "",
    val maxMinutes: String = "",
    val hideAvailable: Boolean = false,
) {
    val count: Int get() = listOf(
        from.isNotEmpty() || to.isNotEmpty(), language.isNotEmpty(), providers.isNotEmpty(),
        studios.isNotEmpty(), networks.isNotEmpty(), genres.isNotEmpty(), ratings.isNotEmpty(),
        minScore > 0 || maxScore < 10, votes.isNotEmpty(), minMinutes.isNotEmpty() || maxMinutes.isNotEmpty(),
        hideAvailable,
    ).count { it }

    fun validationError(): String? = when {
        to.isNotEmpty() && from > to -> "The start date must be on or before the end date."
        maxScore < 0.1f || minScore > maxScore -> "Set the upper score to at least 0.1 and above or equal to the lower score."
        votes.isNotEmpty() && votes.toIntOrNull() !in 0..10000000 -> "Use a vote count from 0 to 10,000,000."
        listOf(minMinutes, maxMinutes).any { it.isNotEmpty() && it.toIntOrNull() !in 1..9999 } -> "Runtime must be 1–9,999 minutes."
        (minMinutes.toIntOrNull() ?: 1) > (maxMinutes.toIntOrNull() ?: 9999) -> "Minimum runtime exceeds maximum runtime."
        else -> null
    }

    fun parameters(page: Int): List<Pair<String, String>> = buildList {
        fun field(key: String, value: String) { if (value.isNotBlank()) add(key to value) }
        field("media_type", kind)
        field("region", region)
        field("sort", sort)
        field("ascending", ascending.toString())
        field("from", from)
        field("to", to)
        field("language", language)
        genres.keys.forEach { field("genres", it.toString()) }
        studios.keys.forEach { field("studios", it.toString()) }
        providers.keys.forEach { field("providers", it.toString()) }
        if (kind == "series") networks.keys.forEach { field("networks", it.toString()) }
        ratings.forEach { field("ratings", it) }
        if (minScore > 0) field("min_score", minScore.toString())
        if (maxScore < 10) field("max_score", maxScore.toString())
        field("min_votes", votes)
        field("min_runtime", minMinutes)
        field("max_runtime", maxMinutes)
        field("page", page.toString())
    }
}

fun nextFilteredPage(page: Int, total: Int): Int? =
    (page + 1).takeIf { it <= minOf(500, total) }
