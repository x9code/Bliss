package online.driveplayer

import androidx.compose.ui.geometry.Rect
import online.driveplayer.lyrics.*
import org.junit.Assert.*
import org.junit.Test

class PlayerTest {
    @Test fun coverMeetsThumbnailWithoutPassingItsTop() {
        val dock = Rect(72f, 1911f, 205f, 2044f)
        for (expanded in listOf(Rect(0f, 0f, 1080f, 1174f), Rect(80f, 227f, 220f, 367f))) {
            assertEquals(dock, coverFrame(dock, expanded, 0f))
            assertEquals(dock, coverFrame(dock, expanded, -.1f))
            assertEquals(expanded, coverFrame(dock, expanded, 1.2f))
            var previous = expanded
            for (i in 100 downTo 0) {
                val frame = coverFrame(dock, expanded, i / 100f)
                assertTrue(frame.top in previous.top..dock.top)
                assertTrue(frame.width <= previous.width + .001f)
                assertTrue(frame.height <= previous.height + .001f)
                previous = frame
            }
            val half = coverFrame(dock, expanded, .5f)
            assertEquals((dock.left + expanded.left) / 2f, half.left, .001f)
            assertEquals(dock.top + (expanded.top - dock.top) / 4f, half.top, .001f)
            assertTrue(dock.top - coverFrame(dock, expanded, .01f).top < .25f)
        }
    }

    @Test fun releaseUsesFlickDirectionOtherwiseMidpoint() {
        assertFalse(releaseOpen(.48f, -399f))
        assertTrue(releaseOpen(.51f, 399f))
        assertTrue(releaseOpen(.12f, -400f))
        assertFalse(releaseOpen(.89f, 400f))
        assertFalse(releaseOpen(.5f, 0f))
    }

    @Test fun onlyArtworkRemainsDuringLastPartOfDocking() {
        assertEquals(0f, dockFade(.15f), .0001f)
        assertEquals(.5f, dockFade(.575f), .0001f)
        assertEquals(1f, dockFade(1f), .0001f)
    }

    @Test fun centerOfArtworkNeverFadesOut() {
        for (i in 0..100) {
            val t = i / 100f
            assertEquals(1f, edgeOpacity(t, 0f), .0001f)
            assertEquals(1f - t, edgeOpacity(t, 1f), .0001f)
        }
    }

    @Test fun syllablesKeepOriginalTimingAndSpaces() {
        val json = """{"lyrics":[
          {"time":5000,"syllabus":[{"time":5000,"duration":250,"text":"Hel"},
             {"time":5250,"duration":300,"text":"lo "},{"time":5550,"duration":1000,"text":"world"}]},
          {"time":13000,"text":"Goodnight","duration":900}
        ]}"""
        val lines = LyricsPlus.decode(json, 15000)
        assertTrue(lines.first().isGap)
        assertEquals("Hello world", lines[1].text)
        assertEquals(2, lines[1].words.size)
        assertEquals(2, lines[1].words.first().syllables.size)
        assertEquals(6550L, lines[2].timeMs)
        assertTrue(lines[2].isGap)
        assertEquals(listOf(1), activeLyricRows(lines, 5500))
        assertEquals(listOf(3), activeLyricRows(lines, 13000))
    }

    @Test fun seekAndOffsetAreInverse() {
        for (offset in listOf(200, -150, 0)) {
            val target = adjustedLyricsSeekTarget(5000L, offset)
            assertEquals(5000L, adjustedLyricsPosition(target, offset))
        }
        assertEquals(0L, adjustedLyricsSeekTarget(30, -100))
    }

    @Test fun clockFollowsSeekAndFreezesWhenPaused() {
        val clock = LyricClock(0L)
        clock.observe(LyricClockReading(0, 1000.0, 0, true), 1000.0)
        val seek = LyricClockReading(45000, 1200.0, 1, false)
        clock.observe(seek, 1200.0)
        assertEquals(45000, clock.frame(3000.0, seek))
    }
}
