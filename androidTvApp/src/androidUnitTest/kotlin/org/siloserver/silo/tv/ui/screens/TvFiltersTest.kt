package org.siloserver.silo.tv.ui.screens

import android.app.Application
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.tv.material3.MaterialTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.siloserver.silo.common.filters.FilteredRequestsViewModel
import org.siloserver.silo.model.request.DiscoveryQuery
import org.siloserver.silo.network.api.DefaultRequestsApi
import org.siloserver.silo.network.apiv2.ApiV2Gate
import org.siloserver.silo.repository.RequestsRepository
import org.siloserver.silo.tv.ui.screens.requests.TvFilteredRequests
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w960dp-h540dp-land-mdpi")
class TvFiltersTest {
    @get:Rule val compose = createComposeRule()

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w960dp-h540dp-land-television-mdpi-notouch-dpad")
    @Test fun requestsApplyAndPage() {
        val client = HttpClient(MockEngine { request ->
            val page = request.url.parameters["page"]!!.toInt()
            val items = (1..24).joinToString(",") {
                val id = (page - 1) * 24 + it
                """{"media_type":"movie","tmdb_id":$id,"title":"Title $id"}"""
            }
            respond("""{"page":$page,"total_pages":2,"results":[$items]}""")
        })
        try {
            val vm = FilteredRequestsViewModel(RequestsRepository(DefaultRequestsApi(client, ApiV2Gate.Unrestricted)))
            compose.setContent {
                MaterialTheme {
                    if (vm.active) TvFilteredRequests(vm, 1, {}, {}, {})
                }
            }
            compose.runOnIdle { vm.show(DiscoveryQuery()) }
            fun awaitTitles(n: Int) {
                compose.waitUntil(10000) {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    vm.titles.size >= n
                }
                compose.waitForIdle()
            }
            awaitTitles(24)
            compose.onNodeWithText("Movies").assertIsFocused()
            repeat(4) { compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionRight) } }
            compose.onNodeWithText("Filters  ·  0").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
            compose.onNodeWithText("Genres").assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
            compose.onNodeWithText("Action").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
            compose.onNodeWithText("Apply  ·  1").performClick()
            awaitTitles(24)
            compose.runOnIdle { assertEquals(setOf(28), vm.filters.genres.keys) }
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(23)
            awaitTitles(48)
            compose.onNodeWithText("Series").performClick()
            compose.runOnIdle { assertEquals("series", vm.filters.kind) }
            compose.onNodeWithText("Movies").performClick()
            compose.runOnIdle { assertEquals(setOf(28), vm.filters.genres.keys) }
            compose.onNodeWithText("Discover").performClick()
            compose.runOnIdle { assertTrue(!vm.active) }
        } finally {
            client.close()
        }
    }
}
