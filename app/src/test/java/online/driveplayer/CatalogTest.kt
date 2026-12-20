package online.driveplayer

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.*

class CatalogTest {
    private val raw = """{"files":[
        {"id":"root","name":"MUSIC","parent":null,"mimeType":"application/vnd.google-apps.folder"},
        {"id":"mix","name":"Jazz","parent":"root","mimetype":"application/vnd.google-apps.folder"},
        {"id":"one","name":"01. Performer - Title.flac","parent":"mix","mimeType":"audio/flac",
          "title":null,"album":"Record","duration":163.25,"size":"500"},
        {"id":"two","name":"Song.dsf","parent":"root","artist":"A, B","mimeType":"audio/x-dsf"},
        {"id":"one","name":"Duplicate.flac"},
        {"id":"art","name":"test.jpg","mimeType":"image/jpeg"},
        {"id":"trash","name":"old.mp3","is_trashed":1},
        {"id":"list","name":"List.m3u","mimeType":"audio/x-mpegurl"},
        {"id":"bad/path","name":"Audio.mp3"}
    ]}"""
    @Test fun parseRealisticRows() {
        val c = parseCatalog(raw)
        assertEquals(2, c.tracks.size)
        assertEquals("root", c.root)
        assertEquals(2, c.under("root").size)
        val song = c.under("mix").single()
        assertEquals("Title", song.title)
        assertEquals("Performer", song.artist)
        assertEquals(163250, song.duration)
        assertEquals(500, song.size)
        assertEquals(song, c.search("record PERFORMER").single())
        assertEquals("two", c.artists.getValue("B").single().id)
        assertEquals(listOf("two", "one"), c.songs(listOf("two", "deleted", "one")).map { it.id })
    }

    @Test fun handlesFolderCycles() {
        val c = Catalog(folders = listOf(Folder("a","One","b"), Folder("b","Two","a")))
        assertTrue(c.under("a").isEmpty())
    }

    @Test fun repeatedLyricsAndFractions() {
        val result = parseLrc("[01:02.25]Late\n[00:09.1][00:13.012]Again\n[ar:Tag]")
        assertEquals(listOf(9100L, 13012L, 62250L), result.map { it.ms })
        assertEquals("Again", result[1].text)
    }

    @Test fun avoidsWrongRecording() {
        val results = Json.parseToJsonElement("""[
            {"trackName":"Title","artistName":"Performer","duration":125,"syncedLyrics":"[00:01]Other"},
            {"trackName":"Title","artistName":"Performer","duration":163,"plainLyrics":"Matched"}
        ]""").jsonArray
        assertEquals(Lyric(-1,"Matched"), lyricsMatch(parseCatalog(raw).byId.getValue("one"), results).single())
    }
}
