<img src="../docs/xrnzic/icon.svg" width="96" alt="">

# xrnzic for Android

A YouTube Music player: [Limusic for Android](https://github.com/SimoHypers/limusic-android) with
changes of its own, following Limusic's releases. The Linux app is
[xrnzic](https://github.com/Xernnn/xrnzic). Limusic's own README is [here](../README.md).

## What it adds

- **For you**, first on Home: Discover and up to six mixes a day, made on the phone from your own
  playlists. Quick picks is off Home until Edit Home shows it.
- **Podcasts** and **Videos** on Home when asked for, and any section shown or hidden for 3, 7 or 30 days.
- **Lyrics on a music video** follow the video: the app listens to the song and the video once, and moves each
  line to where the video sings it.
- **Listening**: a few seconds back or forward in songs and podcasts, with two taps on the cover's side too;
  episodes and long mixes go on where they stopped (on the computer too); episodes have a speed of their
  own, Even voices and Shorter pauses.
- **Chapters** on the seek bar, and by name in the player with a list of them all, from the uploader's own
  list of times.
- **Counts**: how often a song, video or episode was played, in every list and in the player.
- **Skipping** the talk, credits and adverts in music videos.
- **What song is that?** Named from the microphone, in the search field or from the launcher icon. Only a
  fingerprint of the sound is sent.
- **The xrn apps' type**: words in MiSans, numbers handwritten. Limusic's fonts are still in Settings,
  Appearance, and the other themes keep their own.
- **Hiding playlists**: the automatic ones, Liked Music, single ones, or the whole list.
- Linked devices share what For you learned, the day's mixes and what is hidden, with the Linux app too.
- Shuffle mixes the whole playlist, and Stop on headphones only pauses.

## Install

Take the APK from the [latest release](https://github.com/Xernnn/xrnzic-android/releases/latest):
`arm64-v8a` for nearly every phone, `universal` for the others.

There are two kinds, and they don't get in each other's way.

**The app updates itself** from this repo's releases, and only from here. xrnzic has a version number
of its own (`xrnzic.properties`), apart from Limusic's.

**Limusic's new releases** are looked for once a day; an issue appears here when there is one, saying
whether it merges cleanly. Then:

```sh
scripts/xrnzic/upstream.sh          # merges it on its own branch and opens a pull request
# merge the pull request once its checks pass
node scripts/xrnzic/release.mjs     # signs the build GitHub made and publishes it
```

`scripts/xrnzic/upstream.sh --check` only says what is new. For a change of your own: raise the
version, push to `xrnzic`, and run `release.mjs` once the build passes.

## Changing it

Limusic's files are changed as little as possible, so that its releases keep merging. Put new things
in files of their own and call them from Limusic's with a line or two. What xrnzic changes today:

- `xrnzic.properties`: the version.
- `androidApp/build.gradle.kts`: the app id `com.xern.xrnzic` and the signing key.
- `composeApp/build.gradle.kts`: Limusic's text gets the new name while building, so its translations
  are untouched.
- One-line changes where Limusic names itself or its repo (`Updater.kt`, `AppLogFiles.kt` and a few
  more), and the icons.
- For you: `domain/foryou`, `data/foryou`, `ui/screen/foryou`, `XrnzicHome.kt`. `XrnzicSync.kt` and
  `XrnzicWire.kt` share it between linked devices. Podcasts, Videos and the days of a section are
  `PodcastsViewModel.kt`, `AskedFor.kt` and `SectionDays.kt`. Rules in `docs/xrnzic/for-you.md`.
- Lyrics on a music video: `domain/twins` finds the song in the video, `data/twins` keeps what it found,
  `media3/twins` reads the sound. Rules in `docs/xrnzic/twins.md`.
- Hiding playlists: `Hiding.kt`, beside For you's screens.
- Starting a song: `SavedPlayer.kt` keeps YouTube's player script, so the first song doesn't wait for
  it; `SongWarmUp.kt` and `SongTiming.kt` prepare it and log each step's time.
- Skipping what isn't music in a video: `domain/skipping`, `data/skipping`, two lines in
  `MediaServiceHandlerImpl.kt` and a switch in Settings, Playback. Rules in `docs/xrnzic/skipping.md`.
- Listening: `domain/listening` keeps the places and settings, `ui/screen/player/listening` has what the
  player shows, `VoicesAudioProcessor.kt` is Even voices. The player styles call them where their transport,
  times and cover are. Rules in `docs/xrnzic/listening.md`.
- Chapters: `domain/listening/Chapters.kt` reads them from the description, `Chapters.kt` in
  `ui/screen/player/listening` shows them.
- Counts: `data/views` asks and keeps, `ui/component/views` puts them behind an artist's name. Rules in
  `docs/xrnzic/views.md`.
- The type: `XrnzicFont.kt` and the two files in `composeApp/src/androidMain/res/font`, with a line or two
  in `Typo.kt`, `Appearance.kt` and `SyncWire.kt`. MiSans may not be changed: never subset or merge it.
- Song recognition: `domain/recognising`, `data/recognising`, `RecogniseScreen.kt`, the microphone in
  the search field and a launcher shortcut. Rules in `docs/xrnzic/recognising.md`.
- `scripts/xrnzic/`, `docs/xrnzic/` and the two `xrnzic` workflows.

Limusic's own workflows are still in `.github/workflows`, switched off in the repo's settings.

## Credit

Made by [SimoHypers](https://github.com/SimoHypers) and Limusic's contributors: the app, its design,
its lyrics service. If you like it, support them there. Report xrnzic's problems here, not there.
The parts to skip come from [SponsorBlock](https://sponsor.ajay.app)'s volunteers, under
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Song recognition works the way
[SongRec](https://github.com/marin-m/SongRec) (GPL-3.0) found out.

The typeface is [MiSans](https://hyperos.mi.com/font/en/) by Xiaomi, used under the MiSans font licence (free
for commercial use when the software notes that it uses MiSans). Its file, `misans_vf.ttf`, is not covered
by this repository's licence. The numbers are a font of their own, `xrn_hand.ttf`, drawn for the xrn apps.

Licensed under the [GPL-3.0](../LICENSE), as Limusic is. Not affiliated with YouTube or Google.
