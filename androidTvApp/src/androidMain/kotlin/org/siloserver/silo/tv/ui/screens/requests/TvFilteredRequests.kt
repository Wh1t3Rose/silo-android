package org.siloserver.silo.tv.ui.screens.requests

import org.siloserver.silo.tv.ui.focus.TvObservedFocusResult
import org.siloserver.silo.tv.ui.focus.requestTvContentInitialFocus
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import org.siloserver.silo.common.filters.*
import org.siloserver.silo.model.request.DiscoveryQuery
import org.siloserver.silo.model.request.RequestMediaResult
import org.siloserver.silo.network.ApiResult
import org.siloserver.silo.tv.ui.components.*
import org.siloserver.silo.tv.ui.theme.TvSkyline
import java.time.LocalDate
import java.util.Locale

@Composable
internal fun RequestTabs(vm: FilteredRequestsViewModel, modifier: Modifier, focus: FocusRequester? = null) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterButton("Discover", selected = !vm.active) { vm.leave() }
        for ((kind, name) in listOf("movie" to "Movies", "series" to "Series")) {
            val active = vm.active && vm.filters.kind == kind
            FilterButton(name, if (active && focus != null) Modifier.focusRequester(focus) else Modifier,
                selected = active) { vm.select(kind) }
        }
    }
}

@Composable
internal fun TvFilteredRequests(
    vm: FilteredRequestsViewModel, focusRequest: Int, onFocused: () -> Unit,
    onFocusFailed: () -> Unit, open: (RequestMediaResult) -> Unit,
) {
    val q = vm.filters
    val tab = remember { FocusRequester() }
    val card = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    var restore by rememberSaveable { mutableIntStateOf(-1) }
    val scroll = rememberLazyGridState()
    val titles = remember(vm.titles) { vm.titles.filterTvRequestResults() }
    val sort = mapOf("popularity" to "Popularity", "release_date" to if (q.kind == "movie") "Release date" else "First air date",
        "vote_average" to "User score")
    FilterBackHandler(hasFocus && vm.draft == null) { vm.leave() }
    LaunchedEffect(focusRequest, vm.revision) {
        val index = restore
        if (index in titles.indices) {
            scroll.scrollToItem(index)
            withFrameNanos { }
        } else scroll.scrollToItem(0)
        val result = requestTvContentInitialFocus(
            awaitAttempt = { withFrameNanos { } },
            isContentFocused = { hasFocus },
            requestFocus = {
                (index in titles.indices && runCatching { card.requestFocus() }.getOrDefault(false)) ||
                    tab.requestFocus()
            },
        )
        if (result == TvObservedFocusResult.Focused) onFocused() else onFocusFailed()
        restore = -1
    }
    Column(Modifier.fillMaxSize().onFocusChanged { hasFocus = it.hasFocus }.focusGroup()
        .padding(start = TvSkyline.safeAreaX, end = TvSkyline.safeAreaX,
            top = TvSkyline.barTopInset + TvSkyline.barHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RequestTabs(vm, Modifier, tab)
            Spacer(Modifier.weight(1f))
            FilterButton(sort.getValue(q.sort)) {
                val keys = sort.keys.toList()
                vm.show(q.copy(sort = keys[(keys.indexOf(q.sort) + 1) % keys.size]))
            }
            FilterButton(if (q.ascending) "Ascending" else "Descending") { vm.show(q.copy(ascending = !q.ascending)) }
            FilterButton("Filters  ·  ${q.count}", Modifier.animateContentSize(), selected = q.count > 0) { vm.draft = q }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = (maxWidth / 134.dp).toInt().coerceIn(3, 8)
            val width = (maxWidth - 16.dp * (columns - 1)) / columns
            LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize(), state = scroll,
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 32.dp)) {
                itemsIndexed(titles, key = { _, v -> "${v.mediaType}:${v.tmdbId}" }) { index, v ->
                    TvRequestCard(v, onClick = { restore = index; open(v) }, width = width,
                        focusRequester = if (index == restore) card else null)
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    when {
                        vm.loading -> Text("Loading…", color = FilterMuted)
                        vm.error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(vm.error.orEmpty(), Modifier.weight(1f), color = FilterMuted)
                            FilterButton("Try again") { vm.load() }
                        }
                        vm.next != null -> LaunchedEffect(vm.next) { vm.load() }
                        titles.isEmpty() -> Text("No matches. Try changing the filters.", color = FilterMuted)
                    }
                }
            }
        }
    }
    vm.draft?.let { RequestFilters(vm, it) }
}

