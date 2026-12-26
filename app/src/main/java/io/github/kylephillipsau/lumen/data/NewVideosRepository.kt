package io.github.kylephillipsau.lumen.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Reads the Subscriptions list SmartTube publishes for launchers, as a preview channel in
 * TvProvider. SmartTube fills it from channels subscribed on the device, so it needs no account.
 *
 * As with Watch Next, READ_TV_LISTINGS is required and the selection must stay null.
 */
class NewVideosRepository(private val context: Context) {

    fun load(): List<WatchNextItem> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            READ_TV_LISTINGS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val channels = query(TvContract.Channels.CONTENT_URI) { cols ->
            val match = cols.string("package_name") in SMARTTUBE_PACKAGES &&
                cols.string("internal_provider_id") == SUBSCRIPTIONS_ID
            if (match) cols.long("_id") else null
        }
        val videos = channels.flatMap { channel ->
            query(TvContract.buildPreviewProgramsUriForChannel(channel)) { cols ->
                val intent = cols.string("intent_uri") ?: return@query null
                val art = cols.string("poster_art_uri") ?: cols.string("thumbnail_uri")
                cols.long("weight") to WatchNextItem(
                    // SmartTube deletes and re-adds its rows on every sync. The link stays the
                    // same, so the focused card survives.
                    id = stableId(intent),
                    packageName = cols.string("package_name").orEmpty(),
                    title = cols.string("title").orEmpty(),
                    episodeTitle = null,
                    seasonNumber = null,
                    episodeNumber = null,
                    description = cols.string("short_description"),
                    posterUri = art,
                    thumbnailUri = art,
                    intentUri = intent,
                    positionMillis = 0L,
                    durationMillis = cols.long("duration_millis"),
                    lastEngagementMillis = 0L,
                )
            }
        }
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.id }
            .take(MAX_VIDEOS)
        Log.i(TAG, "New videos: ${channels.size} channels, ${videos.size} rows")
        return videos
    }

    private fun <T : Any> query(uri: Uri, read: (Cols) -> T?): List<T> {
        val cursor: Cursor = try {
            context.contentResolver.query(uri, null, null, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Query failed: $uri", e)
            null
        } ?: return emptyList()
        return cursor.use { rows ->
            val cols = Cols(rows)
            buildList { while (rows.moveToNext()) read(cols)?.let(::add) }
        }
    }

    private fun stableId(text: String): Long = text.fold(1125899906842597L) { hash, c -> 31 * hash + c.code }

    private companion object {
        const val TAG = "Lumen"
        const val MAX_VIDEOS = 20

        /** SmartTube's own id for the channel. Its name is translated, so it can't be matched. */
        const val SUBSCRIPTIONS_ID = "1"

        val SMARTTUBE_PACKAGES = setOf(
            "org.smarttube.stable",
            "org.smarttube.beta",
            "app.smarttube",
            "app.smarttube.fdroid",
        )
    }
}
