# Song recognition

What is that song? The app listens for a few seconds, and opens the song on YouTube Music.

- Audio never leaves the device. A fingerprint of it (peaks of its spectrum) goes to Shazam's service,
  the way [SongRec](https://github.com/marin-m/SongRec) (GPL-3.0) worked it out. The service is not a
  public one: it can stop answering any day, and then the page says it could not ask.
- Nothing else is sent: no place, no account, `timezone` "UTC", the app's own name as User-Agent.

## Listening

- Only while the page is open and after a tap. Leaving it stops the microphone.
- 16 kHz, mono, signed 16 bits. Ask with what was heard after 4, 8 and 12 seconds, the whole of it each
  time; the first answer with a `track` ends it, 12 s without one is "not found".
- Silence (every sample below 50) is never sent.
- What this app plays is paused first, and stays paused. On the laptop, "This computer" listens to
  the sound it makes instead of the microphone, and pauses nothing.

## The fingerprint

`rec-sample.json` has a made-up sound and its peaks. A port passes when at least 97% of them are there
(pass equal, bin within 2, magnitude within 3) and it finds no more than 3% others.

## Asking

`POST https://amp.shazam.com/discovery/v5/en/US/android/-/tag/<UUID, capitals>/<uuid>?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3`

    { "signature": { "samplems": 4000, "timestamp": <ms>, "uri": "data:audio/vnd.shazam.sig;base64,…" },
      "timestamp": <ms>, "timezone": "UTC" }

From the answer: `track.title`, `track.subtitle` (the artist), `track.images.coverart`, `track.isrc`. No
`track` is "not known". 429 means wait: no more tries for 60 s.

## Finding it on YouTube Music

1. Search songs for `<artist> <title>`, the title without a bracket at its end that says "Remaster",
   "Remastered" or "Live".
2. Take the first of the top 5 whose title and an artist match (letters and digits only, small, without
   accents; one may contain the other), else the first result.
3. Show it with the rest as ordinary song rows, so it plays, likes and saves like any other.

The last 50 found stay on the page of the device that heard them, newest first, once each.
