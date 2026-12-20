# Source and font credits

## BitChord

This Android build incorporates code from [BitChord](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0), by Kushagra Singh and contributors. The upstream GNU General Public License version 3 is included in [LICENSE](LICENSE). This source archive contains the corresponding modified code for the Bliss build.

Changes on 20 December 2026 adapt the lyric renderer, timing clock, controls gesture, word parser, syllable grouping and scrolling helpers to the DrivePlayer Media3 session, Android resources and network client. The original painter, active-line logic, lyric strip, easing and text metrics are retained. The app uses its own playback and account controls. The player motion adapts the [Android sheet spring and release logic](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/player/PlayerSheetMotion.kt), PlayerDock, NowPlayingScreen and FadeCurve to a single Compose window. It uses the measured mini artwork, 400 dp/s flick threshold, halfway rule, 195 stiffness, critical damping and a 0.5 px settling threshold from that revision. Translation, share cards and the wider BitChord provider settings are outside this port.

- [FloatingBottomBar.kt](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/components/FloatingBottomBar.kt) and [MiniPlayer.kt](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/components/MiniPlayer.kt) informed the spacing, drag interaction and spring animation in Bliss 1.4.1. Bliss samples its own Compose graphics layer for the blurred backgrounds.
- [PlayerLyrics.kt and associated UI](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player) include LyricClock, LyricFocus, LyricsControlsGesture and parts of PlayerQueue and PlayerControls.
- [Lyrics data and timing](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/lyrics) includes LyricLine, LyricsPlus, SyllableRuns, LyricAlignments, LyricGaps and LyricSections.
- [Android theme](https://github.com/kushagrasinghx/BitChord/blob/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/java/com/music/bitchord/ui/theme/Theme.kt) provides the reference typography. The English lyrics resources come from the same revision.

## Fonts, website and branding

- Bliss 1.4.2 uses Inter in place of the SF Pro Display files from earlier versions. The Android Inter font and the website fonts come from [Telos](https://github.com/x9code/Telos). See the [Inter license](licenses/Inter-OFL.txt) and [Source Serif 4 license](docs/SourceSerif4-OFL.txt).
- Vazirmatn Regular by the Vazirmatn Project Authors comes from the [BitChord font resources](https://github.com/kushagrasinghx/BitChord/tree/7fea3d11b6e76d142ff78ce36fd24034c820cac0/app/src/main/res/font). See the [Vazirmatn license](licenses/Vazirmatn-OFL.txt).
- Earlier commits and the 1.3.1 APK contain SF Pro Display Bold and Medium by Apple. Those assets are outside the project’s code license. Redistribution rights have not been verified.
- The website adapts the layout and interactive tour from [x9code/Telos](https://github.com/x9code/Telos/tree/main/site) for Bliss.
- The music library and disc design come from [DrivePlayer](https://github.com/x9code/DrivePlayer) by Deepak Kumar Rana. Album art and lyrics shown in screenshots belong to their respective rights holders.
