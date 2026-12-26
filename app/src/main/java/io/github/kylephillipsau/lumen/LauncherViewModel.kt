package io.github.kylephillipsau.lumen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.tv.TvContract
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.kylephillipsau.lumen.data.AppEntry
import io.github.kylephillipsau.lumen.data.AppsRepository
import io.github.kylephillipsau.lumen.data.ConfigStore
import io.github.kylephillipsau.lumen.data.ExploreRepository
import io.github.kylephillipsau.lumen.data.HomeRow
import io.github.kylephillipsau.lumen.data.LumenConfig
import io.github.kylephillipsau.lumen.data.READ_TV_LISTINGS
import io.github.kylephillipsau.lumen.data.WatchNextItem
import io.github.kylephillipsau.lumen.data.WatchNextRepository
import io.github.kylephillipsau.lumen.data.exploreRows
import io.github.kylephillipsau.lumen.data.resumeRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(FlowPreview::class)
class LauncherViewModel(app: android.app.Application) : AndroidViewModel(app) {

    private val configStore = (app as LumenApp).configStore
    private val appsRepo = AppsRepository(app)
    private val watchRepo = WatchNextRepository(app)
    private val exploreRepo = ExploreRepository(app)

    /** When Lumen last opened each app. */
    private val openedPrefs = app.getSharedPreferences("opened", Context.MODE_PRIVATE)

    val config: StateFlow<LumenConfig> = configStore.config
    private val updater = (app as LumenApp).updater
    val update: StateFlow<UpdateState> = updater.state
    val filesVersion: StateFlow<Int> = configStore.filesVersion
    val wallpaperDir: File get() = configStore.dir

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    private val _watch = MutableStateFlow<List<WatchNextItem>>(emptyList())
    private val _channels = MutableStateFlow<List<HomeRow>>(emptyList())
    private val _opened = MutableStateFlow(readOpened())
    private val _hasPermission = MutableStateFlow(false)
    private val _watchReady = MutableStateFlow(false)
    private val _appsReady = MutableStateFlow(false)
    private val _homeNonce = MutableStateFlow(0)

    val hasListingsPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()
    val watchReady: StateFlow<Boolean> = _watchReady.asStateFlow()
    val appsReady: StateFlow<Boolean> = _appsReady.asStateFlow()

    /** Increments when Home is pressed, so the UI returns to the first card. */
    val homeNonce: StateFlow<Int> = _homeNonce.asStateFlow()

