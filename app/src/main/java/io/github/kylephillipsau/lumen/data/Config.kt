package io.github.kylephillipsau.lumen.data

import android.content.Context
import android.os.FileObserver
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.jvm.Volatile

@Serializable
data class WallpaperConfig(
    /** A file name in Lumen's files folder, or an http(s) URL. Null uses the built-in dark gradient. */
    val image: String? = null,
    /** How much to darken the image: 0 leaves it as-is, 1 is black. */
    val dim: Float = 0.45f,
)

@Serializable
data class ContinueWatchingConfig(
    val enabled: Boolean = true,
    /** Only show programs from these packages. Empty shows every app's. */
    val apps: List<String> = emptyList(),
)

@Serializable
data class VlcConfig(
    val enabled: Boolean = true,
)

@Serializable
data class NewVideosConfig(
    val enabled: Boolean = true,
)

@Serializable
data class ExploreConfig(
    val enabled: Boolean = true,
)

@Serializable
data class LumenConfig(
    /** Packages pinned to the home screen, in order. */
    val favorites: List<String> = emptyList(),
    /** Packages left out of All apps. */
    val hidden: List<String> = emptyList(),
    val continueWatching: ContinueWatchingConfig = ContinueWatchingConfig(),
    /** VLC's part-watched files, in a row of their own. */
    val vlc: VlcConfig = VlcConfig(),
    /** SmartTube's new uploads, under Explore. */
    val newVideos: NewVideosConfig = NewVideosConfig(),
    /** What apps suggest watching, under Explore. */
    val explore: ExploreConfig = ExploreConfig(),
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    /** http(s) page on the home row, such as a Grafana public dashboard. Null hides the tile. */
    val dashboard: String? = null,
    val clock: Boolean = true,
    /** Also list phone apps that have no TV launcher entry. */
    val showNonTvApps: Boolean = false,
)

/**
 * Keeps [LumenConfig] in `config.json` inside the app's external files folder, so it can be
 * edited from a computer with `adb push`. Edits made there are picked up live.
 */
class ConfigStore(context: Context, private val scope: CoroutineScope) {

    /** /sdcard/Android/data/<package>/files — readable and writable over adb. */
    val dir: File = context.getExternalFilesDir(null) ?: context.filesDir
    private val file = File(dir, FILE_NAME)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val exists: Boolean get() = file.exists()

    /** Last config that parsed. Declared before [_config] because [read] runs during init. */
    @Volatile
    private var lastGood = LumenConfig()

    private val _config = MutableStateFlow(read())
    val config: StateFlow<LumenConfig> = _config.asStateFlow()

    /** Bumped whenever another file in [dir] changes, so a replaced wallpaper reloads. */
    private val _filesVersion = MutableStateFlow(0)
    val filesVersion: StateFlow<Int> = _filesVersion.asStateFlow()

    @Suppress("DEPRECATION") // The File constructor needs API 29; minSdk is 26.
    private val observer = object : FileObserver(dir.path, CLOSE_WRITE or MOVED_TO or DELETE) {
        override fun onEvent(event: Int, path: String?) {
            if (path == null || path.endsWith(".tmp")) return
            if (path == FILE_NAME || path.endsWith("/$FILE_NAME")) reload()
            else _filesVersion.update { it + 1 }
        }
    }

    init {
        observer.startWatching()
    }

    fun reload() {
        _config.value = read()
    }

    /** Wallpaper and other files in [dir] changed. Coil keys off this. */
    fun bumpFiles() {
        _filesVersion.update { it + 1 }
    }

    fun update(transform: (LumenConfig) -> LumenConfig) {
        val updated = transform(_config.value)
        lastGood = updated
        _config.value = updated
        scope.launch(Dispatchers.IO) { write(updated) }
    }

    fun close() = observer.stopWatching()

    private fun read(): LumenConfig {
        if (!file.exists()) return LumenConfig()
        return runCatching { json.decodeFromString<LumenConfig>(file.readText()) }
            .onFailure { Log.w(TAG, "Ignoring unreadable $file", it) }
            .getOrNull()
            ?.also { lastGood = it }
            ?: lastGood
    }

    private fun write(config: LumenConfig) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(config) + "\n")
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }.onFailure { Log.e(TAG, "Couldn't save $file", it) }
    }

    private companion object {
        const val TAG = "Lumen"
        const val FILE_NAME = "config.json"
    }
}
