# Skipping what isn't music

Music videos carry talk, credits and adverts. [SponsorBlock](https://sponsor.ajay.app)'s volunteers
mark them, and both apps jump over what they marked. One switch, "Skip non-music parts", on from the
start.

## Asking

- `GET https://sponsor.ajay.app/api/skipSegments/<p>?categories=[…]&actionTypes=["skip"]`, where `p` is
  the first four hex digits of SHA-256 of the video id. The answer covers every video that shares them,
  so the service never learns which one was played. Keep the one whose `videoID` is ours.
- Categories: `music_offtopic`, `sponsor`, `selfpromo`, `interaction`. Not `intro` or `outro`: in a song
  those are music.
- 404 means nothing is marked. Any other failure says nothing, and the song plays whole. 5 seconds at
  most, never waited for by the song.
- An answer is kept 7 days, "nothing" 1 day. A downloaded song's answer stays with it, to work offline.
- Asked once per song as it starts, never for local files, live streams or episodes still on air.

## Which parts

In this order (`skip-sample.json` holds both apps to it):

1. Drop what isn't `skip`, has a category not asked for, ends before it starts or starts below 0.
2. `videoDuration` above 0 and more than 2 s from the length of what plays: it was marked on another cut.
   Drop it. An unknown length drops nothing.
3. Sort by start. Parts that overlap or are less than 1 s apart become one.
4. Drop parts shorter than 1 s. A part that starts below 0.5 s starts at 0.
5. All of them together over 80% of the length: drop them all.
6. A part ending within 1.5 s of the end runs to the end.

## Jumping

- When the position is inside a part, and it got there by playing: seek to the part's end. A part
  that runs to the end moves on as if the song had ended (repeat one starts it again).
  In practice the seek lands 0.2 s before the end, and the player ends the song by itself.
- A song that faded in counts as played from its start, though its first position is seconds into it.
- Seeking into a part plays it. It counts again once the position has left it.
- Going back to the start (below 0.5 s, by Previous, repeat or the bar) is a new play: every part counts
  again, one at the start too.
- Each part is jumped once per play, so a seek that lands short can't loop.
- Not in a Listen Together room: everyone hears the same thing there. While another device plays, that
  device does it.
- A jump is not a skip: For you and the stats don't count it as one.

SponsorBlock's data is CC BY-NC-SA 4.0, so both apps name it beside the switch and in the README.
