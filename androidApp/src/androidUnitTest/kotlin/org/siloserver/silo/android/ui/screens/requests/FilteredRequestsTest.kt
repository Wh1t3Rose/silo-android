package org.siloserver.silo.android.ui.screens.requests

import org.siloserver.silo.common.filters.FilteredRequestsViewModel
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.siloserver.silo.model.request.DiscoveryQuery
import org.siloserver.silo.network.api.DefaultRequestsApi
import org.siloserver.silo.network.apiv2.ApiV2Gate
import org.siloserver.silo.repository.RequestsRepository
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FilteredRequestsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(qualifiers = "w840dp-h900dp")
    fun foldWidthChangeAndVerticalPaging() {
        val width = mutableStateOf(360.dp)
        val client = HttpClient(MockEngine { request ->
            val page = request.url.parameters["page"]!!.toInt()
            val items = (1..20).joinToString(",") {
                val id = (page - 1) * 20 + it
                """{"media_type":"movie","tmdb_id":$id,"title":"Title $id"}"""
            }
            respond("""{"page":$page,"total_pages":2,"results":[$items]}""")
        })
        try {
            val vm = FilteredRequestsViewModel(RequestsRepository(DefaultRequestsApi(client, ApiV2Gate.Unrestricted)))
            compose.setContent {
                MaterialTheme {
                    Box(Modifier.width(width.value)) { FilteredRequests(vm, {}, {}) }
                }
            }
            compose.runOnIdle { vm.show(DiscoveryQuery()) }
            fun awaitPosters(count: Int) {
                compose.waitUntil(10000) {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    vm.titles.size >= count
                }
                compose.waitForIdle()
            }
            fun top(id: Int) = compose.onNodeWithText("Title $id").fetchSemanticsNode().boundsInRoot.top
            awaitPosters(20)
            compose.mainClock.advanceTimeByFrame()
            assertEquals(top(1), top(2))
            assertTrue(top(3) > top(1))
            compose.runOnIdle { width.value = 800.dp }
            compose.waitForIdle()
            assertEquals(top(1), top(5))
            assertTrue(top(6) > top(1))
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(19)
            awaitPosters(40)
            compose.runOnIdle {
                assertEquals((1..40).toList(), vm.titles.map { it.tmdbId })
                assertEquals(null, vm.next)
                vm.leave()
            }
        } finally { client.close() }
    }

    @Test fun filterSheetAndSparsePages() {
        val client = HttpClient(MockEngine { request ->
            val page = request.url.parameters["page"]?.toInt()
            when (page) {
                null -> respond("""{"items":[{"id":337,"name":"Disney+"}]}""")
                1 -> respond("""{"page":1,"total_pages":3,"results":[]}""")
                2 -> respond("""{"page":2,"total_pages":3,"results":[{"media_type":"movie","tmdb_id":1,"title":"First"}]}""")
                else -> respond("""{"page":3,"total_pages":3,"results":[{"media_type":"movie","tmdb_id":1,"title":"First"},{"media_type":"movie","tmdb_id":2,"title":"Second"}]}""")
            }
        })
        try {
            val vm = FilteredRequestsViewModel(RequestsRepository(DefaultRequestsApi(client, ApiV2Gate.Unrestricted)))
            compose.setContent { MaterialTheme { FilteredRequests(vm, {}, {}) } }
            compose.runOnIdle { vm.show(DiscoveryQuery()) }
            fun settle() {
                compose.waitUntil(10000) {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    !vm.loading
                }
                compose.waitForIdle()
                assertEquals(null, vm.error, "Titles so far: ${vm.titles.size}, next page: ${vm.next}")
            }
            settle()
            if (vm.next != null) {
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(vm.titles.size)
                settle()
            }
            compose.runOnIdle { assertEquals(listOf(1, 2), vm.titles.map { it.tmdbId }) }
            compose.onNodeWithText("Filters").performClick()
            val chip = compose.onNodeWithText("Animation")
            chip.performScrollTo()
            compose.waitForIdle()
            val before = chip.fetchSemanticsNode().boundsInRoot
            chip.performClick()
            compose.waitForIdle()
            assertEquals(before, chip.fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithText("PG").performScrollTo().performClick()
            compose.onNodeWithText("Show results · 2 filters").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Movie filters").assertDoesNotExist()
            compose.onNodeWithText("Filters (2)").performClick()
            compose.onNodeWithText("Reset").performClick()
            compose.onNodeWithContentDescription("Discard changes").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Movie filters").assertDoesNotExist()
            compose.onNodeWithText("Filters (2)").assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(setOf(16), vm.filters.genres.keys)
                assertEquals(setOf("PG"), vm.filters.ratings)
            }
            compose.onNodeWithText("Series").performClick()
            compose.runOnIdle { assertEquals(0, vm.filters.count) }
            compose.onNodeWithText("Movies").performClick()
            compose.runOnIdle { assertEquals(2, vm.filters.count); vm.leave() }
        } finally { client.close() }
    }
}
