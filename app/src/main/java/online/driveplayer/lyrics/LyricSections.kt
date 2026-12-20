// Adapted from BitChord by Kushagra Singh and contributors, GPL-3.0.
// Upstream 7fea3d11b6e76d142ff78ce36fd24034c820cac0. See THIRD_PARTY.md.
// Modified 2026-12-20 for DrivePlayer's Android media session and lyric sources.
package online.driveplayer.lyrics

/**
 * Whether a plain lyric line is one of Genius's section markers — `[Chorus]`,
 * `[Verse 2: Artist]` — rather than words to sing.
 */
fun isGeniusSectionHeader(text: String): Boolean {
    val trimmed = text.trim()
    return trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length in 3..60
}
