package io.github.kylephillipsau.lumen.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.kylephillipsau.lumen.LauncherViewModel
import io.github.kylephillipsau.lumen.R
import io.github.kylephillipsau.lumen.UpdateState
import io.github.kylephillipsau.lumen.data.AppEntry
import io.github.kylephillipsau.lumen.data.HomeRow
import io.github.kylephillipsau.lumen.data.RowKind
import io.github.kylephillipsau.lumen.data.WallpaperConfig
import io.github.kylephillipsau.lumen.data.WatchNextItem
import io.github.kylephillipsau.lumen.data.cardImage
import io.github.kylephillipsau.lumen.data.headline
import io.github.kylephillipsau.lumen.data.heroImage
import io.github.kylephillipsau.lumen.data.progress
import io.github.kylephillipsau.lumen.launchApp
import io.github.kylephillipsau.lumen.launchWatchNext
import io.github.kylephillipsau.lumen.openDashboard
import io.github.kylephillipsau.lumen.openAppInfo
import io.github.kylephillipsau.lumen.uninstallApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val HeroWidthFraction = 0.62f
private const val HeroHeightFraction = 0.66f

/** YouTube's 4:3 thumbnails carry black bars. This pushes them out of the hero. */
private const val VideoArtZoom = 1.07f

private val ScreenMargin = 48.dp

/** Room for the first row and the apps, with the Explore heading showing under them. */
private val RowsHeight = 308.dp

private val LastRowRoom = 150.dp

private const val AppsKey = "apps"
private const val AllAppsId = "all-apps"
private const val DashboardId = "dashboard"
private const val PermissionId = "permission"

private val WatchCardWidth = 208.dp

/** As tall as a landscape card and its title would be, so both kinds of row fit the page. */
private val PosterCardWidth = 104.dp

private const val Landscape = 16f / 9f
private const val Portrait = 2f / 3f

/** The page is scrolled by [LumenScreen] to whole rows, not by the card taking focus. */
@OptIn(ExperimentalFoundationApi::class)
private object StillBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

/**
 * Rows run to the screen edges and inset their content instead. The default spec
 * only scrolls a card to the edge, so going back to the first one lost the margin.
 */
@OptIn(ExperimentalFoundationApi::class)
private class MarginBringIntoViewSpec(private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val before = offset - margin
        val after = offset + size - (containerSize - margin)
        return when {
            before < 0f -> before
            after > 0f -> minOf(after, before)
            else -> 0f
        }
    }
}

private sealed interface MenuRequest {
    data class Favorite(val app: AppEntry) : MenuRequest
    data class Grid(val app: AppEntry) : MenuRequest
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LumenScreen(
    vm: LauncherViewModel,
    onRequestPermission: () -> Unit,
) {
    val config by vm.config.collectAsStateWithLifecycle()
    val filesVersion by vm.filesVersion.collectAsStateWithLifecycle()
    val favorites by vm.favoriteApps.collectAsStateWithLifecycle()
    val resume by vm.resume.collectAsStateWithLifecycle()
    val explore by vm.explore.collectAsStateWithLifecycle()
    val appLabels by vm.appLabels.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val hasPermission by vm.hasListingsPermission.collectAsStateWithLifecycle()
    val watchReady by vm.watchReady.collectAsStateWithLifecycle()
    val appsReady by vm.appsReady.collectAsStateWithLifecycle()
    val homeNonce by vm.homeNonce.collectAsStateWithLifecycle()
    val gridApps by vm.gridApps.collectAsStateWithLifecycle()
    val hiddenApps by vm.hiddenApps.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showAllApps by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<MenuRequest?>(null) }
    var pendingHomeFocus by remember { mutableStateOf(true) }

    // The app used last goes above the apps. Everything else is under Explore.
    val askFirst = !hasPermission && config.continueWatching.enabled
    val top = if (askFirst) HomeRow(PermissionId, "", RowKind.Permission) else resume.firstOrNull()
    val below = (if (askFirst) resume else resume.drop(1)) + explore
    val rows = listOfNotNull(top) + below
    val order = listOfNotNull(top?.key) + AppsKey + below.map { it.key }
    val appIds = favorites.map { it.packageName } +
        listOfNotNull(DashboardId.takeUnless { config.dashboard.isNullOrBlank() }, AllAppsId)
    val idsOf = { key: String ->
        when (key) {
            AppsKey -> appIds
            PermissionId -> listOf(PermissionId)
            else -> rows.firstOrNull { it.key == key }?.items.orEmpty().map { it.id.toString() }
        }
    }

