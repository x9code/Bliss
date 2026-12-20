// Adapted from BitChord by Kushagra Singh and contributors, GPL-3.0.
// Upstream 7fea3d11b6e76d142ff78ce36fd24034c820cac0. See THIRD_PARTY.md.
// Modified 2026-12-20 for DrivePlayer's Android media session and lyric sources.
package online.driveplayer.lyrics


/** Keep every unfinished vocal visible, including overlaps spanning more than two rows. */
internal fun activeLyricRows(lines: List<LyricLine>, positionMs: Long): List<Int> {
    val latest = lines.indexOfLast { it.timeMs <= positionMs }
    if (latest < 0) return emptyList()
    return (0..latest).filter { index ->
        val line = lines[index]
        index == latest || (!line.isGap &&
            (line.hasKnownEnd || line.background?.hasKnownEnd == true) &&
            line.timeMs <= positionMs && positionMs < line.endMs)
    }
}
