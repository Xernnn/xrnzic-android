# Listening

What both apps do to make podcasts, long mixes and songs easier to listen to.

An **episode** is a podcast episode. Something **long** is an episode, or anything of 20 minutes or
more. A live stream is neither, and nothing here happens in a Listen Together room or while another
device plays.

## Seconds back and forward

- 15 seconds each way until changed: 5, 10, 15, 30 or 60, back and forward each on its own. Counted in
  the item's own seconds, whatever the speed.
- The laptop has them either side of play, in episodes and in songs. One switch takes them out of songs;
  a narrow player bar drops them from songs by itself.
- On the phone they stand either side of play in an episode, with previous and next where shuffle and
  repeat are for a song, and beside the times under the seek bar in a song. Two taps on the left or right
  third of the cover skip too, and each further tap skips again. An episode's notification and the small
  player have them, and so do headphones: their next and previous skip within an episode. The same switch
  takes the buttons and the taps out of songs.

## Speed

- Episodes have a speed of their own, kept from one to the next and across restarts. Songs keep theirs.
- Pitch and reverb set for songs stay with songs.

## Going on where it stopped

`listening-sample.json` holds both apps to these.

- The place in something long is written down every 10 seconds, on pause and when it is left.
- Under 30 seconds in, nothing is written: starting over by mistake loses nothing.
- With 2 minutes or less to go (5% of it, when that is shorter) it counts as heard: the place goes.
- Played again from the top, it goes on from its place, and offers the start for a few seconds.
- A place a minute old or more goes on 5 seconds earlier, to catch the thread. A pause of a minute does
  the same.
- Paused here and gone on with on another device, it goes on from that device's place when it is played
  again, after a restart too, and offers the way back to here. Looked for as it plays and once more ten
  seconds later. Not when the two are less than a minute apart, nor when it was moved by hand since.
- What only waited is not written down again when it is left: another device's newer place stands.
- 300 are kept, the oldest go first.

## The way back

A jump of a minute or more in something long, made by hand on the seek bar, offers the way back for
a few seconds. Another jump meanwhile keeps the first place. The skips above don't count as jumps.

## Chapters

Only the uploader's own: the list of times in the description, which YouTube makes its chapters from.
Never the ones YouTube works out by itself, and never one from a comment. `chapters-sample.json` holds
both apps to how a list is read: at least three lines with a time, the first at 0:00, only going up.

- Songs have them as podcasts do. The phone has every description already. The laptop asks for one from
  ten minutes on, and for a video or an episode from one minute: a song's own audio track is described by
  its label, which marks none.
- The seek bar has a gap where each starts, unless they stand too close.
- The one being played stands under the names with its number, "3/19 Introduction". On the phone it is the one
  under the finger while seeking; on the laptop the one under the mouse is thicker on the seek bar, with its
  title and its time.
- A click or a tap on that line lists them all, opened at the one being played: when each starts, its title and
  how long it is. Those heard are dimmed, and the one being played shows how far it has come. Going to one
  counts as a jump.

## Voices

For episodes only, both off until switched on, beside the speeds.

- **Even voices**: brings a quiet guest up to a loud host. High-pass at 80 Hz, then 3:1 above -30 dBFS
  (10 ms attack, 250 ms release), 8 dB up, and a limiter at full scale.
- **Shorter pauses**, on the phone. mpv counts a cut silence as time not played, so on the laptop the
  position would drift; it has no such switch.

An episode does not crossfade into what follows it.

## Between linked devices

Places ride in `sync_xrnzic` (`for-you.md`), as one more part:

    "places": { "<videoId>": { "at_ms": 0, "s": 754, "of": 3600 } }

- The newest `at_ms` wins, for each one. `s` 0 means heard to its end, or started over.
- Sent when something long is paused or left, not every 10 seconds.
- Ids must look like YouTube's, `0 <= s <= of`, `of` at most a day. The rest is dropped.
