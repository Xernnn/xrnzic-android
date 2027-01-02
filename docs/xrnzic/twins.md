# The words of a song on its video

A song and its music video hold the same words at other moments: the video has an intro or a break, or is
another performance. YouTube Music pairs the two, but rarely says where they meet. So both apps listen to
both versions, once, and keep what they find.

- **Song:** the song's own times.
- **Video:** lyrics timed for that very video, when there are any. Otherwise the song's, each moved to where the
  video sings it.
- Until that is known the video shows the words without times. The song's would be wrong.
- When the video plays something else, they stay that way.
- The Song/Video switch lands on the same words by the same moments.
- What YouTube does say is used as it is. So are lyrics picked or nudged by hand on the video.

## Listening

- It starts when a video's lyrics are shown, or the switch is pressed.
- One pair at a time. When several wait, only the last one asked for is done.
- Each version is fetched once, as it would be to play it, and its sound is deleted right away. On the phone it
  comes through the player's own cache, so one that is downloaded or already played is not fetched again.
- Nothing longer than 15 minutes. Never a file of one's own.
- The last 300 pairs are kept, "something else" too. When a version can't be had, the pair rests for 10 minutes.

## How it is done

Both are made into 16 kHz, one channel.

1. **Tones.** Every 200 ms, how loud each of the twelve tones is between 110 and 3520 Hz: four windows of 4096, a
   quarter step apart, `ln(1 + 20 · loudness)` added up by tone. Less its own mean and the track's mean, and made
   to length 1; silence is 0. Two moments are as alike as the product of the two.
2. **The way through.** The video's steps each get an offset to the song, the cheapest in all. A step costs 1
   less how alike the two are, or 0.75 where the song isn't playing. To drift by a step costs 0.5, to jump 6.
3. **Stretches.** Where the offset moves by a step at most, without the ends that are less than 0.3 alike. Kept
   when 4 seconds or longer and 0.5 alike. Of those, the heaviest choice that tells the song in its order.
4. **One song or not.** The stretches are half of the shorter version, and the middle of how alike they are is
   0.6. Otherwise the video plays something else.
5. **To the millisecond.** How much louder each of 8 bands got, every 10 ms. Every 3 seconds of a stretch, 6 at
   a time, the offset within 300 ms at which the two rise together.
   - Four out of five within 30 ms of their middle, and half alike: the same recording. The stretch has that one
     offset, and where two of them meet the cut is where the two sides fit best.
   - Otherwise another performance: the offset of step 2, smoothed over 6 seconds, a piece for each second.

`twins-sample.json` holds both apps to this, with a tune made from its seed.
