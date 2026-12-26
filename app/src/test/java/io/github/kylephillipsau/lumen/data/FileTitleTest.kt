package io.github.kylephillipsau.lumen.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FileTitleTest {

    @Test
    fun films() {
        assertEquals(FileTitle("The Natural", "1984"), parseFileTitle("The.Natural.1984.1080p.BluRay.H264.AAC-RARBG"))
        assertEquals(FileTitle("The Goonies", "1985"), parseFileTitle("The Goonies (1985) 1080p"))
        assertEquals(FileTitle("Sorcerer's Stone", "2001"), parseFileTitle("Sorcerer's Stone 2001 Extended 1080p BluRay"))
        assertEquals(FileTitle("Blade Runner 2049", "2017"), parseFileTitle("Blade Runner 2049 2017 1080p"))
        assertEquals(FileTitle("Blade Runner 2049"), parseFileTitle("Blade Runner 2049 1080p"))
        assertEquals(FileTitle("2012", "2009"), parseFileTitle("2012 (2009) 1080p"))
    }

    @Test
    fun episodes() {
        assertEquals(
            FileTitle("House", season = 1, episode = 11, episodeTitle = "Detox"),
            parseFileTitle("House (2004) - S01E11 - Detox (1080p BluRay SVT-AV1 OPUS 5.1 Panda)"),
        )
        assertEquals(
            FileTitle("Family Ties", season = 1, episode = 1, episodeTitle = "Pilot"),
            parseFileTitle("Family Ties S01E01 (Pilot)"),
        )
        assertEquals(
            FileTitle("Tosh.0", season = 1, episode = 14, episodeTitle = "N64 Kid"),
            parseFileTitle("Tosh.0 - [01x14] - N64 Kid"),
        )
        assertEquals(
            FileTitle("Stick", season = 1, episode = 5, episodeTitle = "The Birdie Machine"),
            parseFileTitle("(5) Stick.S01E05 The Birdie Machine 2160p 10bit"),
        )
        assertEquals(FileTitle("Top Gear", season = 2, episode = 2), parseFileTitle("Top Gear - S02E02 [2003.05.18]"))
    }

    @Test
    fun showNameFromFolder() {
        assertEquals(
            FileTitle("Top Gear", season = 13, episode = 1, episodeTitle = "Race to the North Part 4"),
            parseFileTitle("S13E01 - Race to the North Part 4", listOf("TV", "Top Gear (1977)", "Season 13")),
        )
        assertEquals(
            FileTitle("Old Top Gear", season = 45, episodeTitle = "Nissan QX"),
            parseFileTitle("S45EXX - Nissan QX [2001.00.00]", listOf("TV Show", "Old Top Gear (1977 - 2002)", "Segments")),
        )
        assertEquals(FileTitle("S01E01 - Beefeaters"), parseFileTitle("S01E01 - Beefeaters"))
        assertEquals(FileTitle("S01E01 - Beefeaters"), parseFileTitle("S01E01 - Beefeaters", listOf("TV Show")))
    }

    @Test
    fun leavesOtherNamesAlone() {
        for (name in listOf("1946 - Make Mine Music", "1999 Coca Cola 600", "03 - Fast and Furry-ous", "1080p")) {
            assertEquals(FileTitle(name), parseFileTitle(name))
        }
    }
}
