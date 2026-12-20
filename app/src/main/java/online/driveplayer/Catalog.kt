package online.driveplayer

import kotlinx.serialization.json.*
import kotlin.math.abs

const val API = "https://driveplayer-main.onrender.com/api"
private val idPattern = Regex("[a-zA-Z0-9_-]{1,200}")
private val numbering = Regex("""^\s*\d{1,3}[. )_-]+""")
private val discTrack = Regex("""(?:^| - )(\d{1,2})-(\d{2,3})(?:\s|\.)""")
private val trackPrefix = Regex("""^\s*(\d{1,3})[. )_-]""")
private fun order(name: String): Int {
    discTrack.find(name)?.let { return it.groupValues[1].toInt() * 1000 + it.groupValues[2].toInt() }
    return trackPrefix.find(name)?.groupValues?.get(1)?.toInt() ?: Int.MAX_VALUE
}
private val spaces = Regex("""\s+""")
private val separators = Regex(", |; | feat\\. | ft\\. ", RegexOption.IGNORE_CASE)
private val audio = setOf("flac", "mp3", "ogg", "opus", "wav", "aac", "m4a", "dsf", "mp4", "alac")

fun JsonObject.str(key: String) = get(key)?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
fun JsonArray.objects() = mapNotNull { it as? JsonObject }
fun JsonArray.ids() = objects().map { it.str("id") }.filter(idPattern::matches)
fun String.clean() = replace(spaces, " ").trim()
fun Long.clock() = "%d:%02d".format(this / 60000, this / 1000 % 60)

data class Song(
    val id: String, val title: String, val artist: String, val album: String, val parent: String,
    val duration: Long, val format: String, val picture: String, val date: String, val size: Long, val trackNumber: Int
) {
    val cover get() = picture.ifEmpty { "$API/thumbnail/$id" }
    val url get() = "$API/stream/$id"
    val albumKey = album.lowercase() + "|" + parent
    val artists = artist.split(separators).map { it.trim() }.filter { it.isNotEmpty() }
    val searchable = "$title $artist $album".lowercase()
}

data class Folder(val id: String, val name: String, val parent: String)
data class Playlist(val id: String, val name: String, val ids: List<String>)

class Catalog(val tracks: List<Song> = emptyList(), val folders: List<Folder> = emptyList()) {
    val byId = tracks.associateBy { it.id }
    val children = folders.groupBy { it.parent }
    val byParent = tracks.groupBy { it.parent }
    val root = folders.firstOrNull { it.parent.isEmpty() && it.name.equals("music", true) }?.id.orEmpty()
    val albums = tracks.filter { it.album.isNotBlank() }.groupBy { it.albumKey }
        .mapValues { (_, songs) -> songs.sortedBy { it.trackNumber } }
    val artists = tracks.flatMap { song -> song.artists.map { it to song } }.groupBy({ it.first }, { it.second })
    val latest = tracks.sortedByDescending { it.date }
    val home = homeShelf(latest)
    fun homeShelf(pool: List<Song>): HomeShelf {
        val illustrated = pool.filter { it.picture.isNotEmpty() }
        val picks = illustrated.filter { it.duration >= 90000 }.distinctBy { it.albumKey }
            .distinctBy { it.artists.firstOrNull() }.ifEmpty { pool }
        val day = java.time.LocalDate.now().toEpochDay()
        val varied = picks.drop(1).shuffled(kotlin.random.Random(day + 1))
        val mixes = picks.drop(6).shuffled(kotlin.random.Random(day)).take(16).ifEmpty { picks }
        val featured = illustrated.asSequence().filter { albums[it.albumKey].orEmpty().size > 1 }
            .distinctBy { it.albumKey }.take(14).toList()
        val popular = illustrated.groupBy { it.artists.firstOrNull() }.values
            .sortedByDescending { it.size }.take(12).map { it.first() }
        // Fill narrow folders even if every track shares one artist or lacks artwork.
        val candidates = (picks.take(1).asSequence() + varied + illustrated + pool)
            .distinctBy { it.id }.take(DIAL_CAPACITY).toList()
        return HomeShelf(pool, candidates, mixes, featured, popular)
    }

