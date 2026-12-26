package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text
import io.github.kylephillipsau.lumen.R
import io.github.kylephillipsau.lumen.data.AppEntry

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun AllAppsScreen(
    apps: List<AppEntry>,
    hidden: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onBack: () -> Unit,
) {
    var showHidden by remember { mutableStateOf(false) }
    val showingHidden = showHidden && hidden.isNotEmpty()
    val gridState = rememberLazyGridState()
    val firstFocus = remember { FocusRequester() }
    val keysSpec = LocalBringIntoViewSpec.current
    val gridSpec = remember(keysSpec) { KeysOnlyBringIntoViewSpec(keysSpec) }

    LaunchedEffect(Unit) {
        gridState.scrollToStart()
        withFrameNanos { }
        firstFocus.focusWhenReady()
    }

    val backLabel = stringResource(R.string.back)
    Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
        Box {
            Text(
                text = stringResource(R.string.all_apps),
                modifier = Modifier.padding(start = 48.dp, top = 27.dp, end = 48.dp, bottom = 4.dp),
                color = LumenColors.Ink,
                fontSize = 28.sp,
                fontWeight = FontWeight.Medium,
            )
            // The remote has a Back button and the mouse does not. Not focusable,
            // so it never gets in the way of the arrow keys.
            if (InputMode.pointer) {
                val back by rememberUpdatedState(onBack)
                Text(
                    text = "\u2039",
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .pointerInput(Unit) { detectTapGestures { back() } }
                        .semantics { contentDescription = backLabel }
                        .padding(start = 24.dp, end = 12.dp, bottom = 4.dp),
                    color = LumenColors.InkMuted,
                    fontSize = 28.sp,
                )
            }
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides gridSpec) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                state = gridState,
                modifier = Modifier.fillMaxSize().focusRestorer(),
                contentPadding = PaddingValues(start = 42.dp, end = 42.dp, top = 12.dp, bottom = 27.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
                    GridApp(
                        app = app,
                        focusRequester = if (index == 0) firstFocus else null,
                        onOpen = onOpen,
                        onLongPress = onLongPress,
                    )
                }
                if (hidden.isNotEmpty()) {
                    item(key = "hidden-toggle", span = { GridItemSpan(maxLineSpan) }) {
                        ListItem(
                            selected = false,
                            onClick = { showHidden = !showHidden },
                            modifier = (if (apps.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier)
                                .mouseClickable { showHidden = !showHidden },
                            headlineContent = {
                                Text(
                                    text = if (showingHidden) {
                                        stringResource(R.string.hide_hidden)
                                    } else {
                                        stringResource(R.string.show_hidden, hidden.size)
                                    },
                                    fontSize = 16.sp,
                                )
                            },
                            colors = ListItemDefaults.colors(
                                focusedContainerColor = LumenColors.Amber,
                                focusedContentColor = LumenColors.AmberDeep,
                                contentColor = LumenColors.Ink,
                            ),
                        )
                    }
                }
                if (showingHidden) {
                    items(hidden, key = { "hidden-${it.packageName}" }) { app ->
                        GridApp(
                            app = app,
                            focusRequester = null,
                            onOpen = onOpen,
                            onLongPress = onLongPress,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridApp(
    app: AppEntry,
    focusRequester: FocusRequester?,
    onOpen: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PosterCard(
            onClick = { onOpen(app) },
            onLongClick = { onLongPress(app) },
            modifier = Modifier.fillMaxWidth(),
            focusRequester = focusRequester,
            onFocusChange = { focused = it },
        ) {
            val banner = app.banner
            if (banner != null) {
                val wide = banner.width >= banner.height * 1.3f
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = if (wide) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(if (wide) 0.dp else 10.dp),
                )
            } else {
                Text(
                    text = app.label.take(1),
                    modifier = Modifier.align(Alignment.Center),
                    color = LumenColors.Ink,
                    fontSize = 20.sp,
                )
            }
        }
        Text(
            text = app.label,
            modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
            color = if (focused) LumenColors.Ink else LumenColors.InkDim,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