private fun DiscoveryQuery.tvError(): String? {
    for (value in listOf(from, to)) {
        if (value.isNotBlank() && (value.length != 10 || runCatching { LocalDate.parse(value) }.isFailure))
            return "Enter dates as YYYY-MM-DD."
    }
    return validationError()
}

@Composable
private fun RequestFilters(vm: FilteredRequestsViewModel, q: DiscoveryQuery) {
    val series = q.kind == "series"
    val categories = listOf("Genres", "US ratings", "Streaming services", "Region", "Studios") +
        (if (series) listOf("Networks") else emptyList()) + listOf("Original language", "Dates & runtime", "Score & votes")
    var category by remember { mutableStateOf(categories.first()) }
    val entry = remember { FocusRequester() }
    var entryFocused by remember { mutableStateOf(false) }
    val error = q.tvError()
    fun set(value: DiscoveryQuery) { vm.draft = value }
    Dialog({ vm.draft = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF10131A)).padding(horizontal = TvSkyline.safeAreaX, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(if (series) "Series filters" else "Movie filters", Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Color.White)
                FilterButton("Hide in library", selected = q.hideAvailable) { set(q.copy(hideAvailable = !q.hideAvailable)) }
                FilterButton("Reset") { set(DiscoveryQuery(kind = q.kind, sort = q.sort, ascending = q.ascending)) }
                FilterButton("Cancel") { vm.draft = null }
                FilterButton("Apply  ·  ${q.count}", selected = true) { if (error == null) vm.show(q) }
            }
            if (error != null) Text(error, color = Color(0xFFFFACAD), fontSize = 15.sp)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.width(188.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(categories.size) { index ->
                        val name = categories[index]
                        val modifier = if (index == 0) Modifier.focusRequester(entry)
                            .onFocusChanged { entryFocused = it.isFocused } else Modifier
                        FilterButton(name, modifier.fillMaxWidth(), selected = name == category) { category = name }
                    }
                }
                key(category) {
                    Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF181C24), RoundedCornerShape(14.dp))
                        .padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (category == "Genres") "Genres  ·  Match all" else category,
                            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        when (category) {
                            "Genres" -> {
                                val genres = if (series) seriesGenres else movieGenres
                                Choices(genres.toList(), q.genres) { id, name -> set(q.copy(genres = q.genres.toggle(id, name))) }
                            }
                            "US ratings" -> {
                                val ratings = if (series) seriesRatings else movieRatings
                                Choices(ratings.map { it to it }, q.ratings.associateWith { it }) { id, _ ->
                                    set(q.copy(ratings = if (id in q.ratings) q.ratings - id else q.ratings + id))
                                }
                            }
                            "Dates & runtime" -> {
                                ValueButton(if (series) "First aired from" else "Released from", q.from, "YYYY-MM-DD") { set(q.copy(from = it)) }
                                ValueButton("Through", q.to, "YYYY-MM-DD") { set(q.copy(to = it)) }
                                ValueButton("Minimum minutes", q.minMinutes) { set(q.copy(minMinutes = it)) }
                                ValueButton("Maximum minutes", q.maxMinutes) { set(q.copy(maxMinutes = it)) }
                            }
                            "Score & votes" -> {
                                ValueButton("Minimum score", q.minScore.toString(), "0–10", true) { set(q.copy(minScore = it.toFloatOrNull() ?: 0f)) }
                                ValueButton("Maximum score", q.maxScore.toString(), "0–10", true) { set(q.copy(maxScore = it.toFloatOrNull() ?: 10f)) }
                                ValueButton("Minimum votes", q.votes) { set(q.copy(votes = it)) }
                            }
                            "Region", "Original language" -> LocaleChoices(q, category == "Region", ::set)
                            else -> ServerChoices(vm, q, category, ::set)
                        }
                    }
                }
            }
        }
        // The category list composes its first button during layout.
        LaunchedEffect(Unit) {
            requestTvContentInitialFocus(
                awaitAttempt = { withFrameNanos { } },
                isContentFocused = { entryFocused },
                requestFocus = entry::requestFocus,
            )
        }
    }
}

