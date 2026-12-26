package org.siloserver.silo.tv.ui.components

import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text

internal val FilterAccent = Color(0xFFFF425A)
internal val FilterPanel = Color(0xFF252932)
internal val FilterMuted = Color(0xFFBEC4D0)

// The shell handles legacy remote KeyUp before it reaches a screen.
// Register the same action for that path and the Android 16 back dispatcher.
internal class FilterBack { var action: (() -> Unit)? = null }
internal val LocalFilterBack = staticCompositionLocalOf<FilterBack?> { null }

@Composable
internal fun FilterBackHandler(enabled: Boolean, back: () -> Unit) {
    val owner = LocalFilterBack.current
    val current by rememberUpdatedState(back)
    BackHandler(enabled, back)
    DisposableEffect(owner, enabled) {
        val action = { current() }
        if (enabled) owner?.action = action
        onDispose { if (owner?.action === action) owner.action = null }
    }
}

@Composable
internal fun FilterButton(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    click: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (focused) Color.White else FilterPanel, label = "Remote focus")
    val shape = RoundedCornerShape(9.dp)
    Box(modifier.focusProperties { canFocus = true }.semantics { this.selected = selected }.onFocusChanged { focused = it.isFocused }.background(fill, shape)
        .clickable(onClick = click).heightIn(min = 34.dp).padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            icon?.invoke()
            Text(label, color = if (focused) Color.Black else Color.White, fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Box(Modifier.align(Alignment.BottomCenter).width(28.dp).height(3.dp).background(FilterAccent))
    }
}

@Composable
internal fun FilterInput(title: String, initial: String, close: () -> Unit, apply: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    fun submit() { apply(text.trim()); close() }
    Dialog(onDismissRequest = close) {
        Column(Modifier.width(440.dp).background(Color(0xFF151820), RoundedCornerShape(16.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, fontSize = 18.sp, color = Color.White)
            BasicTextField(text, { text = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(field).onFocusChanged { focused = it.isFocused }
                    .border(2.dp, if (focused) Color.White else FilterMuted, RoundedCornerShape(8.dp)).padding(12.dp),
                cursorBrush = SolidColor(Color.White), textStyle = TextStyle(Color.White, fontSize = 18.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterButton("Apply") { submit() }
                FilterButton("Clear") { text = ""; submit() }
                FilterButton("Cancel", click = close)
            }
        }
        LaunchedEffect(Unit) { field.requestFocus() }
    }
}
