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
