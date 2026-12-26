package org.siloserver.silo.network.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import org.siloserver.silo.model.request.*
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.network.apiv2.ApiV2Gate
import kotlin.test.*

class DiscoveryTransportTest {
    @Test fun combinedFiltersUseRepeatedParametersAndSiloCards() = runTest {
        val client = HttpClient(MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/v2/requests/discover/filter", request.url.encodedPath)
            assertEquals(listOf("16", "35"), request.url.parameters.getAll("genres"))
            assertEquals(listOf("8", "337"), request.url.parameters.getAll("providers"))
            assertEquals("movie", request.url.parameters["media_type"])
            assertEquals("2", request.url.parameters["page"])
            respond("""{"page":2,"total_pages":4,"total_results":65,"results":[{"media_type":"movie","tmdb_id":99,"title":"Sample","poster_path":"/art.jpg","availability":"available","request":{}}]}""")
        })
        try {
            val api = DefaultRequestsApi(client, ApiV2Gate.Unrestricted)
            val query = DiscoveryQuery(genres = mapOf(16 to "Animation", 35 to "Comedy"), providers = mapOf(8 to "Netflix", 337 to "Disney+"))
            val page = assertIs<ApiResult.Success<RequestMediaPage>>(api.filtered(query, 2)).data
            assertEquals(4, page.totalPages)
            assertEquals(99, page.results.single().tmdbId)
            assertEquals(RequestAvailability.Available, page.results.single().availability)
        } finally { client.close() }
    }

    @Test fun regionalChoicesAndStudioSearch() = runTest {
        val client = HttpClient(MockEngine { r ->
            assertEquals("/api/v2/requests/discover/options", r.url.encodedPath)
            assertEquals("series", r.url.parameters["media_type"])
            assertEquals("US", r.url.parameters["region"])
            if (r.url.parameters["studio"] == null) {
                respond("""{"items":[{"id":337,"name":"Disney+","logo_path":"/service.png"}]}""")
            } else {
                assertEquals("Studio A & B", r.url.parameters["studio"])
                respond("""{"items":[{"id":2,"name":"Studio A & B"}]}""")
            }
        })
        try {
            val api = DefaultRequestsApi(client, ApiV2Gate.Unrestricted)
            val providers = assertIs<ApiResult.Success<DiscoveryChoices>>(api.choices("series", "US")).data
            assertEquals("/service.png", providers.items.single().logo)
            val studios = assertIs<ApiResult.Success<DiscoveryChoices>>(api.choices("series", "US", "Studio A & B")).data
            assertEquals(2, studios.items.single().id)
        } finally { client.close() }
    }
}