    fun songs(ids: Iterable<String>) = ids.mapNotNull(byId::get)
    fun under(folder: String): List<Song> {
        val visited = mutableSetOf<String>()
        val result = mutableListOf<Song>()
        fun visit(id: String) {
            if (!visited.add(id)) return
            result.addAll(byParent[id].orEmpty())
            children[id]?.forEach { visit(it.id) }
        }
        visit(folder)
        return result
    }
    fun search(query: String): List<Song> {
        val tokens = query.clean().lowercase().split(' ')
        return tracks.filter { song -> tokens.all { it in song.searchable } }
    }
}

internal const val DIAL_PAGE_SIZE = 9
internal const val DIAL_CAPACITY = 4 * DIAL_PAGE_SIZE

class HomeShelf(val pool: List<Song>, private val candidates: List<Song>, val mixes: List<Song>,
                val albums: List<Song>, val artists: List<Song>) {
    private val byId = pool.associateBy { it.id }

    fun history(recent: List<String>): List<Song> =
        recent.asSequence().distinct().mapNotNull(byId::get).toList()

    fun dial(recent: List<String>): List<Song> =
        (recent.asSequence().mapNotNull(byId::get) + candidates)
            .distinctBy { it.id }.take(DIAL_CAPACITY).toList()
}

fun parseCatalog(raw: String): Catalog {
    val folders = mutableListOf<Folder>()
    val tracks = mutableListOf<Song>()
    val seen = mutableSetOf<String>()
    for (row in Json.parseToJsonElement(raw).jsonObject.getValue("files").jsonArray.objects()) {
        val id = row.str("id")
        if (!idPattern.matches(id) || row.str("is_trashed") == "1" || !seen.add(id)) continue
        val name = row.str("name")
        val parent = row.str("parent")
        val mime = row.str("mimeType").ifEmpty { row.str("mimetype") }
        if (mime == "application/vnd.google-apps.folder") {
            folders.add(Folder(id, name, parent))
            continue
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in audio && (!mime.startsWith("audio/") || mime.contains("mpegurl"))) continue
        val stem = name.substringBeforeLast('.').replace(numbering, "")
        val artist = row.str("artist").clean().takeUnless { it.isBlank() || it.equals("Unknown Artist", true) }
            ?: stem.substringBefore(" - ", "Unknown artist")
        val title = row.str("title").takeUnless { it.isBlank() || it.equals("Unknown Title", true) }
            ?: stem.substringAfterLast(" - ").replace(numbering, "").ifEmpty { name }
        val album = row.str("album").clean().takeUnless { it.equals("Unknown Album", true) }.orEmpty()
        val picture = row.str("picture").takeIf { it.startsWith("https://") }.orEmpty()
        tracks.add(Song(id, title.clean(), artist, album, parent,
            ((row.str("duration").toDoubleOrNull() ?: 0.0) * 1000).toLong(),
            ext.uppercase(), picture, row.str("modifiedTime").ifEmpty { row.str("modifiedtime") },
            row.str("size").toLongOrNull() ?: 0, order(name)))
    }
    return Catalog(tracks.sortedBy { it.title.lowercase() }, folders.sortedBy { it.name.lowercase() })
}

data class Lyric(val ms: Long, val text: String)
private val timeTag = Regex("""\[(\d+):(\d\d)(?:[.:](\d{1,3}))?]""")
fun parseLrc(raw: String): List<Lyric> = raw.lines().flatMap { line ->
    val text = line.replace(timeTag, "").trim()
    if (text.isEmpty()) emptyList() else timeTag.findAll(line).map {
        val (minute, second, fraction) = it.destructured
        Lyric(minute.toLong() * 60000 + second.toLong() * 1000 + fraction.padEnd(3,'0').toLong(), text)
    }.toList()
}.sortedBy { it.ms }

fun lyricsMatch(song: Song, results: JsonArray): List<Lyric> {
    val matches = results.objects().filter {
        it.str("trackName").equals(song.title, true) && it.str("artistName").equals(song.artist, true) &&
            (song.duration == 0L || abs((it.str("duration").toDoubleOrNull() ?: 0.0) * 1000 - song.duration) <= 5000)
    }.sortedByDescending { it.str("albumName").equals(song.album, true) }
    for (match in matches) parseLrc(match.str("syncedLyrics")).takeIf { it.isNotEmpty() }?.let { return it }
    return matches.firstOrNull { it.str("plainLyrics").isNotEmpty() }?.str("plainLyrics")
        ?.lines()?.map { Lyric(-1, it) }.orEmpty()
}
