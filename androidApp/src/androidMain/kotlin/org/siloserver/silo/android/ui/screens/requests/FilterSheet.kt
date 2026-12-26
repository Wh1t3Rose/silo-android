package org.siloserver.silo.android.ui.screens.requests

import org.siloserver.silo.common.filters.*
import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
import org.siloserver.silo.common.ui.marquee.rememberReduceMotion
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import org.siloserver.silo.model.request.DiscoveryChoice
import org.siloserver.silo.model.request.DiscoveryQuery
import org.siloserver.silo.network.ApiResult

private val bright = Color(0xFFFAFAFC)
private val sheet = Color(0xFF19191C)
private fun serviceKey(s: String) = s.lowercase().replace("+", "plus").replace(" ", "")
private val priority = listOf("Netflix", "Amazon Prime Video", "Apple TV", "Apple TV+", "Disney+", "Hulu",
    "HBO Max", "Max", "Peacock", "Paramount+", "Crunchyroll", "fuboTV", "Tubi TV", "Pluto TV")
    .map(::serviceKey).withIndex().associate { it.value to it.index }

@Composable
private fun Heading(label: String) {
    Text(label, color = bright, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Pill(label: String, on: Boolean, click: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val fill by animateColorAsState(if (on) selectedPanel else filterPanel, tween(155), label = "Chip background")
    val stroke by animateColorAsState(if (on) filterAccent else Color.White.copy(.1f), tween(155), label = "Chip outline")
    val check = animateFloatAsState(if (on) 1f else 0f, tween(155), label = "Selected")
    // Reserve the check within the pill to avoid changing row breaks on selection.
    Box(
        Modifier.clip(shape).background(fill)
            .border(1.dp, stroke, shape)
            .semantics { selected = on }.clickable(onClick = click)
            .heightIn(min = 40.dp).padding(vertical = 5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Icon(Icons.Default.Check, null, tint = filterAccent, modifier = Modifier.padding(start = 7.dp).size(15.dp)
            .graphicsLayer { alpha = check.value; scaleX = check.value; scaleY = check.value })
        Text(label, Modifier.padding(horizontal = 18.dp).offset { androidx.compose.ui.unit.IntOffset((8.dp * check.value).roundToPx(), 0) },
            color = if (on) filterAccent else bright, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pills(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = content,
    )
}

@Composable
private fun QueryField(label: String, value: String, modifier: Modifier = Modifier, numeric: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { text ->
            if (numeric) change(text.filter { it in '0'..'9' }.take(8)) else change(text.take(80))
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true, shape = filterShape, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = bright, unfocusedTextColor = bright, cursorColor = filterAccent,
            unfocusedLabelColor = filterMuted, focusedLabelColor = filterAccent,
            focusedBorderColor = filterAccent, unfocusedBorderColor = Color(0xFF525257),
        ),
    )
}

@Composable
private fun DateBox(label: String, value: String, modifier: Modifier, set: (String) -> Unit) {
    val ctx = LocalContext.current
    val date = if (value.isBlank()) null else LocalDate.parse(value)
    Row(modifier.clip(filterShape).background(filterPanel).clickable {
        val d = date ?: LocalDate.now()
        DatePickerDialog(ctx, { _, year, month, day ->
            set(LocalDate.of(year, month + 1, day).toString())
        }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    }.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(label, fontSize = 12.sp, color = filterMuted)
            Text(date?.format(DateTimeFormatter.ofPattern("MMM d, yyyy")) ?: "Any date", fontSize = 14.sp, color = bright)
        }
        if (date != null) IconButton(onClick = { set("") }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Close, "Clear " + label, tint = filterMuted, modifier = Modifier.size(17.dp))
        } else Icon(Icons.Default.DateRange, null, tint = filterMuted, modifier = Modifier.padding(end = 8.dp).size(19.dp))
    }
}

@Composable
private fun OptionList(label: String, value: String, regions: Boolean, set: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val choices = remember(regions) {
        if (regions) Locale.getISOCountries().map { it to Locale("", it).getDisplayCountry(Locale.ENGLISH) }.sortedBy { it.second }
        else listOf("" to "Any language") + Locale.getISOLanguages().filter { it.length == 2 }
            .map { it to Locale(it).getDisplayLanguage(Locale.ENGLISH) }.sortedBy { it.second }
    }
    Row(Modifier.fillMaxWidth().clip(filterShape).background(filterPanel).clickable { expanded = true }.padding(13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = bright, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
        Text(choices.firstOrNull { it.first == value }?.second ?: value, color = filterAccent,
            fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 155.dp))
        Icon(Icons.Default.ExpandMore, null, tint = filterMuted)
    }
    if (expanded) Dialog(onDismissRequest = { expanded = false }) {
        var term by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().fillMaxHeight(.78f).background(sheet, RoundedCornerShape(18.dp)).padding(16.dp)) {
            QueryField("Find " + label.lowercase(), term, Modifier.fillMaxWidth()) { term = it }
            LazyColumn(Modifier.weight(1f)) {
                items(choices.filter { it.second.contains(term, true) || it.first.contains(term, true) }) { (code, name) ->
                    Text(name, color = if (code == value) filterAccent else bright,
                        modifier = Modifier.fillMaxWidth().clickable { set(code); expanded = false }.padding(vertical = 14.dp))
                }
            }
            TextButton(onClick = { expanded = false }) { Text("Cancel", color = filterAccent) }
        }
    }
}

@Composable
private fun LoadChoices(
    vm: FilteredRequestsViewModel, q: DiscoveryQuery, studio: String? = null, networks: Boolean = false,
    content: @Composable (List<DiscoveryChoice>) -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    key(q.kind, q.region, studio, networks, attempt) {
        var values by remember { mutableStateOf<List<DiscoveryChoice>?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (studio != null) delay(350)
            when (val result = vm.choices(q, studio, networks)) {
                is ApiResult.Success -> values = result.data.items
                else -> failed = true
            }
        }
        when {
            failed -> TextButton(onClick = { attempt++ }) { Text("Couldn’t load choices · Retry", color = filterAccent) }
            values == null -> CircularProgressIndicator(Modifier.size(22.dp), color = filterAccent, strokeWidth = 2.dp)
            values.isNullOrEmpty() -> Text("No matches", color = filterMuted)
            else -> content(values.orEmpty())
        }
    }
}

@Composable
private fun Services(vm: FilteredRequestsViewModel, q: DiscoveryQuery, update: (DiscoveryQuery) -> Unit) {
    Heading("Streaming services")
    OptionList("Region", q.region, true) { if (it != q.region) update(q.copy(region = it, providers = emptyMap())) }
    var term by rememberSaveable(q.region) { mutableStateOf("") }
    var more by rememberSaveable(q.region) { mutableStateOf(false) }
    if (q.providers.isNotEmpty()) Pills {
        q.providers.forEach { (id, name) -> Pill(name, true) { update(q.copy(providers = q.providers - id)) } }
    }
    LoadChoices(vm, q) { data ->
        if (more) QueryField("Find a service", term, Modifier.fillMaxWidth()) { term = it }
        val matching = remember(data, term) {
            val key = serviceKey(term.trim())
            data.filter { it.id > 0 && key in serviceKey(it.name) }.distinctBy { it.id }
                .sortedBy { priority[serviceKey(it.name)] ?: priority.size }
        }
        val displayed = if (more) matching else matching.take(12)
        if (matching.isEmpty()) Text("No services found", color = filterMuted)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val n = (maxWidth / 54.dp).toInt().coerceIn(3, 8)
            val cell = (maxWidth - 8.dp * (n - 1)) / n
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayed.chunked(n).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            val on = p.id in q.providers
                            Box(Modifier.size(cell).clip(filterShape).background(if (on) selectedPanel else filterPanel)
                                .border(if (on) 2.dp else 1.dp, if (on) filterAccent else Color(0xFF45454A), filterShape)
                                .semantics(mergeDescendants = true) { contentDescription = p.name; selected = on }
                                .clickable { update(q.copy(providers = q.providers.toggle(p.id, p.name))) },
                                contentAlignment = Alignment.Center) {
                                Text(p.name, Modifier.padding(4.dp), fontSize = 10.sp, lineHeight = 12.sp, color = bright, maxLines = 3)
                                if (!p.logo.isNullOrBlank()) AsyncImage(
                                    model = "https://image.tmdb.org/t/p/w92" + p.logo, contentDescription = null,
                                    modifier = Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(8.dp)),
                                )
                                val check = animateFloatAsState(if (on) 1f else 0f, tween(160), label = "Service selection")
                                Icon(Icons.Default.Check, null, tint = Color.Black,
                                    modifier = Modifier.align(Alignment.TopEnd).size(19.dp)
                                        .graphicsLayer { alpha = check.value; scaleX = check.value; scaleY = check.value }
                                        .background(filterAccent, RoundedCornerShape(12.dp)).padding(2.dp))
                            }
                        }
                    }
                }
            }
        }
        if (data.size > 12) TextButton(onClick = { more = !more; term = "" }) {
            Text(if (more) "Show fewer" else "All services (" + data.size + ")", color = filterAccent)
        }
    }
    if (q.providers.size >= 20) Text("Remove a service to select another.", color = filterMuted)
}

