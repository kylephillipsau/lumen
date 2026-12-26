package io.github.kylephillipsau.lumen.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Reads the channels apps publish for launchers, from TvProvider. Jellyfin puts its latest
 * films, new episodes and libraries there. SmartTube puts its Subscriptions there, filled from
 * channels subscribed on the device, so it needs no account.
 *
 * As with Watch Next, READ_TV_LISTINGS is required and the selection must stay null.
 */
class ExploreRepository(private val context: Context) {

    fun load(): List<HomeRow> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            READ_TV_LISTINGS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        // Whether a channel is "browsable" is the stock launcher's setting, so it isn't checked.
        val channels = query(TvContract.Channels.CONTENT_URI) { cols ->
            val app = cols.string("package_name") ?: return@query null
            val id = cols.long("_id")
            when {
                app in SMARTTUBE_PACKAGES ->
                    if (cols.string("internal_provider_id") == SUBSCRIPTIONS_ID) {
                        id to HomeRow("videos:$app", app, RowKind.Videos)
                    } else {
                        null
                    }
                app == context.packageName -> null
                // The table also holds broadcast channels, which can run to thousands.
                cols.string("type") != TvContract.Channels.TYPE_PREVIEW -> null
                else -> id to HomeRow("channel:$id", app, RowKind.Channel, name = cols.string("display_name"))
            }
        }
        val rows = channels.map { (id, row) -> row.copy(items = programs(id)) }.filter { it.items.isNotEmpty() }
        Log.i(TAG, "Explore: " + rows.joinToString { "${it.packageName} ${it.name.orEmpty()} ${it.items.size}" })
        return rows
    }

    private fun programs(channel: Long): List<WatchNextItem> =
        query(TvContract.buildPreviewProgramsUriForChannel(channel)) { cols ->
            val intent = cols.string("intent_uri") ?: return@query null
            if (cols.int("browsable") == 0) return@query null
            val art = cols.string("poster_art_uri")
            val thumbnail = cols.string("thumbnail_uri")
            cols.long("weight") to WatchNextItem(
                id = stableId(intent),
                packageName = cols.string("package_name").orEmpty(),
                title = cols.string("title").orEmpty(),
                episodeTitle = cols.string("episode_title"),
                seasonNumber = cols.string("season_display_number"),
                episodeNumber = cols.string("episode_display_number"),
                description = cols.string("short_description"),
                posterUri = art ?: thumbnail,
                thumbnailUri = art ?: thumbnail,
                intentUri = intent,
                positionMillis = 0L,
                durationMillis = cols.long("duration_millis"),
                lastEngagementMillis = 0L,
                isPortrait = cols.int("poster_art_aspect_ratio") in PORTRAIT_RATIOS,
                isLibrary = cols.int("type") == TvContract.PreviewPrograms.TYPE_CHANNEL,
            )
        }
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.id }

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

    private companion object {
        const val TAG = "Lumen"

        /** SmartTube's own id for the channel. Its name is translated, so it can't be matched. */
        const val SUBSCRIPTIONS_ID = "1"

        val SMARTTUBE_PACKAGES = setOf(
            "org.smarttube.stable",
            "org.smarttube.beta",
            "app.smarttube",
            "app.smarttube.fdroid",
        )

        /** ASPECT_RATIO_2_3 and ASPECT_RATIO_MOVIE_POSTER. */
        val PORTRAIT_RATIOS = setOf(4, 5)
    }
}
