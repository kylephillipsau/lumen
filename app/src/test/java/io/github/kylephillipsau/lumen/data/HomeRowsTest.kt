package io.github.kylephillipsau.lumen.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRowsTest {

    private val jellyfin = "org.jellyfin.androidtv"
    private val config = LumenConfig()

    private fun item(app: String, title: String, engaged: Long = 0, position: Long = 0, library: Boolean = false) =
        WatchNextItem(
            id = stableId("$app $title"),
            packageName = app,
            title = title,
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            description = null,
            posterUri = null,
            thumbnailUri = null,
            intentUri = null,
            positionMillis = position,
            durationMillis = 0,
            lastEngagementMillis = engaged,
            isLibrary = library,
        )

    private fun channel(name: String, vararg titles: String, library: Boolean = false) =
        HomeRow(name, jellyfin, RowKind.Channel, name, titles.map { item(jellyfin, it, library = library) })

    private val watching = listOf(
        // Jellyfin's next episode, stamped when it refreshed the list.
        item(jellyfin, "Next", engaged = 900),
        item(VLC_PACKAGE, "Film 1999", engaged = 500, position = 10),
        item(jellyfin, "Started", engaged = 300, position = 10),
    )

    @Test
    fun eachAppHasItsOwnRow() {
        val rows = resumeRows(watching, config, emptyMap())
        assertEquals(setOf(VLC_PACKAGE, jellyfin), rows.map { it.packageName }.toSet())
        assertEquals(listOf("Next", "Started"), rows.first { it.packageName == jellyfin }.items.map { it.title })
    }

    @Test
    fun theAppOpenedLastIsFirst() {
        fun first(opened: Map<String, Long>) = resumeRows(watching, config, opened).first().packageName
        assertEquals(jellyfin, first(mapOf(VLC_PACKAGE to 1L, jellyfin to 2L)))
        assertEquals(VLC_PACKAGE, first(mapOf(VLC_PACKAGE to 2L, jellyfin to 1L)))
        assertEquals(jellyfin, first(mapOf(jellyfin to 1L)))
        // Nothing opened yet: what was really watched, not Jellyfin's refresh time.
        assertEquals(VLC_PACKAGE, first(emptyMap()))
    }

    @Test
    fun rowsCanBeTurnedOff() {
        val noVlc = config.copy(vlc = VlcConfig(enabled = false))
        assertEquals(listOf(jellyfin), resumeRows(watching, noVlc, emptyMap()).map { it.packageName })
        val noOthers = config.copy(continueWatching = ContinueWatchingConfig(enabled = false))
        assertEquals(listOf(VLC_PACKAGE), resumeRows(watching, noOthers, emptyMap()).map { it.packageName })
    }

    @Test
    fun exploreShowsATitleOnceAndLibrariesLast() {
        val rows = exploreRows(
            listOf(
                channel("Libraries", "Shows", library = true),
                channel("Next up", "Next"),
                channel("Latest", "A", "B"),
                channel("Films", "B", "C"),
            ),
            resumeRows(watching, config, emptyMap()),
            config,
            emptyMap(),
        )
        assertEquals(listOf("Latest", "Films", "Libraries"), rows.map { it.name })
        assertEquals(listOf("C"), rows[1].items.map { it.title })
    }

    @Test
    fun aTitlePastTheLimitIsLeftForALaterRow() {
        val many = (1..25).map { "T$it" }.toTypedArray()
        val rows = exploreRows(listOf(channel("Latest", *many), channel("Films", *many)), emptyList(), config, emptyMap())
        assertEquals(20, rows[0].items.size)
        assertEquals((21..25).map { "T$it" }, rows[1].items.map { it.title })
    }

    @Test
    fun hiddenAppsSuggestNothing() {
        val hidden = config.copy(hidden = listOf(jellyfin))
        assertEquals(emptyList<HomeRow>(), exploreRows(listOf(channel("Latest", "A")), emptyList(), hidden, emptyMap()))
    }

    @Test
    fun suggestionsFollowTheAppsInUse() {
        val rows = listOf("a", "b", "c").map { HomeRow(it, it, RowKind.Channel, it, listOf(item(it, "Title"))) }
        val cfg = config.copy(favorites = listOf("c"))
        fun order(opened: Map<String, Long>) = exploreRows(rows, emptyList(), cfg, opened).map { it.key }
        assertEquals(listOf("c", "a", "b"), order(emptyMap()))
        assertEquals(listOf("b", "c", "a"), order(mapOf("b" to 1L)))
    }
}
