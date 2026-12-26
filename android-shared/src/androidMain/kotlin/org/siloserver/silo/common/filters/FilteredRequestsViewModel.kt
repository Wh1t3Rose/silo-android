package org.siloserver.silo.common.filters

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.siloserver.silo.model.request.*
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.repository.RequestsRepository
import org.siloserver.silo.repository.applyingRequestEvent

class FilteredRequestsViewModel(private val repository: RequestsRepository) : ViewModel() {
    var active by mutableStateOf(false)
        private set
    var filters by mutableStateOf(DiscoveryQuery())
        private set
    var draft by mutableStateOf<DiscoveryQuery?>(null)
    var titles by mutableStateOf(emptyList<RequestMediaResult>())
        private set
    var revision by mutableStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var next by mutableStateOf<Int?>(null)
        private set
    private val previous = mutableMapOf<String, DiscoveryQuery>()
    private val seen = mutableSetOf<Pair<String, Int>>()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            repository.lastUpdate.drop(1).filterNotNull().collect { event ->
                titles = titles.applyingRequestEvent(event)
            }
        }
        viewModelScope.launch {
            repository.lastFollow.drop(1).filterNotNull().collect { event ->
                titles = titles.applyingFollowUpdate(event)
            }
        }
    }

    fun leave() {
        draft = null
        active = false
        job?.cancel()
        loading = false
    }

    fun select(kind: String) {
        if (!active || filters.kind != kind) {
            show(previous[kind] ?: DiscoveryQuery(kind = kind, region = filters.region))
        }
    }

    fun show(query: DiscoveryQuery) {
        draft = null
        job?.cancel()
        revision++
        filters = query
        previous[query.kind] = query
        active = true
        titles = emptyList()
        seen.clear()
        next = 1
        loading = false
        load()
    }

    suspend fun choices(q: DiscoveryQuery, studio: String? = null, networks: Boolean = false) =
        repository.choices(q.kind, q.region, studio, networks)

    fun load() {
        if (loading || !active || next == null) return
        val query = filters
        loading = true
        error = null
        job = viewModelScope.launch {
            // A page can be empty after profile limits, exact certifications or local hiding.
            // Bound each batch so a very narrow filter cannot drain hundreds of requests.
            repeat(6) {
                val page = next ?: return@repeat
                val result = repository.filtered(query, page)
                ensureActive()
                when (result) {
                    is ApiResult.Success -> {
                        val fresh = result.data.results.filter {
                            (!query.hideAvailable || it.availability != RequestAvailability.Available) &&
                                seen.add(it.mediaType to it.tmdbId)
                        }
                        titles = titles + fresh
                        next = nextFilteredPage(page, result.data.totalPages)
                        if (fresh.isNotEmpty() || next == null) {
                            loading = false
                            return@launch
                        }
                    }
                    else -> {
                        error = when ((result as? ApiResult.Error)?.code) {
                            404, 405 -> "This server needs the Silo Requests filters update. Discover is still available."
                            401, 403 -> "Check your sign-in and this profile’s Requests permissions."
                            400, 422 -> "The server couldn’t apply these filters. Check the selected options."
                            429 -> "Too many searches. Please wait a moment and retry."
                            else -> "Couldn’t load titles. Check your connection and try again."
                        }
                        loading = false
                        return@launch
                    }
                }
            }
            error = "No new matches in these pages. Continue searching?"
            loading = false
        }
    }
}
