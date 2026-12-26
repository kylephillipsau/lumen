package io.github.kylephillipsau.lumen

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val version: String, val url: String, val failed: Boolean = false) : UpdateState
    data class Downloading(val version: String) : UpdateState
}

/**
 * Offers the latest GitHub release when it is newer than this build. Android only accepts an
 * update signed with the same key as the installed app, so a tampered download can't install.
 */
class Updater(private val context: Context, private val scope: CoroutineScope) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }
    private var nextCheck = 0L
    private var pending: UpdateState.Available? = null

    /** Debug builds have a different key, so a release could never install over one. */
    private val enabled = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0

    fun checkIfDue() {
        val now = SystemClock.elapsedRealtime()
        if (!enabled || now < nextCheck || _state.value is UpdateState.Downloading) return
        nextCheck = now + RETRY_MS
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { latest() }
                nextCheck = SystemClock.elapsedRealtime() + CHECK_MS
                if (_state.value !is UpdateState.Downloading) _state.value = found ?: UpdateState.None
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
            }
        }
    }

    fun install() {
        val update = _state.value as? UpdateState.Available ?: return
        pending = update
        _state.value = UpdateState.Downloading(update.version)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { download(update.url) }
            } catch (e: Exception) {
                Log.w(TAG, "Update download failed", e)
                finished(failed = true)
            }
        }
    }

    /** The install was cancelled or failed. On success this process is replaced instead. */
    internal fun finished(failed: Boolean) {
        _state.value = pending?.copy(failed = failed) ?: UpdateState.None
    }

    private fun latest(): UpdateState.Available? {
        val connection = open(BuildConfig.UPDATE_URL)
        val body = try {
            // GitHub answers 404 until the first release exists.
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            connection.requireOk().inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val release = json.decodeFromString<Release>(body)
        val version = release.tag.removePrefix("v")
        val apk = release.assets.firstOrNull { it.name == APK_NAME } ?: return null
        Log.i(TAG, "Latest release $version, running ${BuildConfig.VERSION_NAME}")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
        return UpdateState.Available(version, apk.url)
    }

    private fun download(url: String) {
        val installer = context.packageManager.packageInstaller
        // A cancelled confirmation leaves its session, and the copy of the APK, behind.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                val connection = open(url).requireOk()
                try {
                    val expected = connection.contentLengthLong
                    val copied = session.openWrite(APK_NAME, 0, expected).use { out ->
                        connection.inputStream.use { it.copyTo(out) }.also { session.fsync(out) }
                    }
                    if (expected >= 0 && copied != expected) throw IOException("Got $copied of $expected bytes")
                } finally {
                    connection.disconnect()
                }
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, UpdateReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("User-Agent", "Lumen")
    }

    private fun HttpURLConnection.requireOk() = apply {
        if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode from $url")
    }

    @Serializable
    private data class Release(
        @kotlinx.serialization.SerialName("tag_name") val tag: String,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class Asset(
        val name: String,
        @kotlinx.serialization.SerialName("browser_download_url") val url: String,
    )

    private companion object {
        const val TAG = "Lumen"
        const val APK_NAME = "lumen.apk"
        const val TIMEOUT_MS = 20_000
        const val CHECK_MS = 6 * 60 * 60 * 1000L
        const val RETRY_MS = 10 * 60 * 1000L

        fun isNewer(candidate: String, current: String): Boolean {
            val a = candidate.split('.').map { it.toIntOrNull() ?: return false }
            val b = current.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(a.size, b.size)) {
                val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (diff != 0) return diff > 0
            }
            return false
        }
    }
}

/** Hears from the system installer: first to show its confirmation, then with the outcome. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updater = (context.applicationContext as LumenApp).updater
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                val shown = confirm != null && runCatching {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                updater.finished(failed = !shown)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                Log.w("Lumen", "Update status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                updater.finished(failed = status != PackageInstaller.STATUS_FAILURE_ABORTED)
            }
        }
    }
}
