package org.siloserver.silo.android.ui.screens.requests

import org.siloserver.silo.common.filters.FilteredRequestsViewModel
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.siloserver.silo.common.ui.marquee.rememberReduceMotion
import org.siloserver.silo.common.ui.components.DeferImagePresentationWhileScrolling
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.siloserver.silo.android.ui.theme.SiloPageBackground
import org.siloserver.silo.common.i18n.text
import org.siloserver.silo.common.ui.components.ThumbhashImage
import org.siloserver.silo.model.request.*

internal val filterAccent = Color(0xFFCBBCFF)
internal val filterPanel = Color(0xFF242428)
internal val filterMuted = Color(0xFFBDBDC5)
internal val selectedPanel = Color(0xFF393151)
internal val filterShape = RoundedCornerShape(12.dp)

@Composable
internal fun Modifier.posterPress(open: () -> Unit): Modifier {
    if (rememberReduceMotion()) return clickable(onClick = open)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .967f else 1f,
        animationSpec = if (pressed) tween(90) else spring(dampingRatio = .83f, stiffness = 650f),
        label = "Poster press",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(interactionSource = source, indication = null, onClick = open)
}

private val tabs = listOf("" to "Discover", "movie" to "Movies", "series" to "Series")

@Composable
internal fun DiscoveryTabs(kind: String?, choose: (String) -> Unit, leave: () -> Unit) {
    val duration = if (rememberReduceMotion()) 0 else 220
    val selectedIndex = tabs.indexOfFirst { it.first == kind.orEmpty() }.coerceAtLeast(0)
    val position = animateFloatAsState(selectedIndex.toFloat(), tween(duration, easing = FastOutSlowInEasing), label = "Tab")
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .background(filterPanel, filterShape).padding(3.dp),
    ) {
        val cellWidth = maxWidth / tabs.size
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset { IntOffset((cellWidth * position.value).roundToPx(), 0) }
                .width(cellWidth).fillMaxHeight().background(Color(0xFF49494E), RoundedCornerShape(10.dp)))
        }
        Row(Modifier.fillMaxWidth()) {
            for ((key, label) in tabs) {
                val chosen = key == kind.orEmpty()
                val tint by animateColorAsState(if (chosen) Color.White else filterMuted, tween(duration), label = "Tab text")
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .semantics { selected = chosen }
                        .clickable { if (key.isEmpty()) leave() else choose(key) }
                        .heightIn(min = 44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 14.sp, color = tint, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun FilteredRequests(
    vm: FilteredRequestsViewModel,
    onMyRequests: () -> Unit,
    open: (RequestMediaResult) -> Unit,
) {
    BackHandler(enabled = vm.active, onBack = vm::leave)
    val query = vm.filters
    val reduced = rememberReduceMotion()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var priorKind by remember { mutableStateOf(query.kind) }
    val travel = remember(vm.revision) {
        if (priorKind == query.kind) 0 else if ((query.kind == "series") != rtl) 1 else -1
    }
    SideEffect { priorKind = query.kind }
    Column(Modifier.fillMaxSize().background(SiloPageBackground).navigationBarsPadding().displayCutoutPadding()) {
        RequestsLargeTitleBar("Requests", 1f, vm::leave) {
            IconButton(onClick = onMyRequests) {
                Icon(Icons.Default.History, "My requests", tint = Color.White)
            }
        }
        DiscoveryTabs(query.kind, vm::select, vm::leave)
        GalleryControls(query, { vm.draft = query }, vm::show)
        val initialRevision = remember { vm.revision }
        key(vm.revision) {
            val arrival = remember { Animatable(if (reduced || initialRevision == vm.revision) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (arrival.value < 1f) arrival.animateTo(1f, tween(215, easing = LinearOutSlowInEasing))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                val rest = 1f - arrival.value
                alpha = 1f - .75f * rest
                translationX = travel * 16.dp.toPx() * rest
                translationY = if (travel == 0) 7.dp.toPx() * rest else 0f
            }) {
                val columns = when {
                    maxWidth < 480.dp -> 2
                    maxWidth < 590.dp -> 3
                    maxWidth < 670.dp -> 4
                    maxWidth < 1060.dp -> 5
                    else -> (maxWidth / 175.dp).toInt()
                }
                val state = rememberLazyGridState()
                val results = vm.titles
                val placeholders = vm.loading && results.isEmpty()
                // Fetch while the last row is approaching, keeping the scroll and
                // the previous pages intact. Never restart a failed request here.
                val nearEnd by remember(state, results.size, columns) {
                    derivedStateOf {
                        val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last >= 0 && last >= results.size - columns - 1
                    }
                }
                LaunchedEffect(nearEnd, vm.next, vm.loading) {
                    if (nearEnd && !vm.loading && vm.error == null && vm.next != null) vm.load()
                }
                DeferImagePresentationWhileScrolling(state) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (placeholders) {
                            items(columns * 4, key = { "skeleton-$it" }, contentType = { "placeholder" }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(filterPanel, filterShape))
                            }
                        }
                        items(results, key = { it.mediaType + "-" + it.tmdbId }) { result ->
                            val motion = if (reduced) Modifier else Modifier.animateItem(
                                fadeInSpec = tween(185), placementSpec = tween(210), fadeOutSpec = null,
                            )
                            GalleryPoster(result, motion) { open(result) }
                        }
                        item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                when {
                                    vm.error != null -> {
                                        Text(vm.error.orEmpty(), color = filterMuted, textAlign = TextAlign.Center)
                                        TextButton(onClick = vm::load) { Text("Try again", color = filterAccent) }
                                    }
                                    vm.next != null -> {
                                        CircularProgressIndicator(Modifier.size(26.dp), color = filterAccent)
                                    }
                                    results.isEmpty() -> {
                                        Text("No matches", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        Text("Try a wider date or score range.", color = filterMuted)
                                        TextButton(onClick = { vm.draft = query }) { Text("Edit filters", color = filterAccent) }
                                    }
                                    else -> Text("End of results", color = filterMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    FilterSheet(vm)
}

@Composable
private fun GalleryControls(q: DiscoveryQuery, edit: () -> Unit, submit: (DiscoveryQuery) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val labels = mapOf("popularity" to "Popularity", "release_date" to if (q.kind == "movie") "Release date" else "First air date", "vote_average" to "User score")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1.5f).heightIn(min = 48.dp).background(filterPanel, filterShape), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { submit(q.copy(ascending = !q.ascending)) }) {
                val angle = animateFloatAsState(if (q.ascending) 180f else 0f, tween(200), label = "Sort direction")
                Icon(Icons.Default.ArrowDownward,
                    if (q.ascending) "Ascending. Switch to descending" else "Descending. Switch to ascending",
                    modifier = Modifier.graphicsLayer { rotationZ = angle.value }, tint = Color.White)
            }
            Box(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { menu = true }.padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(labels.getValue(q.sort), Modifier.weight(1f), fontSize = 14.sp, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ExpandMore, null, tint = filterMuted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    labels.forEach { (id, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            menu = false
                            if (id != q.sort) submit(q.copy(sort = id))
                        })
                    }
                }
            }
        }
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(filterShape)
                .background(selectedPanel).border(1.dp, filterAccent.copy(alpha = .48f), filterShape)
                .clickable(onClick = edit).padding(horizontal = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Tune, null, tint = filterAccent, modifier = Modifier.size(18.dp))
            AnimatedContent(q.count, label = "Filter count") { count ->
                Text(if (count == 0) "Filters" else "Filters ($count)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun GalleryPoster(item: RequestMediaResult, modifier: Modifier, open: () -> Unit) {
    val progress = RequestProgress.of(item.availability, item.request)
    val description = listOfNotNull(item.title, item.year, progress?.shortText?.text()).joinToString(", ")
    Box(
        modifier.fillMaxWidth().aspectRatio(2f / 3f).posterPress(open).clip(filterShape).background(filterPanel)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(item.title, Modifier.align(Alignment.Center).padding(10.dp), textAlign = TextAlign.Center, color = Color.White)
        requestPosterUrl(item.posterPath)?.let { url ->
            ThumbhashImage(url = url, thumbhash = null, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        Text(
            if (item.mediaType == "movie") "MOVIE" else "SERIES",
            Modifier.padding(7.dp).background(Color(0xDF193875), RoundedCornerShape(20.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
        )
        if (progress != null) RequestPosterBadge(progress.display, Modifier.align(Alignment.BottomEnd).padding(7.dp), 24.dp)
    }
}
