package io.github.kylephillipsau.lumen.data

import android.net.Uri

const val VLC_PACKAGE = "org.videolan.vlc"

/**
 * VLC adds an entry for every file it plays and names it after the file. This keeps the ones
 * that can be resumed, reads the names properly, and shows each series once, at the episode
 * watched last. [items] are newest first, and stay that way.
 */
fun vlcRow(items: List<WatchNextItem>): List<WatchNextItem> = items
    // VLC writes -1 for a file with no saved position, which leaves nothing to continue.
    .filter { it.packageName == VLC_PACKAGE && it.positionMillis > 0L }
    .map { item ->
        val name = parseFileTitle(item.title, item.folders())
        item.copy(
            title = name.title,
            seasonNumber = name.season?.toString(),
            episodeNumber = name.episode?.toString(),
            // Shown between the title and the time left. A film has its year there.
            episodeTitle = if (name.isEpisode) name.episodeTitle else name.year,
        )
    }
    .distinctBy { if (it.seasonNumber != null) it.title.lowercase() else it.id }

/** Folders the file is in, without the storage volume: `/storage/<volume>/...`. */
private fun WatchNextItem.folders(): List<String> {
    val path = runCatching { Uri.parse(contentId.orEmpty()).pathSegments }.getOrNull().orEmpty()
    return path.dropLast(1).drop(2)
}
