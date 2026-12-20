# Source and font credits

## BitChord

This Android build incorporates code from [BitChord](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0), by Kushagra Singh and contributors. The upstream GNU General Public License version 3 is included in [LICENSE](LICENSE). This source archive contains the corresponding modified code for the DrivePlayer build.

Changes on 20 December 2026 adapt the lyric renderer, timing clock, controls gesture, word parser, syllable grouping and scrolling helpers to the DrivePlayer Media3 session, Android resources and network client. The original painter, active-line logic, lyric strip, easing and text metrics are retained. The app uses its own playback and account controls. The player motion adapts the [Android sheet spring and release logic](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/player/PlayerSheetMotion.kt), PlayerDock, NowPlayingScreen and FadeCurve to a single Compose window. It uses the measured mini artwork, 400 dp/s flick threshold, halfway rule, 195 stiffness, critical damping and a 0.5 px settling threshold from that revision. Translation, share cards and the wider BitChord provider settings are outside this port.

- [PlayerLyrics.kt and associated UI](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player) include LyricClock, LyricFocus, LyricsControlsGesture and parts of PlayerQueue and PlayerControls.
- [Lyrics data and timing](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/lyrics) includes LyricLine, LyricsPlus, SyllableRuns, LyricAlignments, LyricGaps and LyricSections.
- [Android theme](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/theme/Theme.kt) provides the reference typography. The English lyrics resources come from the same revision.

## Fonts and branding

[Upstream Android font assets](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/res/font) include SF Pro Display Bold and Medium by Apple and Vazirmatn Regular by the Vazirmatn Project Authors. See [Vazirmatn OFL](licenses/Vazirmatn-OFL.txt). Font rights are separate from the code license. SF Pro redistribution rights have not been verified for public release. This local development build has not been published.

The app name, library and disc design come from [DrivePlayer](https://github.com/x9code/DrivePlayer) by Deepak Kumar Rana. Album covers and lyrics are retrieved at runtime from their respective services.
