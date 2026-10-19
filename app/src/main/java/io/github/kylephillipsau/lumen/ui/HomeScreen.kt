package io.github.kylephillipsau.lumen.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.kylephillipsau.lumen.LauncherViewModel
import io.github.kylephillipsau.lumen.R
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
import io.github.kylephillipsau.lumen.openAppInfo
import io.github.kylephillipsau.lumen.uninstallApp
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeZone { None, Watch, Apps }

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

    val cwState = rememberLazyListState()
    val appState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val firstAppFocus = remember { FocusRequester() }
    val allAppsFocus = remember { FocusRequester() }

    val showWatchRow = config.continueWatching.enabled && (programs.isNotEmpty() || !hasPermission)

    LaunchedEffect(homeNonce) {
        if (homeNonce == 0) return@LaunchedEffect
        showAllApps = false
        menu = null
        returnToAllApps = false
        armAllApps = false
        zone = HomeZone.None
        pendingHomeFocus = true
    }

    // Scroll before requesting focus. An off-screen lazy item throws.
    LaunchedEffect(pendingHomeFocus, watchReady, appsReady, showAllApps) {
        if (!pendingHomeFocus || !watchReady || !appsReady || showAllApps) return@LaunchedEffect
        if (showWatchRow && programs.isNotEmpty()) cwState.scrollToStart()
        appState.scrollToStart()
        withFrameNanos { }
        val target = if (!showWatchRow && favorites.isEmpty()) allAppsFocus else firstFocus
        target.focusWhenReady()
        pendingHomeFocus = false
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
        val hero = if (zone == HomeZone.Watch) programs.firstOrNull { it.id == focusedWatchId } else null
        AnimatedContent(
            targetState = hero,
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart,
            transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(180)) },
            contentKey = { it?.id },
            label = "hero",
        ) { item ->
            if (item != null) Hero(item)
        }

        if (showAllApps) {
            AllAppsScreen(
                apps = gridApps,
                hidden = hiddenApps,
                onOpen = { context.launchApp(it.packageName, it.label) },
                onLongPress = { menu = MenuRequest.Grid(it) },
            )
            BackHandler(enabled = menu == null) {
                // Arm before the rows compose, so the All apps tile is attached
                // on the first frame and can take focus as the row is entered.
                armAllApps = true
                showAllApps = false
                returnToAllApps = true
            }
        } else {
            HomeRows(
                config = config,
                favorites = favorites,
                programs = programs,
                hasPermission = hasPermission,
                showWatchRow = showWatchRow,
                cwState = cwState,
                appState = appState,
                firstFocus = firstFocus,
                firstAppFocus = firstAppFocus,
                allAppsFocus = allAppsFocus,
                armAllApps = armAllApps,
                onWatchFocus = { id ->
                    focusedWatchId = id
                    zone = HomeZone.Watch
                },
                onAppFocus = { zone = HomeZone.Apps },
                onOpenProgram = { context.launchWatchNext(it) },
                onOpenApp = { context.launchApp(it.packageName, it.label) },
                onLongPressApp = { menu = MenuRequest.Favorite(it) },
                onAllApps = { showAllApps = true },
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

@Composable
private fun HomeRows(
    config: LumenConfig,
    favorites: List<AppEntry>,
    programs: List<WatchNextItem>,
    hasPermission: Boolean,
    showWatchRow: Boolean,
    cwState: LazyListState,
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
    onRequestPermission: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(bottom = 27.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 27.dp, end = 48.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (config.clock) Clock()
        }
        Spacer(Modifier.weight(1f))
        if (showWatchRow) {
            WatchRow(
                programs = programs,
                hasPermission = hasPermission,
                state = cwState,
                firstFocus = firstFocus,
                downFocus = if (favorites.isEmpty()) allAppsFocus else firstAppFocus,
                onOpen = onOpenProgram,
                onRequestPermission = onRequestPermission,
                onWatchFocus = onWatchFocus,
            )
            Spacer(Modifier.height(16.dp))
        }
        AppRow(
            favorites = favorites,
            state = appState,
            firstFocus = firstFocus,
            firstAppFocus = firstAppFocus,
            allAppsFocus = allAppsFocus,
            armAllApps = armAllApps,
            focusFirstHere = !showWatchRow,
            onOpen = onOpenApp,
            onLongPress = onLongPressApp,
            onAllApps = onAllApps,
            onFocused = onAppFocus,
        )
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
private fun Hero(item: WatchNextItem) {
    Box(Modifier.fillMaxSize()) {
        HeroArt(item)
    }
}

@Composable
private fun BoxScope.HeroArt(item: WatchNextItem) {
    val art = item.heroImage()
    if (art != null) {
        AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.62f)
                .fillMaxHeight(0.66f),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.62f)
                .fillMaxHeight(0.66f)
                .background(
                    Brush.horizontalGradient(
                        0f to LumenColors.Background,
                        0.55f to Color.Transparent,
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.62f)
                .fillMaxHeight(0.66f)
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Transparent,
                        1f to LumenColors.Background,
                    ),
                ),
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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun WatchRow(
    programs: List<WatchNextItem>,
    hasPermission: Boolean,
    state: LazyListState,
    firstFocus: FocusRequester,
    downFocus: FocusRequester,
    onOpen: (WatchNextItem) -> Unit,
    onRequestPermission: () -> Unit,
    onWatchFocus: (Long?) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.continue_watching),
            modifier = Modifier.padding(start = 48.dp, bottom = 4.dp),
            color = LumenColors.InkMuted,
            fontSize = 14.sp,
        )
        LazyRow(
            state = state,
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (!hasPermission) {
                item(key = "permission") {
                    Box(Modifier.padding(vertical = 8.dp)) {
                        PosterCard(
                            onClick = onRequestPermission,
                            modifier = Modifier.width(208.dp).focusProperties { down = downFocus },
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
                itemsIndexed(programs, key = { _, item -> item.id }) { index, item ->
                    Box(Modifier.padding(vertical = 8.dp)) {
                        WatchCard(
                            item = item,
                            focusRequester = if (index == 0) firstFocus else null,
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
    focusRequester: FocusRequester?,
    downFocus: FocusRequester,
    onOpen: () -> Unit,
    onFocused: () -> Unit,
) {
    PosterCard(
        onClick = onOpen,
        // Directional search in this row picks the last child. Point Down at the
        // first favourite so Continue watching does not land on All apps.
        modifier = Modifier.width(208.dp).focusProperties { down = downFocus },
        focusRequester = focusRequester,
        onFocusChange = { if (it) onFocused() },
    ) {
        val art = item.cardImage()
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = item.headline(),
                contentScale = ContentScale.Crop,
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
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 48.dp),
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
        item(key = "all-apps") {
            Box(Modifier.padding(vertical = 8.dp)) {
                PosterCard(
                    onClick = onAllApps,
                    modifier = Modifier.width(144.dp),
                    focusRequester = if (armAllApps || favorites.isEmpty()) allAppsFocus else null,
                    onFocusChange = { if (it) onFocused() },
                ) {
                    AllAppsGlyph()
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
