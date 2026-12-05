package com.nimaa.hidara

import com.nimaa.hidara.data.spotify.SpotifyImport
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class SpotifyLinkTest {
    @Test
    fun readsPlaylistAndAlbumLinks() {
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123"))
        assertEquals("album" to "4aawyAB9vmqN3uQ7FjRGTy", SpotifyImport.parse("  https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy  "))
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.parse("https://open.spotify.com/intl-de/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.parse("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"))
    }

    @Test
    fun ignoresWhatIsNotAList() {
        assertNull(SpotifyImport.parse("https://music.youtube.com/playlist?list=PLabc"))
        assertNull(SpotifyImport.parse("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT"))
        assertNull(SpotifyImport.parse("hello"))
    }

    @Test
    fun cleansTitlesTheWayYouTubeMusicWritesThem() {
        assertEquals("Flower In A Hurricane", SpotifyImport.clean("Flower In A Hurricane (feat. Tame Impala, SZA)"))
        assertEquals("Blinding Lights", SpotifyImport.clean("Blinding Lights - Remastered 2020"))
        assertEquals("cafe del mar", SpotifyImport.norm("Café del  Mar"))
    }
}
