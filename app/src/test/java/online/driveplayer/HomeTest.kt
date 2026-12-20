package online.driveplayer

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class HomeTest {
    private fun songs(count: Int) = List(count) { i ->
        Song("$i", "Song $i", "One artist", "One album", "folder", 150000,
            "FLAC", if (i < 10) "https://example.org/$i" else "", "", 5000, i)
    }

    @Test fun fourPagesEvenWithOneArtistAndMissingArt() {
        val tracks = songs(60)
        val shelf = Catalog(tracks).home
        val grid = shelf.dial(listOf("54", "54", "not-in-folder", "0"))
        assertEquals(listOf(9, 9, 9, 9), grid.chunked(DIAL_PAGE_SIZE).map { it.size })
        assertEquals(36, grid.distinctBy { it.id }.size)
        assertEquals(listOf("54", "0"), grid.take(2).map { it.id })
    }

    @Test fun smallFiltersOnlyIncludeAvailableSongs() {
        val tracks = songs(60)
        val c = Catalog(tracks)
        val short = c.homeShelf(tracks.take(13)).dial(listOf("50", "3"))
        assertEquals(listOf(9, 4), short.chunked(DIAL_PAGE_SIZE).map { it.size })
        assertEquals(tracks.take(13).toSet(), short.toSet())
        assertTrue(c.homeShelf(emptyList()).dial(listOf("1")).isEmpty())
    }

    @Test fun historyCannotOverflowOrRepeatTheGrid() {
        val tracks = songs(80)
        val history = tracks.reversed().map { it.id }
        assertEquals(history.take(36), Catalog(tracks).home.dial(history).map { it.id })
    }

    @Test fun historyUsesOnlyPlayedTracksInTheActiveFolder() {
        val tracks = songs(15)
        val shelf = Catalog(tracks).homeShelf(tracks.take(10))
        assertEquals(listOf("7", "2", "5"), shelf.history(listOf("7", "12", "2", "missing", "5", "2")).map { it.id })
        assertTrue(shelf.history(emptyList()).isEmpty())
    }

    @Test fun coverThemesKeepContrastAndReflectDifferentArtwork() {
        for (hue in 0..359 step 15) {
            val colors = coverColors(hue.toFloat(), 1f)
            assertTrue(colors.accent.luminance() >= .32f)
            assertTrue(colors.header.luminance() < .12f)
        }
        assertNotEquals(coverColors(15f, .8f), coverColors(220f, .8f))
        assertEquals(coverColors(15f, 0f), coverColors(220f, 0f))
    }

    @Test fun preservesExactSupportedRateAndHidesUnsupportedOptions() {
        val options = rateOptions(listOf(120.00001f, 90f, 60f, 30.000002f))
        assertEquals(listOf(60, 90, 120), options.keys.toList())
        assertEquals(120.00001f, options.getValue(120), 0f)
        assertEquals(mapOf(60 to 59.94f), rateOptions(listOf(59.94f)))
        assertTrue(rateOptions(emptyList()).isEmpty())
    }
}