@Composable
private fun Studios(vm: FilteredRequestsViewModel, q: DiscoveryQuery, update: (DiscoveryQuery) -> Unit) {
    var term by rememberSaveable { mutableStateOf("") }
    Heading("Studios")
    QueryField("Search studios", term, Modifier.fillMaxWidth()) { term = it }
    if (q.studios.isNotEmpty()) Pills {
        q.studios.forEach { (id, name) -> Pill(name, true) { update(q.copy(studios = q.studios - id)) } }
    }
    if (q.studios.size >= 20) {
        Text("Remove a studio to select another.", color = filterMuted)
    } else if (term.trim().length >= 2) {
        LoadChoices(vm, q, studio = term.trim()) { values ->
            Pills {
                values.filter { it.id > 0 && it.id !in q.studios }.forEach { s ->
                    Pill(s.name, false) { update(q.copy(studios = q.studios.toggle(s.id, s.name))); term = "" }
                }
            }
        }
    } else if (term.isBlank()) {
        Pills {
            for ((id, name) in mapOf(3 to "Pixar", 2 to "Walt Disney Pictures", 420 to "Marvel Studios", 174 to "Warner Bros. Pictures")) {
                if (id !in q.studios) Pill(name, false) { update(q.copy(studios = q.studios.toggle(id, name))) }
            }
        }
    } else Text("Enter at least two characters.", color = filterMuted)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(vm: FilteredRequestsViewModel) {
    val draft = vm.draft
    val showing = remember { MutableTransitionState(false) }
    showing.targetState = draft != null
    // Keep the sheet's last frame while the applied query is already loading.
    var closing by remember { mutableStateOf<DiscoveryQuery?>(null) }
    if (draft != null) SideEffect { closing = draft }
    if (draft == null && showing.isIdle) return
    val query = draft ?: closing ?: return
    val reduced = rememberReduceMotion()
    val enter = if (reduced) 0 else 225
    val exit = if (reduced) 0 else 145
    Dialog(onDismissRequest = { vm.draft = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(
            visibleState = showing,
            enter = fadeIn(tween(enter)) + slideInVertically(tween(enter)) { it / 15 },
            exit = fadeOut(tween(exit)) + slideOutVertically(tween(exit)) { it / 22 },
        ) {
            FilterBody(vm, query)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterBody(vm: FilteredRequestsViewModel, q: DiscoveryQuery) {
    val series = q.kind == "series"
    val update: (DiscoveryQuery) -> Unit = { if (vm.draft != null) vm.draft = it }
    val close: () -> Unit = { vm.draft = null }
    Column(
        Modifier.widthIn(max = 530.dp).fillMaxWidth().fillMaxHeight(.96f)
            .imePadding().background(sheet, RoundedCornerShape(22.dp)).padding(horizontal = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.Default.Close, "Discard changes", tint = bright) }
            Text(if (series) "Series filters" else "Movie filters", Modifier.weight(1f),
                color = bright, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            TextButton(onClick = { update(DiscoveryQuery(kind = q.kind, sort = q.sort, ascending = q.ascending)) }) {
                Text("Reset", color = filterAccent)
            }
        }
        HorizontalDivider(color = filterPanel)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Services(vm, q, update)
            Heading(if (series) "First air date" else "Release date")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateBox("From", q.from, Modifier.weight(1f)) { update(q.copy(from = it)) }
                DateBox("To", q.to, Modifier.weight(1f)) { update(q.copy(to = it)) }
            }
            Heading("Genres · match all")
            Pills {
                for ((id, name) in if (series) seriesGenres else movieGenres) {
                    Pill(name, id in q.genres) { update(q.copy(genres = q.genres.toggle(id, name))) }
                }
            }
            Heading("US content ratings")
            Pills {
                for (rating in if (series) seriesRatings else movieRatings) {
                    Pill(rating, rating in q.ratings) {
                        update(q.copy(ratings = if (rating in q.ratings) q.ratings - rating else q.ratings + rating))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading("TMDB user score")
                Spacer(Modifier.weight(1f))
                Text(String.format(Locale.US, "%.1f – %.1f", q.minScore, q.maxScore), color = filterAccent)
            }
            RangeSlider(
                value = q.minScore..q.maxScore, valueRange = 0f..10f,
                onValueChange = {
                    fun tenth(x: Float) = Math.round(x * 10f) / 10f
                    update(q.copy(minScore = tenth(it.start), maxScore = tenth(it.endInclusive)))
                },
                colors = SliderDefaults.colors(thumbColor = bright, activeTrackColor = filterAccent, inactiveTrackColor = Color.DarkGray),
            )
            QueryField("Minimum votes", q.votes, Modifier.fillMaxWidth(), true) { update(q.copy(votes = it)) }
            Studios(vm, q, update)
            if (series) {
                Heading("TV networks")
                LoadChoices(vm, q, networks = true) { data ->
                    Pills {
                        data.filter { it.networkId > 0 }.forEach { network ->
                            Pill(network.networkName, network.networkId in q.networks) {
                                update(q.copy(networks = q.networks.toggle(network.networkId, network.networkName)))
                            }
                        }
                    }
                    if (q.networks.size >= 20) Text("Remove a network to select another.", color = filterMuted)
                }
            }
            Heading("Runtime in minutes")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QueryField("Minimum", q.minMinutes, Modifier.weight(1f), true) { update(q.copy(minMinutes = it)) }
                QueryField("Maximum", q.maxMinutes, Modifier.weight(1f), true) { update(q.copy(maxMinutes = it)) }
            }
            OptionList("Original language", q.language, false) { update(q.copy(language = it)) }
            Row(
                Modifier.fillMaxWidth().clickable { update(q.copy(hideAvailable = !q.hideAvailable)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Hide titles in my library", Modifier.weight(1f), color = bright)
                Switch(checked = q.hideAvailable, onCheckedChange = { update(q.copy(hideAvailable = it)) })
            }
        }
        val error = q.validationError()
        if (error != null) Text(error, color = Color(0xFFFFACAD), fontSize = 14.sp)
        Button(onClick = { vm.show(q) }, enabled = error == null && vm.draft != null,
            colors = ButtonDefaults.buttonColors(containerColor = filterAccent, contentColor = Color(0xFF211B32)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 50.dp)) {
            Text(if (q.count == 0) "Show results" else "Show results · " + q.count + if (q.count == 1) " filter" else " filters",
                fontWeight = FontWeight.Bold)
        }
    }
}