    val favoriteApps: StateFlow<List<AppEntry>> = combine(_apps, config) { apps, cfg ->
        val byPkg = apps.associateBy { it.packageName }
        cfg.favorites.mapNotNull { pkg ->
            if (pkg in cfg.hidden) null else byPkg[pkg]
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val gridApps: StateFlow<List<AppEntry>> = combine(_apps, config) { apps, cfg ->
        apps.filter { it.packageName !in cfg.hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenApps: StateFlow<List<AppEntry>> = combine(_apps, config) { apps, cfg ->
        val byPkg = apps.associateBy { it.packageName }
        cfg.hidden.mapNotNull { byPkg[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** App names by package, for the row titles. */
    val appLabels: StateFlow<Map<String, String>> = _apps
        .map { apps -> apps.associate { it.packageName to it.label } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** One row for each app with something to carry on with, the app opened last first. */
    val resume: StateFlow<List<HomeRow>> = combine(_watch, config, _opened, ::resumeRows)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val explore: StateFlow<List<HomeRow>> = combine(_channels, resume, config, _opened, ::exploreRows)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val channelSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val watchSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val packageSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val watchObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshWatchNext()
        }
    }

    private val channelsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            channelSignals.tryEmit(Unit)
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            packageSignals.tryEmit(Unit)
        }
    }

    init {
        viewModelScope.launch {
            config.map { it.showNonTvApps }.distinctUntilChanged().collect { reloadApps() }
        }
        viewModelScope.launch {
            watchSignals.debounce(250).collect {
                val items = withContext(Dispatchers.IO) { watchRepo.load() }
                _watch.value = items
                _watchReady.value = true
            }
        }
        viewModelScope.launch {
            _channels.value = withContext(Dispatchers.IO) { exploreRepo.load() }
            // Apps clear their channels and add them back row by row. Wait for them to finish.
            channelSignals.debounce(2_000).collect {
                _channels.value = withContext(Dispatchers.IO) { exploreRepo.load() }
            }
        }
        viewModelScope.launch {
            packageSignals.debounce(400).collect {
                reloadApps()
                // An app that was removed takes its rows with it, without a word from TvProvider.
                refreshWatchNext()
                channelSignals.tryEmit(Unit)
            }
        }
        refreshPermission()
        refreshWatchNext()
        app.contentResolver.registerContentObserver(
            TvContract.WatchNextPrograms.CONTENT_URI,
            true,
            watchObserver,
        )
        app.contentResolver.registerContentObserver(
            TvContract.PreviewPrograms.CONTENT_URI,
            true,
            channelsObserver,
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun installUpdate() = updater.install()

    /** Shows on the next return to Home, so the rows don't move while the app is opening. */
    fun noteOpened(packageName: String) {
        openedPrefs.edit { putLong(packageName, System.currentTimeMillis()) }
    }

    private fun readOpened(): Map<String, Long> =
        openedPrefs.all.mapNotNull { (app, time) -> (time as? Long)?.let { app to it } }.toMap()

    fun onResume() {
        _opened.value = readOpened()
        updater.checkIfDue()
        configStore.reload()
        refreshPermission()
        refreshWatchNext()
        channelSignals.tryEmit(Unit)
    }

    fun onHomePressed() {
        _homeNonce.update { it + 1 }
    }

    fun refreshPermission() {
        _hasPermission.value = ContextCompat.checkSelfPermission(
            getApplication(),
            READ_TV_LISTINGS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun refreshWatchNext() {
        watchSignals.tryEmit(Unit)
    }

    fun toggleFavorite(packageName: String) {
        configStore.update { cfg ->
            val favorites = if (packageName in cfg.favorites) {
                cfg.favorites - packageName
            } else {
                cfg.favorites + packageName
            }
            cfg.copy(favorites = favorites)
        }
    }

    /** Moves a favourite among the apps that are actually on the row. */
    fun moveFavorite(packageName: String, delta: Int) {
        configStore.update { cfg ->
            val installed = _apps.value.map { it.packageName }.toSet()
            val visible = cfg.favorites.filter { it in installed && it !in cfg.hidden }
            val index = visible.indexOf(packageName)
            val target = index + delta
            if (index < 0 || target !in visible.indices) return@update cfg
            val reordered = visible.toMutableList()
            reordered.add(target, reordered.removeAt(index))
            val missing = cfg.favorites.filter { it !in installed || it in cfg.hidden }
            cfg.copy(favorites = reordered + missing)
        }
    }

    fun setHidden(packageName: String, hidden: Boolean) {
        configStore.update { cfg ->
            val hiddenList = if (hidden) (cfg.hidden + packageName).distinct() else cfg.hidden - packageName
            val favorites = if (hidden) cfg.favorites - packageName else cfg.favorites
            cfg.copy(hidden = hiddenList, favorites = favorites)
        }
    }

    override fun onCleared() {
        getApplication<android.app.Application>().contentResolver.unregisterContentObserver(watchObserver)
        getApplication<android.app.Application>().contentResolver.unregisterContentObserver(channelsObserver)
        runCatching { getApplication<android.app.Application>().unregisterReceiver(packageReceiver) }
    }

    private suspend fun reloadApps() {
        val showNonTv = configStore.config.value.showNonTvApps
        val loaded = withContext(Dispatchers.IO) { appsRepo.load(showNonTv) }
        _apps.value = loaded
        seedFavoritesIfNeeded(loaded)
        _appsReady.value = true
    }

    private fun seedFavoritesIfNeeded(loaded: List<AppEntry>) {
        if (configStore.exists) return
        val installed = loaded.map { it.packageName }.toSet()
        val picks = KNOWN_MEDIA_APPS.filter { it in installed }
        if (picks.isEmpty()) return
        Log.i(TAG, "Seeding favourites: ${picks.joinToString()}")
        configStore.update { it.copy(favorites = picks) }
    }

    private companion object {
        const val TAG = "Lumen"

        /** Home-row order the first time there is no config file. */
        val KNOWN_MEDIA_APPS = listOf(
            "org.jellyfin.androidtv",
            "com.plexapp.android",
            "org.xbmc.kodi",
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.google.android.youtube",
            "org.smarttube.stable",
            "org.smarttube.next",
            "com.disney.disneyplus",
            "com.amazon.amazonvideo.livingroom",
            "com.amazon.amazonvideo.livingroom.nvidia",
            "org.videolan.vlc",
        )
    }
}
