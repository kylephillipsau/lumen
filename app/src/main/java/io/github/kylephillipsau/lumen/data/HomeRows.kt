package io.github.kylephillipsau.lumen.data

enum class RowKind {
    /** Stands in for Continue watching until Lumen may read it. */
    Permission,

    /** What one app has part-watched or up next. */
    Resume,

    /** SmartTube's new uploads. */
    Videos,

    /** A channel an app publishes for launchers, such as Jellyfin's latest films. */
    Channel,
}

/** One row of cards. Each belongs to a single app. */
data class HomeRow(
    val key: String,
    val packageName: String,
    val kind: RowKind,
    /** The channel's own name, already translated by its app. */
    val name: String? = null,
    val items: List<WatchNextItem> = emptyList(),
)

/** Some apps never clear old entries, and each one loads artwork. */
private const val MAX_RESUME = 30
private const val MAX_EXPLORE = 20
private const val MAX_EXPLORE_ROWS = 10

/**
 * A row for each app with something to carry on with, the app opened last first.
 *
 * [opened] is when Lumen last opened each app. The entries' own times only settle what that
 * can't: Jellyfin stamps its next episodes with the time it refreshed the list, once an hour,
 * so it would look newer than an app used a minute ago.
 */
fun resumeRows(
    items: List<WatchNextItem>,
    config: LumenConfig,
    opened: Map<String, Long>,
): List<HomeRow> = items
    .groupBy { it.packageName }
    .mapNotNull { (app, own) ->
        val wanted = config.continueWatching
        val shown = when {
            app == VLC_PACKAGE -> if (config.vlc.enabled) vlcRow(own) else emptyList()
            !wanted.enabled -> emptyList()
            wanted.apps.isNotEmpty() && app !in wanted.apps -> emptyList()
            else -> own
        }
        if (shown.isEmpty()) return@mapNotNull null
        HomeRow("resume:$app", app, RowKind.Resume, items = shown.distinctBy { it.id }.take(MAX_RESUME))
    }
    .sortedWith(
        compareByDescending<HomeRow> { opened[it.packageName] ?: 0L }
            .thenByDescending { row ->
                row.items.filter { it.positionMillis > 0L }.maxOfOrNull { it.lastEngagementMillis } ?: 0L
            },
    )

/**
 * The rows to browse: new videos, then what each app suggests, then rows that only hold
 * libraries. Apps go by when Lumen last opened them, then by their place on the home row. A title shows once, so Jellyfin's Next up doesn't repeat Continue watching.
 */
fun exploreRows(
    channels: List<HomeRow>,
    resume: List<HomeRow>,
    config: LumenConfig,
    opened: Map<String, Long>,
): List<HomeRow> {
    val seen = resume.flatMap { it.items }.mapTo(HashSet()) { it.sameTitle() }
    return channels
        .filter { if (it.kind == RowKind.Videos) config.newVideos.enabled else config.explore.enabled }
        .filter { it.packageName !in config.hidden }
        .sortedWith(
            compareBy<HomeRow> { row ->
                when {
                    row.kind == RowKind.Videos -> 0
                    row.items.all { it.isLibrary } -> 2
                    else -> 1
                }
            }
                .thenByDescending { opened[it.packageName] ?: 0L }
                .thenBy { config.favorites.indexOf(it.packageName).takeIf { at -> at >= 0 } ?: Int.MAX_VALUE },
        )
        .map { row ->
            // Lazy, so a title past the limit is still free for a later row.
            row.copy(items = row.items.asSequence().filter { seen.add(it.sameTitle()) }.take(MAX_EXPLORE).toList())
        }
        .filter { it.items.isNotEmpty() }
        .take(MAX_EXPLORE_ROWS)
}

private fun WatchNextItem.sameTitle() =
    listOf(packageName, title.lowercase(), seasonNumber.orEmpty(), episodeNumber.orEmpty())

/** Apps delete and re-add their entries when they refresh. What a card opens stays the same. */
internal fun stableId(text: String): Long = text.fold(1125899906842597L) { hash, c -> 31 * hash + c.code }