@Composable
private fun ValueButton(name: String, value: String, hint: String = "", score: Boolean = false, set: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    FilterButton("$name   ·   ${value.ifBlank { "Any" }}", Modifier.fillMaxWidth()) { editing = true }
    if (editing) FilterInput(listOf(name, hint).filter { it.isNotEmpty() }.joinToString("  ·  "), value, { editing = false }) {
        invalid = score && it.isNotEmpty() && it.toFloatOrNull()?.let { n -> n in 0f..10f } != true
        if (!invalid) set(it)
    }
    if (invalid) Text("Enter a score from 0 to 10.", color = Color(0xFFFFACAD))
}

@Composable
private fun <K> Choices(options: List<Pair<K, String>>, selected: Map<K, String>, choose: (K, String) -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (id, name) ->
            val on = id in selected
            FilterButton(if (on) "✓  $name" else name, selected = on) { choose(id, name) }
        }
    }
}

@Composable
private fun LocaleChoices(q: DiscoveryQuery, regions: Boolean, set: (DiscoveryQuery) -> Unit) {
    var term by remember { mutableStateOf("") }
    val options = remember(regions) {
        if (regions) Locale.getISOCountries().map { it to Locale.Builder().setRegion(it).build().getDisplayCountry(Locale.ENGLISH) }.sortedBy { it.second }
        else listOf("" to "Any language") + Locale.getISOLanguages().filter { it.length == 2 }
            .map { it to Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }.sortedBy { it.second }
    }
    val value = if (regions) q.region else q.language
    ValueButton("Find", term) { term = it }
    Choices(options.filter { it.second.contains(term, true) || it.first.contains(term, true) }, mapOf(value to value)) { code, _ ->
        if (!regions) set(q.copy(language = code))
        else if (code != q.region) set(q.copy(region = code, providers = emptyMap()))
    }
}

@Composable
private fun ServerChoices(vm: FilteredRequestsViewModel, q: DiscoveryQuery, section: String, set: (DiscoveryQuery) -> Unit) {
    val studios = section == "Studios"
    val networks = section == "Networks"
    val selected = when { studios -> q.studios; networks -> q.networks; else -> q.providers }
    var term by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    val studio = if (studios) term else null
    var options by remember { mutableStateOf<List<Pair<Int, String>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    ValueButton(if (studios) "Search studios" else "Find", term) { term = it }
    LaunchedEffect(q.kind, q.region, studio, retry) {
        failed = false
        options = null
        if (studio != null && studio.length < 2) {
            options = listOf(3 to "Pixar", 2 to "Walt Disney Pictures", 420 to "Marvel Studios", 174 to "Warner Bros. Pictures")
        } else when (val result = vm.choices(q, studio, networks)) {
            is ApiResult.Success -> options = result.data.items.map {
                if (networks) it.networkId to it.networkName else it.id to it.name
            }.filter { it.first > 0 && it.second.isNotBlank() }.distinctBy { it.first }
            else -> failed = true
        }
    }
    if (selected.size >= 20) Text("Remove a selection to add another.", color = FilterMuted)
    when {
        failed -> FilterButton("Couldn’t load options. Retry") { retry++ }
        options == null -> Text("Loading…", color = FilterMuted)
        studios && term.length == 1 -> Text("Enter at least two characters.", color = FilterMuted)
    }
    val matches = options.orEmpty().filter { studios || it.second.contains(term, true) }
    if (options != null && matches.isEmpty()) Text("No matches", color = FilterMuted)
    Choices((matches + selected.toList()).distinctBy { it.first }, selected) { id, name ->
        val updated = selected.toggle(id, name)
        set(when {
            networks -> q.copy(networks = updated)
            studios -> q.copy(studios = updated)
            else -> q.copy(providers = updated)
        })
    }
}