    val scope = rememberCoroutineScope()
    val page = rememberLazyListState()
    // New ones on each press of Home, which puts every row back at its start.
    val rowStates = remember(homeNonce) { HashMap<String, LazyListState>() }
    val requesters = remember { HashMap<String, FocusRequester>() }
    val stateOf = { key: String -> rowStates.getOrPut(key) { LazyListState() } }
    val requesterOf = { key: String -> requesters.getOrPut(key) { FocusRequester() } }

    /** The row in use, and the card used last in each. */
    var active by remember { mutableStateOf<String?>(null) }
    val lastUsed = remember { mutableStateMapOf<String, String>() }
    val targetOf = { key: String ->
        val ids = idsOf(key)
        lastUsed[key]?.takeIf { it in ids } ?: ids.firstOrNull()
    }
    // Whether the first row is in use. If so, it stays that way when another app becomes first.
    var atTop by remember { mutableStateOf(true) }
    var move by remember { mutableStateOf<Job?>(null) }

    // The first row and the apps share the resting position. Rows below come up under the art.
    val restOf = { key: String -> order.indexOf(key).takeIf { it > order.indexOf(AppsKey) } ?: 0 }

    val goTo = { key: String, animate: Boolean ->
        move?.cancel()
        active = key
        atTop = key == order.first()
        move = scope.launch {
            launch { if (animate) page.animateScrollToItem(restOf(key)) else page.scrollToItem(restOf(key)) }
            val state = stateOf(key)
            val index = idsOf(key).indexOf(targetOf(key)).coerceAtLeast(0)
            state.bringItemIntoView(index)
            requesterOf(key).focusWhenReady(frames = 30)
        }
    }
    val onFocused = { key: String, id: String ->
        lastUsed[key] = id
        // On quick presses, a row already passed can report its focus late.
        if (move?.isActive != true || InputMode.pointer) {
            active = key
            atTop = key == order.first()
        }
        // The wheel can leave the page anywhere. The next key press lines it up again.
        if (!InputMode.pointer && move?.isActive != true) {
            scope.launch { page.animateScrollToItem(restOf(key)) }
        }
    }

    LaunchedEffect(homeNonce) {
        if (homeNonce == 0) return@LaunchedEffect
        showAllApps = false
        menu = null
        lastUsed.clear()
        pendingHomeFocus = true
    }

    LaunchedEffect(pendingHomeFocus, watchReady, appsReady, showAllApps) {
        if (!pendingHomeFocus || !watchReady || !appsReady || showAllApps) return@LaunchedEffect
        // Android gives focus to some card before the rows are in. That wasn't a choice.
        lastUsed.clear()
        goTo(order.first(), false)
        pendingHomeFocus = false
    }

