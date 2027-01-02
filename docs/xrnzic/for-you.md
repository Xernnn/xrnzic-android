# For you

Suggestions made on the device from the listener's own songs. YouTube's come from the account's
history; with that switched off they are charts and generic lists. Both apps follow these rules.

## What it learns from

- The songs of the playlists picked as taste. When none is picked: every playlist the listener owns
  (the account's and the ones made here), and liked songs. Picked in Settings, "For you".
- What was played here: a song heard for at least half, or two minutes, in the last 90 days.
- Nothing else, and nothing leaves the device but a question per song: "what goes with this?"
  (`next` with `RDAMVM<videoId>`), asked **signed out**, so it neither reads nor feeds the account.

## Making the mixes

1. Seeds: up to 24 songs, at most 2 by one artist, drawn anew each day (the day seeds the draw).
   Two thirds from the taste playlists, one third from recent plays, filling from the other when one
   is short. Fewer than 3 songs in all: no section.
2. Ask for each seed's radio, at most 3 at a time. An answer is kept 7 days. Stop at the first
   refusal (429, 403) and use what came.
3. A candidate's score is the sum over radios of 1/sqrt(3 + place). Drop the ones already in a taste
   playlist, blocked artists, and songs skipped here within 30 seconds twice.
4. Group the seeds: two belong together when their radios share at least 3 songs or 2 artists.
   Biggest groups first; seeds left alone join the last mix.
5. Each group is a mix of up to 40 songs: at most 3 by one artist, one in four a song the listener
   already has, spread evenly. Up to 6 mixes. Named by its two strongest seed artists, "Ngọt & Vũ".
6. **Discover**: one more list, first, of 40 songs by artists the listener has nothing of.

Rebuilt once a day, in the background after Home shows; the last one shows until then. Offline, the
last one stays. "Refresh" on the section draws again.

## On Home

- "For you" is the first section: Discover, then the mixes, as cards. A card opens as a playlist that
  can be played, and saved as a playlist of the listener's own.
- Charts, trending and generic lists are hidden from the start; Edit Home shows them again. An
  arrangement the listener already made is left alone.
- **Podcasts** and **Videos** are two more sections, off until shown in Edit Home.
  - Podcasts: shows and episodes from YouTube Music's own Podcasts page, at most 2 from one podcast and 20 in
    all, without the episodes heard to their end, asked for again after 6 hours. The page is found by its
    token, `ggMGSgQIDBAD` on `FEmusic_home`, the same in every language.
  - Videos: the music videos among the songs of the mixes, one from each mix by turns, at most 2 by one
    artist, 20 in all. Nothing is asked for.

### For some days

Any section can be shown, or hidden, for 3, 7 or 30 days: one that is hidden offers to be shown, one that is
shown to be hidden. When the days are over it goes back to how it was, by itself, and until then its row in
Edit Home says the day, "until 9 Jan". Showing or hiding it by hand before that ends the days.

## Bringing a playlist in

Signed in, the account's playlists are there. Signed out, paste a playlist link: its songs are copied
to a playlist kept here, which then counts as taste.

## Hiding playlists

Hiding only takes something out of sight: nothing is deleted, unsaved or changed in the account.

- **Automatic playlists**, one switch in Settings: every list nobody made by hand. YouTube's mixes
  (ids starting `RD`, bare or after `VL`), On Repeat and any other list the app fills by itself. Gone
  from the sidebar, Library and Home. A radio the listener starts still plays.
- **Liked Music**, a switch of its own, since the listener fills it.
- **For you** is not covered by the first switch: it is hidden like any Home section, in Edit Home.
- **One playlist**: "Hide" in its menu.
- **The list of playlists itself**, one switch: the laptop sidebar's "Your library" list; on the
  phone, the playlist rows on Home and the Library's front page. Library's own Playlists page stays,
  so a playlist can always be reached.
- **Hidden playlists**, a row in Settings that lists the ones hidden one by one, each with Show.

All start off. Hidden playlists still count as taste unless they are taken out there.

## Between linked devices

Rides Limusic's device link (Settings, Devices) beside its history and searches, and under the same
switch: only between two devices that both said yes to "Share history and searches". An action of its
own, `sync_xrnzic`, which a plain Limusic ignores. Sent after the hello, and again 2 seconds after a
change. Unknown fields are ignored; a missing one means "nothing to say", never "empty".

    { "v": 1,
      "taste":  { "at_ms": 0, "ids": ["PL…", "LM"] },
      "hiding": { "at_ms": 0, "automatic": false, "liked": false,
                  "playlists": [ { "id": "PL…", "title": "…" } ] },
      "skips":  { "<videoId>": 2 },
      "places": { … as listening.md has them … },
      "mixes":  { "made_ms": 0, "day": "2026-01-31", "account": "<hash>",
                  "lists": [ { "discover": true, "title": "…", "songs": [ <song as in sync_plays> ] } ] } }

- `taste`, `hiding`: the newest `at_ms` wins whole. Ids are bare, without `VL`. Playlists that live on
  one device only are never sent; the receiver keeps its own beside what arrives.
- The switch for the list of playlists stays with its device: it means different things on each.
- `skips`: the larger count per song.
- `mixes`: the newest `made_ms` wins, so both show the same mixes that day. Taken only when `account`
  (first 16 hex digits of SHA-256 of the signed-in channel id; empty signed out) is the same on both.
  Refresh on either redraws both. A device that receives today's mixes does not make its own.
- A message over 200 kB is sent without `mixes`. What arrives is checked like any outside input:
  lists and texts are capped, ids must look like YouTube's.

The details, which `sync-sample.json` holds both apps to (`mine` and a case's `message` must give
`after` at `now_ms`; a case's own `account` stands for this device's, `null` for unknown):

- The action carries `"kind": "sync_xrnzic"` beside `v`, like the other sync actions.
- The channel id is the first `browseId` starting with `UC` in the header of YouTube Music's
  `account/account_menu` answer, or else anywhere in that answer. Signed in with the id unknown is not
  signed out: such a device neither sends nor takes mixes.
- A field missing inside a part keeps what is here (`hiding` without `playlists`). A part without its
  time, `taste` without `ids` and `mixes` without `lists` or `account` say nothing. The same time
  changes nothing.
- A time more than a day ahead of the clock is refused, so one wrong clock cannot win for good. A
  change made here is stamped with the clock, or 1 ms after the last stamp when that is later.
- A choice made before stamps were kept counts as `at_ms` 1, one never made as 0.
- After the hello everything goes out. After a change, `mixes` is left out for a device known to have
  the same `made_ms`.

**Saving a mix**: signed in, "Save as playlist" makes a private playlist in the account, so it is on
every device; signed out, one on this device. **Pasting a link** still makes one on this device.
