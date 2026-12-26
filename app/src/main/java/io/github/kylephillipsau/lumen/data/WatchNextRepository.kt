package io.github.kylephillipsau.lumen.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.util.Log
import androidx.core.content.ContextCompat

/** Not declared on android.Manifest in this SDK, but TvProvider still checks it. */
const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"

data class WatchNextItem(
    val id: Long,
    val packageName: String,
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: String?,
    val episodeNumber: String?,
    val description: String?,
    val posterUri: String?,
    val thumbnailUri: String?,
    val intentUri: String?,
    val positionMillis: Long,
    val durationMillis: Long,
    val lastEngagementMillis: Long,
    /** The publisher's own id. VLC puts the file's address here. */
    val contentId: String? = null,
    /** The poster is taller than it is wide. */
    val isPortrait: Boolean = false,
    /** A library to open, rather than something to watch. */
    val isLibrary: Boolean = false,
)

fun WatchNextItem.headline(): String =
    title.ifBlank { episodeTitle.orEmpty() }.ifBlank { packageName }

/** 16:9 card art. Thumbnails are usually landscape; posters are the fallback. */
fun WatchNextItem.cardImage(): String? = thumbnailUri ?: posterUri

/** Large art behind the title. Prefer the poster, then the thumbnail. */
fun WatchNextItem.heroImage(): String? = posterUri ?: thumbnailUri

fun WatchNextItem.progress(): Float? {
    if (durationMillis <= 0L || positionMillis <= 0L) return null
    return (positionMillis.toFloat() / durationMillis.toFloat()).coerceIn(0f, 1f)
}

/**
 * Reads the system Watch Next row. Jellyfin writes it; TvProvider returns those rows to a
 * caller that holds READ_TV_LISTINGS when they are marked searchable.
 *
 * The selection arguments stay null. TvProvider throws SecurityException if a non-privileged
 * caller passes a selection.
 */
class WatchNextRepository(private val context: Context) {

    fun load(): List<WatchNextItem> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            READ_TV_LISTINGS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.i(TAG, "Watch Next skipped: READ_TV_LISTINGS not granted")
            return emptyList()
        }

        val cursor = try {
            context.contentResolver.query(
                TvContract.WatchNextPrograms.CONTENT_URI,
                null,
                null,
                null,
                null,
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Watch Next query denied", e)
            return emptyList()
        } catch (e: Exception) {
            Log.e(TAG, "Watch Next query failed", e)
            return emptyList()
        } ?: return emptyList()

        cursor.use { rows ->
            if (!rows.moveToFirst()) {
                Log.i(TAG, "Watch Next returned no rows")
                return emptyList()
            }
            Log.i(TAG, "Watch Next columns: ${rows.columnNames.joinToString()}")
            val cols = Cols(rows)
            val out = ArrayList<WatchNextItem>()
            var hidden = 0
            do {
                // 1 is browsable. A missing column is kept so a provider quirk doesn't blank the row.
                if (cols.int("browsable") == 0) {
                    hidden++
                    continue
                }
                val app = cols.string("package_name").orEmpty()
                val opens = cols.string("intent_uri").orEmpty() + cols.string("content_id").orEmpty()
                out += WatchNextItem(
                    id = if (opens.isEmpty()) cols.long("_id") else stableId("$app $opens"),
                    packageName = app,
                    title = cols.string("title").orEmpty(),
                    episodeTitle = cols.string("episode_title"),
                    seasonNumber = cols.string("season_display_number"),
                    episodeNumber = cols.string("episode_display_number"),
                    description = cols.string("short_description"),
                    posterUri = cols.string("poster_art_uri"),
                    thumbnailUri = cols.string("thumbnail_uri"),
                    intentUri = cols.string("intent_uri"),
                    positionMillis = cols.long("last_playback_position_millis"),
                    durationMillis = cols.long("duration_millis"),
                    lastEngagementMillis = cols.long("last_engagement_time_utc_millis"),
                    contentId = cols.string("content_id"),
                )
            } while (rows.moveToNext())

            val sorted = out.sortedByDescending { it.lastEngagementMillis }
            Log.i(
                TAG,
                "Watch Next ${sorted.size} rows, hid $hidden non-browsable: " +
                    sorted.take(LOG_ROWS).joinToString(" | ") {
                        "${it.packageName} \"${it.headline()}\" ${it.positionMillis}/${it.durationMillis}"
                    },
            )
            return sorted
        }
    }

    private companion object {
        const val TAG = "Lumen"
        const val LOG_ROWS = 20
    }
}

/** Reads columns by name. A missing column reads as null or 0. */
internal class Cols(private val cursor: Cursor) {
    private val index = HashMap<String, Int>()

    fun string(name: String): String? {
        val i = index(name)
        if (i < 0 || cursor.isNull(i)) return null
        return cursor.getString(i)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun long(name: String): Long {
        val i = index(name)
        if (i < 0 || cursor.isNull(i)) return 0L
        return cursor.getLong(i)
    }

    /** Null when the column isn't in the cursor. */
    fun int(name: String): Int? {
        val i = index(name)
        if (i < 0 || cursor.isNull(i)) return null
        return cursor.getInt(i)
    }

    private fun index(name: String) = index.getOrPut(name) { cursor.getColumnIndex(name) }
}
