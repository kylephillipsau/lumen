package io.github.kylephillipsau.lumen.data

/** What a video's file name says about it, without the release tags. */
data class FileTitle(
    val title: String,
    val year: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
) {
    val isEpisode: Boolean get() = season != null
}

private val EPISODE = Regex(
    """[\[(]?\b(?:S(\d{1,2})\s?E(\d{1,3}|XX)[a-z]?|(\d{1,2})x(\d{1,3}))\b[])]?""",
    RegexOption.IGNORE_CASE,
)

/** The first of these and everything after it is about the file, not the video. */
private val RELEASE_TAGS = Regex(
    """[\s\[(,-]*\b(?:\d{3,4}p|4k|blu-?ray|b[dr]rip|web-?(?:dl|rip)\w*|[hp]dtv|dvd(?:rip)?|[xh]\.?26[45]|hevc|xvid|10bit)\b.*$""",
    RegexOption.IGNORE_CASE,
)
private val DATE_TAG = Regex("""\s*\[\d{4}\.\d{2}\.\d{2}[^]]*]""")
private val LAST_TAG = Regex("""\s*\[[^]]*]\s*$""")
private val YEAR_AT_END = Regex(
    """^(.*?[^\s(\[])[\s(\[]+(19\d{2}|20[0-2]\d)(?:\s*-\s*\d{4})?[)\]]?(?:\s+(?:extended|remastered|unrated))?$""",
    RegexOption.IGNORE_CASE,
)
private val LIST_NUMBER = Regex("""^\(\d{1,3}\)\s*""")
/** Folders that sort files and don't name a show. */
private val PLAIN_FOLDER = Regex(
    """^(?:(?:season|series|s|dis[ck])\s*\d+.*|specials|extras|episodes|segments|(?:hq )?clips.*|videos?|tv|(?:tv )?shows?|movies?|films?)$""",
    RegexOption.IGNORE_CASE,
)
private val EDGES = charArrayOf(' ', '-', '–', '_', '.', ',')

/**
 * Reads names such as `House (2004) - S01E11 - Detox (1080p BluRay)`. [folders] are the ones the
 * file is in, outermost first. They name the show when the file only says `S01E11 - Detox`.
 * A name that doesn't fit any pattern comes back as it was.
 */
fun parseFileTitle(name: String, folders: List<String> = emptyList()): FileTitle {
    val raw = name.trim()
    // Dots and underscores stand in for spaces only when there are no real ones.
    val text = if (' ' in raw) raw else raw.replace('.', ' ').replace('_', ' ')
    val match = EPISODE.find(text)
    if (match == null) {
        val (title, year) = splitYear(stripTags(text))
        return FileTitle(title.ifEmpty { raw }, year)
    }
    val (s1, e1, s2, e2) = match.destructured
    val before = stripTags(text.substring(0, match.range.first)).replace(LIST_NUMBER, "")
    val show = splitYear(before).first.ifEmpty { showFromFolders(folders) } ?: return FileTitle(stripTags(text).ifEmpty { raw })
    val episodeTitle = stripTags(text.substring(match.range.last + 1)).removeOuterParentheses()
    return FileTitle(
        title = show,
        season = s1.ifEmpty { s2 }.toInt(),
        episode = e1.ifEmpty { e2 }.toIntOrNull(),
        episodeTitle = episodeTitle.ifEmpty { null },
    )
}

private fun showFromFolders(folders: List<String>): String? = folders
    .lastOrNull { !PLAIN_FOLDER.matches(it.trim()) }
    ?.let { folder ->
        val text = folder.substring(0, EPISODE.find(folder)?.range?.first ?: folder.length)
        splitYear(stripTags(text)).first.ifEmpty { null }
    }

private fun stripTags(text: String): String {
    var out = text.replace(DATE_TAG, "").replace(RELEASE_TAGS, "")
    while (true) {
        val next = out.replace(LAST_TAG, "")
        if (next == out) break
        out = next
    }
    return out.trim(*EDGES)
}

private fun splitYear(text: String): Pair<String, String?> {
    val match = YEAR_AT_END.find(text) ?: return text to null
    return match.groupValues[1].trim(*EDGES) to match.groupValues[2]
}

private fun String.removeOuterParentheses() =
    if (startsWith('(') && indexOf(')') == lastIndex) substring(1, lastIndex) else this
