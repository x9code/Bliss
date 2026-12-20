// Adapted from BitChord by Kushagra Singh and contributors, GPL-3.0.
// Upstream 7fea3d11b6e76d142ff78ce36fd24034c820cac0. See THIRD_PARTY.md.
// Modified 2026-12-20 for DrivePlayer's Android media session and lyric sources.
package online.driveplayer.lyrics

import kotlinx.serialization.json.*
import online.driveplayer.str

/** Read the word timing payload without coupling Track or Media3 to the network schema. */
object LyricsPlus {
    private fun JsonObject.long(key: String) = str(key).toLongOrNull()
    private fun JsonObject.array(key: String) = (get(key) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()

    fun decode(raw: String, duration: Long): List<LyricLine> {
        val payload = Json.parseToJsonElement(raw).jsonObject
        val agents = ((payload["metadata"] as? JsonObject)?.get("agents") as? JsonObject)?.mapValues { (_, v) ->
            val a = v.jsonObject
            Agent(a.str("type"), a.str("alias").ifBlank { null })
        }
        val rows = payload.array("lyrics").map { row ->
            Line(row.long("time"), row.long("duration"), row.str("text"),
                row.array("syllabus").map { Syllable(it.long("time"), it.long("duration"), it["text"]?.jsonPrimitive?.contentOrNull) }, row["element"])
        }
        if (duration > 0 && rows.any { (it.time ?: 0) > duration + 5000 }) return emptyList()
        return parse(Response(lyrics = rows, metadata = Metadata(agents)))
    }

    fun parse(response: Response): List<LyricLine> {
        val sung = response.lyrics.orEmpty().mapNotNull { line ->
            val start = line.time ?: return@mapNotNull null
            val words = mergeSyllables(line.syllabus.orEmpty())
            val built = when {
                words.isNotEmpty() -> LyricLine(
                    timeMs = minOf(start, words.first().startMs),
                    text = words.joinToString(" ") { it.text },
                    words = words,
                )
                // Some sources are only line-synced; still worth showing.
                // The line's duration is the only end it gets, and without it
                // an interlude can't be told from a slowly sung line.
                !line.text.isNullOrBlank() -> LyricLine(
                    timeMs = start,
                    text = line.text.trim(),
                    sungUntilMs = line.duration?.takeIf { it > 0 }?.let { start + it },
                )
                else -> null
            }
            built?.to(line.element)
        }.sortedBy { it.first.timeMs }

        val sides = lineAlignments(sung.map { singerOf(it.second) }, response.agentTypes())
        return sung.mapIndexed { index, (line, element) ->
            // A payload that names no voices at all can still mark a line as the
            // answering side, which is how the older shape of this API said the
            // same thing. Taken only where the walk found nothing, so a song
            // that does name its voices is laid out from those.
            val side = if (sides[index] == LyricAlignment.End || element.saysOpposite()) {
                LyricAlignment.End
            } else {
                LyricAlignment.Start
            }
            line.copy(alignment = side)
        }.withInstrumentalGaps()
    }

    /**
     * Who sang a line. `element` is an object carrying a `singer` on the current
     * shape of the API and a bare array of tags on the older one, so it is read
     * as raw JSON: declared as either concrete type, a payload using the other
     * would fail to decode and take the whole track's lyrics down with it.
     */
    private fun singerOf(element: JsonElement?): String? =
        (element as? JsonObject)?.get("singer")?.let { it as? JsonPrimitive }?.contentOrNull

    /** The older shape: `element` as a list of tags, one of which is the side. */
    private fun cleanContent(primitive: JsonPrimitive): String? =
        if (primitive.isString) primitive.content else null

    private fun JsonElement?.saysOpposite(): Boolean {
        val array = runCatching { this?.jsonArray }.getOrNull() ?: return false
        return array.any { entry ->
            val tag = runCatching { entry.jsonPrimitive }.getOrNull()?.let(::cleanContent)
            tag == "opposite" || tag == "right"
        }
    }

    /**
     * Glues syllables back into words.
     *
     * The API's own spacing is the word boundary — it emits `"e"` then
     * `"nough "`, and the trailing space is the only thing saying those are
     * one word. Splitting on the syllable instead would render "e nough".
     * Each syllable's own timing stays on the word for the sweep to follow.
     */
    private fun mergeSyllables(syllables: List<Syllable>): List<LyricWord> = wordsFromRuns(
        syllables.mapNotNull { syllable ->
            val text = syllable.text ?: return@mapNotNull null
            val time = syllable.time ?: return@mapNotNull null
            TimedRun(time, time + (syllable.duration ?: 0L), text)
        },
        spacingIsExplicit = true,
    )

    data class Response(
        val type: String? = null,
        val lyrics: List<Line>? = null,
        val metadata: Metadata? = null,
    ) {
        /**
         * The declared voices, keyed the way the lines refer to them — by alias
         * where one is given, which is what a line's `singer` actually holds.
         */
        fun agentTypes(): Map<String, String> = buildMap {
            metadata?.agents?.forEach { (id, agent) ->
                val type = agent.type ?: return@forEach
                put(agent.alias ?: id, type)
            }
        }
    }

    data class Metadata(
        val agents: Map<String, Agent>? = null,
    )

    data class Agent(
        val type: String? = null,
        val alias: String? = null,
    )

    data class Line(
        val time: Long? = null,
        val duration: Long? = null,
        val text: String? = null,
        val syllabus: List<Syllable>? = null,
        /** Raw: its shape differs between API versions. See [singerOf]. */
        val element: JsonElement? = null,
    )

    data class Syllable(
        val time: Long? = null,
        val duration: Long? = null,
        val text: String? = null,
    )
}
