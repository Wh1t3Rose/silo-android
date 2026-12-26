package org.siloserver.silo.model.request

import kotlin.test.*
import kotlinx.serialization.json.Json

class DiscoveryQueryTest {
    @Test fun familyMovie() {
        val q = DiscoveryQuery(
            from = "2010-01-01", to = "2024-12-31", genres = mapOf(16 to "Animation"),
            providers = mapOf(337 to "Disney+"), ratings = setOf("G", "PG"), minScore = 7f,
        )
        val params = q.parameters(2)
        assertEquals(5, q.count)
        assertNull(q.validationError())
        assertEquals(listOf("G", "PG"), params.filter { it.first == "ratings" }.map { it.second })
        assertTrue(params.containsAll(listOf("page" to "2", "genres" to "16", "providers" to "337", "min_score" to "7.0")))
        assertFalse(params.any { it.first == "max_score" })
    }

    @Test fun tvRequest() {
        val q = DiscoveryQuery(
            kind = "series", region = "CA", studios = mapOf(3 to "Pixar"), networks = mapOf(49 to "HBO"),
            sort = "release_date", ascending = true, hideAvailable = true,
            minMinutes = "20", maxMinutes = "40", votes = "50", language = "fr",
        )
        val params = q.parameters(1).toMap()
        assertEquals("49", params["networks"])
        assertEquals("series", params["media_type"])
        assertEquals("20", params["min_runtime"])
        assertEquals("3", params["studios"])
        assertEquals("true", params["ascending"])
        assertEquals("CA", params["region"])
        assertEquals("fr", params["language"])
        assertFalse(params.containsKey("hideAvailable"))
        assertFalse(q.copy(kind = "movie").parameters(1).toMap().containsKey("networks"))
    }

    @Test fun validateRanges() {
        assertNotNull(DiscoveryQuery(from = "2025-01-01", to = "2024-12-01").validationError())
        assertNotNull(DiscoveryQuery(minMinutes = "80", maxMinutes = "65").validationError())
        assertNotNull(DiscoveryQuery(minMinutes = "0").validationError())
        assertNotNull(DiscoveryQuery(votes = "10000001").validationError())
        assertNotNull(DiscoveryQuery(minScore = 9f, maxScore = 7f).validationError())
        assertEquals(0, DiscoveryQuery().count)
    }

    @Test fun optionsAndNetworks() {
        val json = Json { ignoreUnknownKeys = true }
        val response = json.decodeFromString<DiscoveryChoices>(
            """{"items":[{"id":337,"name":"Disney+","logo_path":"/logo.png"},{"tmdb_id":49,"display_name":"HBO","slug":"hbo"}],"total":2}""",
        )
        assertEquals("/logo.png", response.items.first().logo)
        assertEquals(49, response.items.last().networkId)
        assertEquals("HBO", response.items.last().networkName)
    }

    @Test fun paginationHonorsLimits() {
        assertEquals(2, nextFilteredPage(1, 100))
        assertNull(nextFilteredPage(1, 0))
        assertNull(nextFilteredPage(3, 3))
        assertNull(nextFilteredPage(500, 1300))
    }
}
