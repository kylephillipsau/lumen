package io.github.kylephillipsau.lumen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchArtTest {

    @Test
    fun asksTheServerForTheSizeOnScreen() {
        assertEquals(
            "http://jellyfin.local:8096/Items/abc/Images/Primary?tag=t1&maxWidth=312&quality=90",
            sizedArtAddress("http://jellyfin.local:8096/Items/abc/Images/Primary?tag=t1", 312),
        )
        assertEquals(
            "https://example.org/jellyfin/Items/abc/Images/Thumb/0?maxWidth=416&quality=90",
            sizedArtAddress("https://example.org/jellyfin/Items/abc/Images/Thumb/0?maxWidth=9000", 416),
        )
    }

    @Test
    fun leavesOtherPicturesToTheApp() {
        assertNull(sizedArtAddress("android.resource://org.jellyfin.androidtv/drawable/tile_land_tv", 312))
        assertNull(sizedArtAddress("http://jellyfin.local:8096/logo.png", 312))
        assertNull(sizedArtAddress("http://jellyfin.local:8096/Items/abc/Images/Primary", 0))
    }
}
