# How often it was played

Both apps show a count beside songs, videos and episodes, in lists and on cards, and beside the artist in
the player. YouTube Music itself sends one only on an album, for an artist's top songs and on some cards.

- A song shows its **plays**, as YouTube Music counts them: every version of it together.
- A video and an episode show their **views**.
- The figure is YouTube's own short one ("1.8B"). A song's is in the app's language.
- Files of one's own have none, and neither has what YouTube has no figure for.
- A card YouTube sent with a figure keeps that one. In Heavy rotation it is this device's own plays.

## Where they are read

Never one request for each: YouTube refuses the watch page's own counter after a few dozen.

| What | Where | Size |
|---|---|---|
| Videos, and anything that came without its album or podcast | a queue of all of them (`music/get_queue`) | 1 KB each |
| Songs | their album's page | 8 KB an album |
| Episodes on their podcast's page and on Home | the row itself: "1.6M views • Dec 20" | nothing |
| Episodes elsewhere | their podcast's feed, with its fifteen newest | 12 KB a podcast |
| Older ones | the podcast's list on YouTube, a hundred at a time, five hundred at most | 50 KB a hundred |

The queue has a video's views, and names the album or the podcast of anything else. One video that is gone
spoils it for all, so a refused queue (404) is halved until the others are in, twelve times at most.

The feed has whole figures. They are cut off to YouTube's short one, not rounded: 1,666,734 is "1.6M".

A song is found on its album by its id, then by its title, since a playlist can hold another version of it.
An episode only by its id. A song its album has no count for is put in a queue once.

## Asking

- Only for what is on screen. 40 wait at most, the oldest give way.
- One request at a time, 150 ms apart, without the account.
- All that a page says is kept, not only what was asked for: for a week, 5,000 of them, and a day for what
  had none. An old one shows until the new one is in.
- When YouTube can't be reached nothing is asked for a minute, and for 15 when it says it was too much.

`views-sample.json` holds both apps to how the answers are read.