    // Rows come and go while the screen is up, and coming back from an app can change the first.
    var shown by remember { mutableStateOf(order) }
    LaunchedEffect(order) {
        val before = shown
        shown = order
        val key = active
        if (pendingHomeFocus || showAllApps || key == null || before == order) return@LaunchedEffect
        when {
            atTop -> if (before.first() != order.first()) goTo(order.first(), false)
            key !in order -> goTo(order.first(), false)
            before.indexOf(key) != order.indexOf(key) -> goTo(key, false)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(config.wallpaper, filesVersion, vm.wallpaperDir)
        val heroRow = rows.firstOrNull { it.key == active }
        val hero = heroRow?.items?.firstOrNull { it.id.toString() == targetOf(heroRow.key) }
        if (hero != null) Hero(hero, zoom = if (heroRow.kind == RowKind.Videos) VideoArtZoom else 1f)

        val openApp = { app: AppEntry ->
            vm.noteOpened(app.packageName)
            context.launchApp(app.packageName, app.label)
        }
        if (showAllApps) {
            val closeAllApps = {
                showAllApps = false
                lastUsed[AppsKey] = AllAppsId
                goTo(AppsKey, false)
            }
            AllAppsScreen(
                apps = gridApps,
                hidden = hiddenApps,
                onOpen = openApp,
                onLongPress = { menu = MenuRequest.Grid(it) },
                onBack = closeAllApps,
            )
            BackHandler(enabled = menu == null, onBack = closeAllApps)
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 27.dp, end = ScreenMargin),
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (update != UpdateState.None) {
                        UpdateButton(update, down = requesterOf(order.first()), onUpdate = vm::installUpdate)
                    }
                    if (config.clock) Clock()
                }
                Spacer(Modifier.weight(1f))
                CompositionLocalProvider(LocalBringIntoViewSpec provides StillBringIntoViewSpec) {
                    LazyColumn(
                        state = page,
                        modifier = Modifier.fillMaxWidth().height(RowsHeight),
                        // Enough for the last row to come up under the art like the others.
                        contentPadding = PaddingValues(bottom = if (below.isEmpty()) 27.dp else LastRowRoom),
                    ) {
                        items(order, key = { it }) { key ->
                            val row = rows.firstOrNull { it.key == key }
                            Column(
                                Modifier.padding(bottom = 16.dp).onPreviewKeyEvent { event ->
                                    val step = when (event.key) {
                                        Key.DirectionDown -> 1
                                        Key.DirectionUp -> -1
                                        else -> 0
                                    }
                                    // Quick presses count from the row being moved to.
                                    val from = active.takeIf { move?.isActive == true } ?: key
                                    val at = order.indexOf(from)
                                    val next = order.getOrNull(at + step)
                                    when {
                                        step == 0 || event.type != KeyEventType.KeyDown -> false
                                        next != null -> {
                                            goTo(next, true)
                                            true
                                        }
                                        // Up from the first row reaches the Update button.
                                        else -> step > 0
                                    }
                                },
                            ) {
                                if (key == below.firstOrNull()?.key) ExploreHeading()
                                if (row == null) {
                                    AppRow(
                                        favorites = favorites,
                                        dashboard = config.dashboard,
                                        state = stateOf(key),
                                        target = targetOf(key),
                                        requester = requesterOf(key),
                                        onOpen = openApp,
                                        onLongPress = { menu = MenuRequest.Favorite(it) },
                                        onAllApps = { showAllApps = true },
                                        onFocused = { onFocused(key, it) },
                                    )
                                } else {
                                    WatchRow(
                                        row = row,
                                        title = row.title(appLabels[row.packageName]),
                                        prefetch = row == top,
                                        state = stateOf(key),
                                        target = targetOf(key),
                                        requester = requesterOf(key),
                                        onOpen = {
                                            vm.noteOpened(it.packageName)
                                            context.launchWatchNext(it)
                                        },
                                        onRequestPermission = onRequestPermission,
                                        onFocused = { onFocused(key, it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            BackHandler(enabled = menu == null) { }
        }
    }

    when (val request = menu) {
        is MenuRequest.Favorite -> {
            val index = favorites.indexOfFirst { it.packageName == request.app.packageName }
            ActionMenu(
                title = request.app.label,
                onDismiss = { menu = null },
                entries = listOf(
                    MenuEntry(
                        label = stringResource(R.string.move_left),
                        enabled = index > 0,
                    ) { vm.moveFavorite(request.app.packageName, -1) },
                    MenuEntry(
                        label = stringResource(R.string.move_right),
                        enabled = index >= 0 && index < favorites.lastIndex,
                    ) { vm.moveFavorite(request.app.packageName, 1) },
                    MenuEntry(stringResource(R.string.remove_favourite)) {
                        vm.toggleFavorite(request.app.packageName)
                    },
                    MenuEntry(stringResource(R.string.app_info)) {
                        context.openAppInfo(request.app.packageName)
                    },
                ),
            )
        }
        is MenuRequest.Grid -> {
            val hidden = request.app.packageName in config.hidden
            val favorite = request.app.packageName in config.favorites
            ActionMenu(
                title = request.app.label,
                onDismiss = { menu = null },
                entries = buildList {
                    add(
                        MenuEntry(
                            if (favorite) {
                                stringResource(R.string.remove_favourite)
                            } else {
                                stringResource(R.string.add_favourite)
                            },
                        ) { vm.toggleFavorite(request.app.packageName) },
                    )
                    add(
                        MenuEntry(
                            if (hidden) stringResource(R.string.unhide_app) else stringResource(R.string.hide_app),
                        ) { vm.setHidden(request.app.packageName, hidden = !hidden) },
                    )
                    add(MenuEntry(stringResource(R.string.app_info)) { context.openAppInfo(request.app.packageName) })
                    if (!request.app.isSystem) {
                        add(MenuEntry(stringResource(R.string.uninstall)) { context.uninstallApp(request.app.packageName) })
                    }
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun Backdrop(wallpaper: WallpaperConfig, filesVersion: Int, dir: File) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(LumenColors.Glow, Color(0xFF0C0C10), LumenColors.Background),
                        center = Offset(size.width * 0.78f, size.height * 0.1f),
                        radius = size.maxDimension * 0.85f,
                    ),
                )
            },
    ) {
        val model = remember(wallpaper.image, dir) { wallpaperSource(wallpaper.image, dir) }
        if (model != null) {
            val context = LocalContext.current
            val request = remember(model, filesVersion) {
                ImageRequest.Builder(context)
                    .data(model)
                    .memoryCacheKey(MemoryCache.Key("$model#$filesVersion"))
                    .diskCacheKey("$model#$filesVersion")
                    .crossfade(300)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val dim = wallpaper.dim.takeUnless { it.isNaN() }?.coerceIn(0f, 1f) ?: 0.45f
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }
    }
}

private fun wallpaperSource(image: String?, dir: File): Any? {
    if (image.isNullOrBlank()) return null
    if (image.startsWith("http://") || image.startsWith("https://")) return image
    return runCatching {
        val root = dir.canonicalFile
        val target = File(dir, image).canonicalFile
        val inside = target.path == root.path || target.path.startsWith(root.path + File.separator)
        target.takeIf { inside && it.isFile }
    }.getOrNull()
}

@Composable
private fun rememberHeroArtSize(): PxSize {
    val screen = LocalConfiguration.current
    return rememberPxSize(
        (screen.screenWidthDp * HeroWidthFraction).dp,
        (screen.screenHeightDp * HeroHeightFraction).dp,
    )
}

@Composable
private fun Hero(item: WatchNextItem, zoom: Float) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(HeroWidthFraction)
                .fillMaxHeight(HeroHeightFraction)
                .clipToBounds(),
        ) {
            Artwork(
                data = item.heroImage(),
                size = rememberHeroArtSize(),
                alpha = 0.55f,
                modifier = Modifier.fillMaxSize().scale(zoom),
            )
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(
                        Brush.horizontalGradient(
                            0f to LumenColors.Background,
                            0.55f to Color.Transparent,
                        ),
                    )
                    drawRect(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1f to LumenColors.Background,
                        ),
                    )
                },
            )
        }
        Column(Modifier.padding(start = 48.dp, top = 64.dp).width(400.dp)) {
            Text(
                text = item.headline(),
                color = LumenColors.Ink,
                fontSize = 30.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 34.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 10f)),
            )
            val meta = item.metaLine()
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = meta,
                    color = LumenColors.Amber,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val description = item.description
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = description,
                    color = LumenColors.InkMuted,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WatchNextItem.metaLine(): String {
    val context = LocalContext.current
    val headline = headline()
    val seasonEpisode = when {
        !seasonNumber.isNullOrBlank() && !episodeNumber.isNullOrBlank() ->
            context.getString(R.string.season_episode, seasonNumber, episodeNumber)
        !seasonNumber.isNullOrBlank() -> "S$seasonNumber"
        !episodeNumber.isNullOrBlank() -> "E$episodeNumber"
        else -> null
    }
    val episode = episodeTitle?.takeUnless { it.equals(headline, ignoreCase = true) }
    val time = when {
        durationMillis <= 0L -> null
        positionMillis > 0L -> {
            val mins = ((durationMillis - positionMillis).coerceAtLeast(0L) / 60_000L).toInt().coerceAtLeast(1)
            context.getString(R.string.minutes_left, mins)
        }
        else -> {
            val mins = (durationMillis / 60_000L).toInt().coerceAtLeast(1)
            context.getString(R.string.minutes, mins)
        }
    }
    return listOfNotNull(seasonEpisode, episode, time).joinToString(" · ")
}

/** Beside the clock, because the end of the app row can be off screen. Up reaches it. */
@Composable
private fun UpdateButton(update: UpdateState, down: FocusRequester, onUpdate: () -> Unit) {
    Surface(
        onClick = onUpdate,
        modifier = Modifier.focusProperties { this.down = down }.mouseClickable(onClick = onUpdate),
        shape = ClickableSurfaceDefaults.shape(CardCorner),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LumenColors.Raised,
            contentColor = LumenColors.Amber,
            focusedContainerColor = LumenColors.Amber,
            focusedContentColor = LumenColors.AmberDeep,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = when (update) {
                is UpdateState.Available -> if (update.failed) {
                    stringResource(R.string.update_retry)
                } else {
                    stringResource(R.string.update_to, update.version)
                }
                else -> stringResource(R.string.update_downloading)
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun Clock() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val wait = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(wait.coerceAtLeast(250L))
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val text = remember(now, pattern) {
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now))
    }
    Text(
        text = text,
        style = TextStyle(
            color = LumenColors.Ink,
            fontSize = 22.sp,
            fontFeatureSettings = "tnum",
            shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 8f),
        ),
    )
}

@Composable
private fun ExploreHeading() {
    Text(
        text = stringResource(R.string.explore),
        modifier = Modifier.padding(start = ScreenMargin, bottom = 10.dp),
        color = LumenColors.Ink,
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium,
    )
}

/** What the row holds and whose it is, such as "Continue watching · Jellyfin". */
@Composable
private fun HomeRow.title(app: String?): String {
    val what = when (kind) {
        RowKind.Permission -> return stringResource(R.string.continue_watching)
        RowKind.Resume -> stringResource(R.string.continue_watching)
        RowKind.Videos -> stringResource(R.string.new_videos)
        RowKind.Channel -> name
    }
    return when {
        what == null -> app ?: packageName
        app == null || app == what -> what
        else -> stringResource(R.string.row_of_app, what, app)
    }
}

/** A row of cards from edge to edge. Left and Right stop at its ends instead of leaving it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardRow(state: LazyListState, spacing: Dp, content: LazyListScope.() -> Unit) {
    val margin = with(LocalDensity.current) { ScreenMargin.toPx() }
    val spec = remember(margin) { KeysOnlyBringIntoViewSpec(MarginBringIntoViewSpec(margin)) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyRow(
            state = state,
            modifier = Modifier.wheelScrollsRow(state),
            contentPadding = PaddingValues(horizontal = ScreenMargin, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

private fun Modifier.stopAtEnds(first: Boolean, last: Boolean): Modifier = focusProperties {
    if (first) left = FocusRequester.Cancel
    if (last) right = FocusRequester.Cancel
}

@Composable
private fun WatchRow(
    row: HomeRow,
    title: String,
    prefetch: Boolean,
    state: LazyListState,
    target: String?,
    requester: FocusRequester,
    onOpen: (WatchNextItem) -> Unit,
    onRequestPermission: () -> Unit,
    onFocused: (String) -> Unit,
) {
    val context = LocalContext.current
    val items = row.items
    val portrait = items.count { it.isPortrait } * 2 > items.size
    val width = if (portrait) PosterCardWidth else WatchCardWidth
    val shape = if (portrait) Portrait else Landscape
    val cardSize = rememberPxSize(width, width / shape)
    val heroSize = rememberHeroArtSize()
    if (prefetch) {
        LaunchedEffect(items, cardSize, heroSize) {
            // Hero size wins when both URLs match, so a small card decode cannot
            // replace the art behind the title.
            val queued = HashSet<String>()
            for (item in items) {
                val hero = item.heroImage()
                val card = item.cardImage()
                if (hero != null && queued.add(hero)) prefetchArtwork(context, hero, heroSize)
                if (card != null && queued.add(card)) prefetchArtwork(context, card, cardSize)
            }
        }
    }
    Text(
        text = title,
        modifier = Modifier.padding(start = ScreenMargin),
        color = LumenColors.InkMuted,
        fontSize = 14.sp,
        maxLines = 1,
    )
    CardRow(state, spacing = 18.dp) {
        if (row.kind == RowKind.Permission) {
            item(key = PermissionId) {
                PosterCard(
                    onClick = onRequestPermission,
                    modifier = Modifier.width(WatchCardWidth).stopAtEnds(first = true, last = true),
                    focusRequester = requester,
                    onFocusChange = { if (it) onFocused(PermissionId) },
                ) {
                    Text(
                        text = stringResource(R.string.allow_continue_watching),
                        modifier = Modifier.align(Alignment.Center).padding(12.dp),
                        color = LumenColors.Ink,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        itemsIndexed(items, key = { _, item -> item.id }, contentType = { _, _ -> "watch" }) { index, item ->
            val id = item.id.toString()
            WatchCard(
                item = item,
                artSize = cardSize,
                aspectRatio = shape,
                modifier = Modifier.width(width).stopAtEnds(index == 0, index == items.lastIndex),
                focusRequester = requester.takeIf { id == target },
                onOpen = { onOpen(item) },
                onFocused = { onFocused(id) },
            )
        }
    }
}

@Composable
private fun WatchCard(
    item: WatchNextItem,
    artSize: PxSize,
    aspectRatio: Float,
    modifier: Modifier,
    focusRequester: FocusRequester?,
    onOpen: () -> Unit,
    onFocused: () -> Unit,
) {
    PosterCard(
        onClick = onOpen,
        modifier = modifier,
        focusRequester = focusRequester,
        onFocusChange = { if (it) onFocused() },
        aspectRatio = aspectRatio,
    ) {
        val art = item.cardImage()
        if (art != null) {
            Artwork(
                data = art,
                size = artSize,
                contentDescription = item.headline(),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = item.headline(),
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                color = LumenColors.Ink,
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(28.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))),
                ),
        )
        val fraction = item.progress()
        if (fraction != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(LumenColors.Amber),
            )
        }
    }
}

@Composable
private fun AppRow(
    favorites: List<AppEntry>,
    dashboard: String?,
    state: LazyListState,
    target: String?,
    requester: FocusRequester,
    onOpen: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onAllApps: () -> Unit,
    onFocused: (String) -> Unit,
) {
    val page = dashboard?.trim()?.takeIf { it.isNotEmpty() }
    CardRow(state, spacing = 16.dp) {
        itemsIndexed(favorites, key = { _, app -> app.packageName }) { index, app ->
            AppBanner(
                app = app,
                modifier = Modifier.width(144.dp).stopAtEnds(first = index == 0, last = false),
                focusRequester = requester.takeIf { app.packageName == target },
                onClick = { onOpen(app) },
                onLongClick = { onLongPress(app) },
                onFocused = { onFocused(app.packageName) },
            )
        }
        if (page != null) {
            item(key = DashboardId) {
                val context = LocalContext.current
                PosterCard(
                    onClick = { context.openDashboard(page) },
                    modifier = Modifier.width(144.dp).stopAtEnds(first = favorites.isEmpty(), last = false),
                    focusRequester = requester.takeIf { target == DashboardId },
                    onFocusChange = { if (it) onFocused(DashboardId) },
                ) {
                    DashboardGlyph()
                }
            }
        }
        item(key = AllAppsId) {
            PosterCard(
                onClick = onAllApps,
                modifier = Modifier
                    .width(144.dp)
                    .stopAtEnds(first = favorites.isEmpty() && page == null, last = true),
                focusRequester = requester.takeIf { target == AllAppsId },
                onFocusChange = { if (it) onFocused(AllAppsId) },
            ) {
                AllAppsGlyph()
            }
        }
    }
}

@Composable
private fun AppBanner(
    app: AppEntry,
    modifier: Modifier,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFocused: () -> Unit,
) {
    PosterCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        focusRequester = focusRequester,
        onFocusChange = { if (it) onFocused() },
    ) {
        val banner = app.banner
        if (banner != null) {
            val wide = banner.width >= banner.height * 1.3f
            Image(
                bitmap = banner,
                contentDescription = app.label,
                contentScale = if (wide) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(if (wide) 0.dp else 12.dp),
            )
        } else {
            Text(
                text = app.label,
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
                color = LumenColors.Ink,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BoxScope.DashboardGlyph() {
    Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
            val gap = 3.dp.toPx()
            val bar = (size.width - gap * 2) / 3f
            val radius = CornerRadius(1.5.dp.toPx())
            val heights = floatArrayOf(0.45f, 0.85f, 0.62f)
            heights.forEachIndexed { index, fraction ->
                val barHeight = size.height * fraction
                drawRoundRect(
                    color = LumenColors.Amber,
                    topLeft = Offset(index * (bar + gap), size.height - barHeight),
                    size = Size(bar, barHeight),
                    cornerRadius = radius,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.grafana),
            color = LumenColors.Ink,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun BoxScope.AllAppsGlyph() {
    Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            val gap = 3.dp.toPx()
            val cell = (size.minDimension - gap) / 2f
            val radius = CornerRadius(1.5.dp.toPx())
            repeat(2) { row ->
                repeat(2) { col ->
                    drawRoundRect(
                        color = LumenColors.Amber,
                        topLeft = Offset(col * (cell + gap), row * (cell + gap)),
                        size = Size(cell, cell),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.all_apps),
            color = LumenColors.Ink,
            fontSize = 13.sp,
        )
    }
}
