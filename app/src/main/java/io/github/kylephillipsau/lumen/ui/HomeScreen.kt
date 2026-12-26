package io.github.kylephillipsau.lumen.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRestorer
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
import io.github.kylephillipsau.lumen.data.LumenConfig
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
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeZone { None, Watch, Vlc, Videos, Apps }

private const val HeroWidthFraction = 0.62f
private const val HeroHeightFraction = 0.66f

/** YouTube's 4:3 thumbnails carry black bars. This pushes them out of the hero. */
private const val VideoArtZoom = 1.07f

private val ScreenMargin = 48.dp

internal val WatchCardWidth = 208.dp
internal val WatchCardHeight = WatchCardWidth * 9f / 16f

/**
 * On a leanback device Foundation parks the focused card 30% from the left,
 * so this row slides on every press. An empty spec is the documented opt-out:
 * scroll only when the card would leave the row.
 */
@OptIn(ExperimentalFoundationApi::class)
private object DefaultBringIntoViewSpec : BringIntoViewSpec

/**
 * The app row runs to the screen edges and insets its content instead. The default spec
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

@OptIn(ExperimentalFoundationApi::class)
private val HomeBringIntoViewSpec = KeysOnlyBringIntoViewSpec(DefaultBringIntoViewSpec)

private sealed interface MenuRequest {
    data class Favorite(val app: AppEntry) : MenuRequest
    data class Grid(val app: AppEntry) : MenuRequest
}

@Composable
internal fun LumenScreen(
    vm: LauncherViewModel,
    onRequestPermission: () -> Unit,
) {
    val config by vm.config.collectAsStateWithLifecycle()
    val filesVersion by vm.filesVersion.collectAsStateWithLifecycle()
    val favorites by vm.favoriteApps.collectAsStateWithLifecycle()
    val programs by vm.continueWatching.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val vlc by vm.vlc.collectAsStateWithLifecycle()
    val videos by vm.newVideos.collectAsStateWithLifecycle()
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
    var returnToAllApps by remember { mutableStateOf(false) }
    var armAllApps by remember { mutableStateOf(false) }
    var zone by remember { mutableStateOf(HomeZone.None) }
    var focusedWatchId by remember { mutableStateOf<Long?>(null) }

    // Continue watching, VLC and New videos share one place on screen, so the art
    // above keeps its room. This is the one asked for. Null is the first.
    var wantedRow by remember { mutableStateOf<HomeZone?>(null) }
    var rowTarget by remember { mutableStateOf<Long?>(null) }
    var focusRow by remember { mutableStateOf(false) }
    val lastFocused = remember { mutableMapOf<HomeZone, Long?>() }

    val cwState = rememberLazyListState()
    val vlcState = rememberLazyListState()
    val videoState = rememberLazyListState()
    val itemsOf = { zone: HomeZone? ->
        when (zone) {
            HomeZone.Watch -> programs
            HomeZone.Vlc -> vlc
            HomeZone.Videos -> videos
            else -> emptyList()
        }
    }
    val stateOf = { zone: HomeZone? ->
        when (zone) {
            HomeZone.Vlc -> vlcState
            HomeZone.Videos -> videoState
            else -> cwState
        }
    }
    val appState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val firstAppFocus = remember { FocusRequester() }
    val allAppsFocus = remember { FocusRequester() }

    val showWatchRow = config.continueWatching.enabled && (programs.isNotEmpty() || !hasPermission)
    val rows = buildList {
        if (showWatchRow) add(HomeZone.Watch)
        if (vlc.isNotEmpty()) {
            // Whichever was used last goes on top. Both lists are newest first.
            val newer = programs.isNotEmpty() &&
                vlc.first().lastEngagementMillis > programs.first().lastEngagementMillis
            add(if (newer) 0 else size, HomeZone.Vlc)
        }
        if (videos.isNotEmpty()) add(HomeZone.Videos)
    }
    val row = if (wantedRow in rows) wantedRow else rows.firstOrNull()
    val switchRow = { next: HomeZone ->
        rowTarget = lastFocused[next]
        wantedRow = next
        focusRow = true
    }

    LaunchedEffect(homeNonce) {
        if (homeNonce == 0) return@LaunchedEffect
        showAllApps = false
        menu = null
        returnToAllApps = false
        armAllApps = false
        zone = HomeZone.None
        wantedRow = null
        rowTarget = null
        focusRow = false
        lastFocused.clear()
        pendingHomeFocus = true
    }

    // Scroll before requesting focus. An off-screen lazy item throws.
    LaunchedEffect(pendingHomeFocus, watchReady, appsReady, showAllApps) {
        if (!pendingHomeFocus || !watchReady || !appsReady || showAllApps) return@LaunchedEffect
        if (itemsOf(row).isNotEmpty()) stateOf(row).scrollToStart()
        appState.scrollToStart()
        withFrameNanos { }
        val homeIsEmpty = row == null && favorites.isEmpty() && config.dashboard.isNullOrBlank()
        val target = if (homeIsEmpty) allAppsFocus else firstFocus
        target.focusWhenReady()
        // A card that already had focus doesn't report it again, and the hero would stay hidden.
        val first = itemsOf(row).firstOrNull()
        if (zone == HomeZone.None && row != null && first != null) {
            focusedWatchId = first.id
            zone = row
        }
        pendingHomeFocus = false
    }

    LaunchedEffect(focusRow, row) {
        if (!focusRow) return@LaunchedEffect
        val items = itemsOf(row)
        val state = stateOf(row)
        withFrameNanos { }
        val index = items.indexOfFirst { it.id == rowTarget }.coerceAtLeast(0)
        if (state.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            runCatching { state.scrollToItem(index) }
            withFrameNanos { }
        }
        firstFocus.focusWhenReady()
        focusRow = false
    }

    LaunchedEffect(returnToAllApps, showAllApps) {
        if (!returnToAllApps || showAllApps) return@LaunchedEffect
        // Attach the requester only for this move. Leaving it on the tile makes
        // Down from Continue watching land there instead of the nearest app.
        armAllApps = true
        withFrameNanos { }
        allAppsFocus.focusWhenReady()
        returnToAllApps = false
        armAllApps = false
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(config.wallpaper, filesVersion, vm.wallpaperDir)
        val hero = itemsOf(zone).firstOrNull { it.id == focusedWatchId }
        if (hero != null) Hero(hero, zoom = if (zone == HomeZone.Videos) VideoArtZoom else 1f)

        if (showAllApps) {
            val closeAllApps = {
                // Arm before the rows compose, so the All apps tile is attached
                // on the first frame and can take focus as the row is entered.
                armAllApps = true
                showAllApps = false
                returnToAllApps = true
            }
            AllAppsScreen(
                apps = gridApps,
                hidden = hiddenApps,
                onOpen = { context.launchApp(it.packageName, it.label) },
                onLongPress = { menu = MenuRequest.Grid(it) },
                onBack = closeAllApps,
            )
            BackHandler(enabled = menu == null, onBack = closeAllApps)
        } else {
            HomeRows(
                config = config,
                favorites = favorites,
                items = itemsOf(row),
                hasPermission = hasPermission,
                rows = rows,
                row = row,
                rowState = stateOf(row),
                rowTarget = rowTarget,
                onSwitchRow = switchRow,
                appState = appState,
                firstFocus = firstFocus,
                firstAppFocus = firstAppFocus,
                allAppsFocus = allAppsFocus,
                armAllApps = armAllApps,
                onWatchFocus = { id ->
                    focusedWatchId = id
                    zone = row ?: HomeZone.None
                    if (row != null) lastFocused[row] = id
                },
                onAppFocus = { zone = HomeZone.Apps },
                onOpenProgram = { context.launchWatchNext(it) },
                onOpenApp = { context.launchApp(it.packageName, it.label) },
                onLongPressApp = { menu = MenuRequest.Favorite(it) },
                onAllApps = { showAllApps = true },
                update = update,
                onUpdate = vm::installUpdate,
                onRequestPermission = onRequestPermission,
            )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeRows(
    config: LumenConfig,
    favorites: List<AppEntry>,
    items: List<WatchNextItem>,
    hasPermission: Boolean,
    rows: List<HomeZone>,
    row: HomeZone?,
    rowState: LazyListState,
    rowTarget: Long?,
    onSwitchRow: (HomeZone) -> Unit,
    appState: LazyListState,
    firstFocus: FocusRequester,
    firstAppFocus: FocusRequester,
    allAppsFocus: FocusRequester,
    armAllApps: Boolean,
    onWatchFocus: (Long?) -> Unit,
    onAppFocus: () -> Unit,
    onOpenProgram: (WatchNextItem) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onLongPressApp: (AppEntry) -> Unit,
    onAllApps: () -> Unit,
    update: UpdateState,
    onUpdate: () -> Unit,
    onRequestPermission: () -> Unit,
) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides HomeBringIntoViewSpec) {
        Column(Modifier.fillMaxSize().padding(bottom = 27.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 27.dp, end = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (update != UpdateState.None) UpdateButton(update, onUpdate)
                if (config.clock) Clock()
            }
            Spacer(Modifier.weight(1f))
            if (row != null) {
                RowTitles(rows = rows, row = row, onPick = onSwitchRow)
                // Keyed, so the two rows never share cards or focus.
                key(row) {
                    WatchRow(
                        programs = items,
                        hasPermission = hasPermission,
                        state = rowState,
                        targetId = rowTarget,
                        modifier = Modifier.onPreviewKeyEvent { event ->
                            val step = when (event.key) {
                                Key.DirectionDown -> 1
                                Key.DirectionUp -> -1
                                else -> 0
                            }
                            val next = if (step == 0) null else rows.getOrNull(rows.indexOf(row) + step)
                            if (next == null || event.type != KeyEventType.KeyDown) {
                                false
                            } else {
                                onSwitchRow(next)
                                true
                            }
                        },
                        firstFocus = firstFocus,
                        downFocus = if (favorites.isEmpty() && config.dashboard.isNullOrBlank()) {
                            allAppsFocus
                        } else {
                            firstAppFocus
                        },
                        onOpen = onOpenProgram,
                        onRequestPermission = onRequestPermission,
                        onWatchFocus = onWatchFocus,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            AppRow(
                favorites = favorites,
                dashboard = config.dashboard,
                state = appState,
                firstFocus = firstFocus,
                firstAppFocus = firstAppFocus,
                allAppsFocus = allAppsFocus,
                armAllApps = armAllApps,
                focusFirstHere = row == null,
                onOpen = onOpenApp,
                onLongPress = onLongPressApp,
                onAllApps = onAllApps,
                onFocused = onAppFocus,
            )
        }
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
private fun UpdateButton(update: UpdateState, onUpdate: () -> Unit) {
    Surface(
        onClick = onUpdate,
        modifier = Modifier.mouseClickable(onClick = onUpdate),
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

/** Names the row on show. With several rows, the other names can be clicked. */
@Composable
private fun RowTitles(rows: List<HomeZone>, row: HomeZone, onPick: (HomeZone) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    Row(
        modifier = Modifier.padding(start = 48.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        rows.forEach { zone ->
            Text(
                text = stringResource(
                    when (zone) {
                        HomeZone.Vlc -> R.string.vlc
                        HomeZone.Videos -> R.string.new_videos
                        else -> R.string.continue_watching
                    },
                ),
                modifier = Modifier.pointerInput(zone) { detectTapGestures { pick(zone) } },
                color = if (zone == row) LumenColors.InkMuted else LumenColors.InkDim,
                fontSize = 14.sp,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WatchRow(
    programs: List<WatchNextItem>,
    hasPermission: Boolean,
    state: LazyListState,
    targetId: Long?,
    modifier: Modifier,
    firstFocus: FocusRequester,
    downFocus: FocusRequester,
    onOpen: (WatchNextItem) -> Unit,
    onRequestPermission: () -> Unit,
    onWatchFocus: (Long?) -> Unit,
) {
    val context = LocalContext.current
    val cardSize = rememberPxSize(WatchCardWidth, WatchCardHeight)
    val heroSize = rememberHeroArtSize()
    LaunchedEffect(programs, cardSize, heroSize) {
        // Hero size wins when both URLs match, so a small card decode cannot
        // replace the art behind the title.
        val queued = HashSet<String>()
        for (item in programs) {
            val hero = item.heroImage()
            val card = item.cardImage()
            if (hero != null && queued.add(hero)) prefetchArtwork(context, hero, heroSize)
            if (card != null && queued.add(card)) prefetchArtwork(context, card, cardSize)
        }
    }
    // The card to focus on arrival: the last one used in this row, or the first.
    val target = programs.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
    Column(modifier) {
        LazyRow(
            state = state,
            // Outside the clip, so the end card stays inset. contentPadding sits
            // inside the clip and the scroll pulls that space off screen.
            modifier = Modifier.padding(horizontal = 48.dp).wheelScrollsRow(state).focusRestorer(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (!hasPermission) {
                item(key = "permission") {
                    Box(Modifier.padding(vertical = 8.dp)) {
                        PosterCard(
                            onClick = onRequestPermission,
                            modifier = Modifier.width(WatchCardWidth).focusProperties { down = downFocus },
                            focusRequester = firstFocus,
                            onFocusChange = { if (it) onWatchFocus(null) },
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
            } else {
                itemsIndexed(
                    programs,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "watch" },
                ) { index, item ->
                    Box(Modifier.padding(vertical = 8.dp)) {
                        WatchCard(
                            item = item,
                            artSize = cardSize,
                            focusRequester = if (index == target) firstFocus else null,
                            downFocus = downFocus,
                            onOpen = { onOpen(item) },
                            onFocused = { onWatchFocus(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchCard(
    item: WatchNextItem,
    artSize: PxSize,
    focusRequester: FocusRequester?,
    downFocus: FocusRequester,
    onOpen: () -> Unit,
    onFocused: () -> Unit,
) {
    PosterCard(
        onClick = onOpen,
        // Directional search in this row picks the last child. Point Down at the
        // first favourite so Continue watching does not land on All apps.
        modifier = Modifier.width(WatchCardWidth).focusProperties { down = downFocus },
        focusRequester = focusRequester,
        onFocusChange = { if (it) onFocused() },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    favorites: List<AppEntry>,
    dashboard: String?,
    state: LazyListState,
    firstFocus: FocusRequester,
    firstAppFocus: FocusRequester,
    allAppsFocus: FocusRequester,
    armAllApps: Boolean,
    focusFirstHere: Boolean,
    onOpen: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onAllApps: () -> Unit,
    onFocused: () -> Unit,
) {
    // No focusRestorer here. Its enter handler redirects whichever child search
    // found back to a saved child, and the first save was All apps.
    val margin = with(LocalDensity.current) { ScreenMargin.toPx() }
    val spec = remember(margin) { KeysOnlyBringIntoViewSpec(MarginBringIntoViewSpec(margin)) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyRow(
            state = state,
            modifier = Modifier.wheelScrollsRow(state),
            contentPadding = PaddingValues(horizontal = ScreenMargin),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(favorites, key = { _, app -> app.packageName }) { index, app ->
                Box(Modifier.padding(vertical = 8.dp)) {
                    AppBanner(
                        app = app,
                        modifier = Modifier.width(144.dp),
                        focusRequester = if (index == 0) {
                            if (focusFirstHere) firstFocus else firstAppFocus
                        } else {
                            null
                        },
                        onClick = { onOpen(app) },
                        onLongClick = { onLongPress(app) },
                        onFocused = onFocused,
                    )
                }
            }
            val page = dashboard?.trim()?.takeIf { it.isNotEmpty() }
            if (page != null) {
                item(key = "dashboard") {
                    val context = LocalContext.current
                    Box(Modifier.padding(vertical = 8.dp)) {
                        PosterCard(
                            onClick = { context.openDashboard(page) },
                            modifier = Modifier.width(144.dp),
                            focusRequester = if (favorites.isNotEmpty()) {
                                null
                            } else if (focusFirstHere) {
                                firstFocus
                            } else {
                                firstAppFocus
                            },
                            onFocusChange = { if (it) onFocused() },
                        ) {
                            DashboardGlyph()
                        }
                    }
                }
            }
            item(key = "all-apps") {
                Box(Modifier.padding(vertical = 8.dp)) {
                    PosterCard(
                        onClick = onAllApps,
                        modifier = Modifier.width(144.dp),
                        focusRequester = if (armAllApps || (favorites.isEmpty() && page == null)) {
                            allAppsFocus
                        } else {
                            null
                        },
                        onFocusChange = { if (it) onFocused() },
                    ) {
                        AllAppsGlyph()
                    }
                }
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
